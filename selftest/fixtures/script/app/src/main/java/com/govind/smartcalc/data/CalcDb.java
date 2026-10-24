package com.govind.smartcalc.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.govind.smartcalc.model.HistoryEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CalcDb extends SQLiteOpenHelper {
    private static final String TAG = "CalcDb";
    private static final String DB_NAME = "govind_smart_calculator.db";
    private static final int DB_VERSION = 2;
    private static CalcDb instance;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "smartcalc-db");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        thread.setUncaughtExceptionHandler((failedThread, failure) -> Log.e(TAG, "Database worker failed", failure));
        return thread;
    });
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface Callback<T> {
        void onComplete(T result, Exception error);
    }

    public static final class Task {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private Future<?> future;

        private synchronized void attach(Future<?> value) {
            future = value;
            if (cancelled.get()) future.cancel(false);
        }

        public synchronized void cancel() {
            cancelled.set(true);
            if (future != null) future.cancel(false);
        }

        public boolean isCancelled() { return cancelled.get(); }
    }

    public static synchronized CalcDb get(Context context) {
        if (instance == null) instance = new CalcDb(context.getApplicationContext());
        return instance;
    }

    private CalcDb(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE history (_id INTEGER PRIMARY KEY AUTOINCREMENT, tool TEXT NOT NULL, title TEXT NOT NULL, detail TEXT NOT NULL, result TEXT NOT NULL, created_at INTEGER NOT NULL, favorite INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX history_created_idx ON history(created_at DESC)");
        db.execSQL("CREATE INDEX history_tool_idx ON history(tool)");
        db.execSQL("CREATE INDEX history_tool_created_idx ON history(tool, created_at DESC)");
        db.execSQL("CREATE INDEX history_favorite_created_idx ON history(favorite, created_at DESC)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("CREATE INDEX IF NOT EXISTS history_tool_created_idx ON history(tool, created_at DESC)");
            db.execSQL("CREATE INDEX IF NOT EXISTS history_favorite_created_idx ON history(favorite, created_at DESC)");
        }
    }

    public Task addAsync(HistoryEntry entry, Callback<Long> callback) {
        final HistoryEntry snapshot = copy(entry);
        return submit(() -> {
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                long id = db.insertOrThrow("history", null, values(snapshot));
                db.execSQL("DELETE FROM history WHERE favorite=0 AND _id NOT IN (SELECT _id FROM history WHERE favorite=0 ORDER BY created_at DESC LIMIT 2000)");
                db.setTransactionSuccessful();
                return id;
            } finally { db.endTransaction(); }
        }, callback);
    }

    public Task updateAsync(HistoryEntry entry, Callback<Boolean> callback) {
        final HistoryEntry snapshot = copy(entry);
        return submit(() -> getWritableDatabase().update("history", values(snapshot), "_id=?", new String[]{String.valueOf(snapshot.id)}) > 0, callback);
    }

    public Task setFavoriteAsync(long id, boolean favorite, Callback<Boolean> callback) {
        return submit(() -> {
            ContentValues values = new ContentValues();
            values.put("favorite", favorite ? 1 : 0);
            return getWritableDatabase().update("history", values, "_id=?", new String[]{String.valueOf(id)}) > 0;
        }, callback);
    }

    public Task deleteAsync(long id, Callback<Boolean> callback) {
        return submit(() -> getWritableDatabase().delete("history", "_id=?", new String[]{String.valueOf(id)}) > 0, callback);
    }

    public Task clearAsync(Callback<Boolean> callback) {
        return submit(() -> { getWritableDatabase().delete("history", null, null); return true; }, callback);
    }

    public Task listAsync(String tool, String search, boolean favoritesOnly, int limit, Callback<List<HistoryEntry>> callback) {
        final String requestedTool = tool;
        final String requestedSearch = search;
        final int safeLimit = Math.max(1, Math.min(2000, limit));
        return submit(() -> listBlocking(requestedTool, requestedSearch, favoritesOnly, safeLimit), callback);
    }

    private List<HistoryEntry> listBlocking(String tool, String search, boolean favoritesOnly, int limit) {
        ArrayList<String> where = new ArrayList<String>();
        ArrayList<String> args = new ArrayList<String>();
        if (tool != null && !tool.isEmpty() && !"all".equals(tool)) { where.add("tool=?"); args.add(tool); }
        if (favoritesOnly) where.add("favorite=1");
        if (search != null && !search.trim().isEmpty()) {
            where.add("(title LIKE ? OR detail LIKE ? OR result LIKE ?)");
            String q = "%" + search.trim() + "%";
            args.add(q); args.add(q); args.add(q);
        }
        String selection = where.isEmpty() ? null : join(where, " AND ");
        Cursor cursor = getReadableDatabase().query("history", null, selection, args.toArray(new String[0]), null, null, "created_at DESC", String.valueOf(limit));
        ArrayList<HistoryEntry> entries = new ArrayList<HistoryEntry>();
        try {
            while (cursor.moveToNext()) {
                HistoryEntry entry = new HistoryEntry();
                entry.id = cursor.getLong(cursor.getColumnIndexOrThrow("_id"));
                entry.tool = cursor.getString(cursor.getColumnIndexOrThrow("tool"));
                entry.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
                entry.detail = cursor.getString(cursor.getColumnIndexOrThrow("detail"));
                entry.result = cursor.getString(cursor.getColumnIndexOrThrow("result"));
                entry.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                entry.favorite = cursor.getInt(cursor.getColumnIndexOrThrow("favorite")) == 1;
                entries.add(entry);
            }
        } finally { cursor.close(); }
        return entries;
    }

    private <T> Task submit(Callable<T> operation, Callback<T> callback) {
        Task task = new Task();
        Future<?> future = executor.submit(() -> {
            if (task.isCancelled()) return;
            T result = null; Exception failure = null;
            try { result = operation.call(); }
            catch (Exception error) { failure = error; }
            if (task.isCancelled()) return;
            final T deliveredResult = result; final Exception deliveredFailure = failure;
            mainHandler.post(() -> {
                if (task.isCancelled()) return;
                if (callback != null) {
                    try { callback.onComplete(deliveredResult, deliveredFailure); }
                    catch (RuntimeException callbackFailure) { Log.e(TAG, "Database UI callback failed", callbackFailure); }
                } else if (deliveredFailure != null) Log.e(TAG, "Background database operation failed", deliveredFailure);
            });
        });
        task.attach(future);
        return task;
    }

    private ContentValues values(HistoryEntry entry) {
        ContentValues values = new ContentValues();
        values.put("tool", entry.tool == null ? "calculator" : entry.tool);
        values.put("title", safe(entry.title));
        values.put("detail", safe(entry.detail));
        values.put("result", safe(entry.result));
        values.put("created_at", entry.createdAt == 0 ? System.currentTimeMillis() : entry.createdAt);
        values.put("favorite", entry.favorite ? 1 : 0);
        return values;
    }

    private String safe(String value) { return value == null ? "" : value; }
    private HistoryEntry copy(HistoryEntry source) {
        HistoryEntry copy = new HistoryEntry();
        if (source == null) return copy;
        copy.id = source.id; copy.tool = source.tool; copy.title = source.title; copy.detail = source.detail; copy.result = source.result; copy.createdAt = source.createdAt; copy.favorite = source.favorite;
        return copy;
    }
    private String join(List<String> parts, String glue) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) out.append(glue); out.append(parts.get(i)); }
        return out.toString();
    }
}
