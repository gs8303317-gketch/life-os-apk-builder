package com.govind.smartcalc;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import com.govind.smartcalc.data.CalcDb;
import com.govind.smartcalc.model.HistoryEntry;
import com.govind.smartcalc.model.Tool;
import com.govind.smartcalc.model.ToolRegistry;
import com.govind.smartcalc.ui.I18n;
import com.govind.smartcalc.ui.Ui;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public final class HistoryActivity extends BaseActivity {
    private final ArrayList<HistoryEntry> entries=new ArrayList<HistoryEntry>();
    private HistoryAdapter adapter;
    private EditText search;
    private Spinner filter;
    private boolean favorites;
    private String[] filterIds;
    private CalcDb.Task loadTask;
    private int loadRequest;
    private final Handler uiHandler=new Handler(Looper.getMainLooper());
    private final Runnable delayedReload=this::reload;

    @Override protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);favorites=getIntent().getBooleanExtra("favorites",false);
        LinearLayout root=Ui.vertical(this);root.setBackgroundColor(palette.bg);root.addView(topBar(favorites?"Favorites":"History",favorites?"Starred calculations":"Search, edit, reuse or delete",false));
        LinearLayout controls=Ui.vertical(this);controls.setPadding(Ui.dp(this,16),Ui.dp(this,6),Ui.dp(this,16),Ui.dp(this,10));
        search=Ui.edit(this,"Search values or results…",false);search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});controls.addView(search);
        LinearLayout filterRow=Ui.horizontal(this);filter=Ui.spinner(this);List<String> labels=new ArrayList<String>();List<String> ids=new ArrayList<String>();labels.add("All calculators");ids.add("all");for(Tool t:ToolRegistry.all()){labels.add(t.title);ids.add(t.id);}filterIds=ids.toArray(new String[0]);filter.setAdapter(Ui.adapter(this,labels.toArray(new String[0])));String requestedFilter=getIntent().getStringExtra("filter_tool");if(requestedFilter!=null)for(int i=0;i<filterIds.length;i++)if(filterIds[i].equals(requestedFilter)){filter.setSelection(i);break;}filterRow.addView(filter,new LinearLayout.LayoutParams(0,Ui.dp(this,54),1));Button clear=Ui.danger(this,"Clear all");clear.setLayoutParams(Ui.margins(this,Ui.dp(this,100),Ui.dp(this,54),8,0,0,0));clear.setOnClickListener(v->confirmClear());filterRow.addView(clear);controls.addView(filterRow,Ui.margins(this,Ui.MATCH,Ui.dp(this,54),0,8,0,0));root.addView(controls);
        FrameLayout holder=new FrameLayout(this);ListView list=new ListView(this);list.setDivider(new ColorDrawable(Color.TRANSPARENT));list.setDividerHeight(Ui.dp(this,9));list.setClipToPadding(false);list.setPadding(Ui.dp(this,12),0,Ui.dp(this,12),Ui.dp(this,20));list.setBackgroundColor(palette.bg);adapter=new HistoryAdapter();list.setAdapter(adapter);holder.addView(list,new FrameLayout.LayoutParams(Ui.MATCH,Ui.MATCH));TextView empty=Ui.text(this,favorites?"No favorites yet.\nStar an important result from History.":"No calculations yet.\nYour step-by-step results will appear here.",15,palette.muted);empty.setGravity(Gravity.CENTER);empty.setLineSpacing(0,1.3f);holder.addView(empty,new FrameLayout.LayoutParams(Ui.MATCH,Ui.MATCH));list.setEmptyView(empty);root.addView(holder,new LinearLayout.LayoutParams(Ui.MATCH,0,1));root.addView(bottomBar(favorites?"favorites":"history"));safeContentView(root);
        if(savedInstanceState!=null&&!getIntent().getBooleanExtra("reset_filters",false)){search.setText(savedInstanceState.getString("search",""));filter.setSelection(Math.max(0,Math.min(filterIds.length-1,savedInstanceState.getInt("filter",filter.getSelectedItemPosition()))));}
        getIntent().removeExtra("reset_filters");
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){scheduleReload();}public void afterTextChanged(Editable e){}});filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){reload();}public void onNothingSelected(AdapterView<?>p){}});list.setOnItemClickListener((p,v,pos,id)->showEntry(entries.get(pos)));
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);boolean newFavorites=intent.getBooleanExtra("favorites",false);
        if(newFavorites!=favorites){favorites=newFavorites;intent.putExtra("reset_filters",true);recreate();return;}
        if(search!=null)search.setText("");
        applyRequestedFilter(intent);
        reload();
    }
    @Override protected void onResume(){super.onResume();if(adapter!=null)reload();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("search",search.getText().toString());out.putInt("filter",filter.getSelectedItemPosition());}
    @Override protected void onDestroy(){uiHandler.removeCallbacks(delayedReload);if(loadTask!=null)loadTask.cancel();loadRequest++;super.onDestroy();}

    private void scheduleReload(){uiHandler.removeCallbacks(delayedReload);uiHandler.postDelayed(delayedReload,180);}

    private void reload(){
        if(adapter==null||filterIds==null)return;
        if(loadTask!=null)loadTask.cancel();final int request=++loadRequest;
        String id=filterIds[Math.max(0,filter.getSelectedItemPosition())],query=search.getText().toString();boolean favoritesOnly=favorites;
        loadTask=CalcDb.get(this).listAsync(id,query,favoritesOnly,2000,(loaded,failure)->{
            if(isDestroyed()||request!=loadRequest)return;
            if(failure!=null){error(failure);return;}
            entries.clear();entries.addAll(loaded);adapter.notifyDataSetChanged();
        });
    }

    private void applyRequestedFilter(Intent intent){
        if(filter==null||filterIds==null)return;
        String requested=intent.getStringExtra("filter_tool");if(requested==null)requested="all";
        for(int i=0;i<filterIds.length;i++)if(filterIds[i].equals(requested)){filter.setSelection(i);return;}
        filter.setSelection(0);
    }

    private void confirmClear(){new AlertDialog.Builder(this).setTitle(favorites?"Clear every calculation?":"Clear all history?").setMessage("This removes all history and favorites permanently.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->CalcDb.get(this).clearAsync(this::afterMutation)).show();}

    private void showEntry(final HistoryEntry entry){
        String message=entry.detail+(entry.result.isEmpty()?"":"\n\nResult\n"+entry.result)+"\n\n"+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT,I18n.locale(this)).format(new Date(entry.createdAt));
        String[] actions={entry.favorite?"Remove favorite":"Add to favorites","Edit note / values","Copy full calculation","Share","Open calculator","Delete"};
        new AlertDialog.Builder(this).setTitle(entry.title).setMessage(message).setItems(actions,(dialog,which)->{
            if(which==0)CalcDb.get(this).setFavoriteAsync(entry.id,!entry.favorite,this::afterMutation);
            else if(which==1)editEntry(entry);
            else if(which==2)copy(entry.title,entry.detail+"\n"+entry.result);
            else if(which==3){Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_TEXT,entry.title+"\n"+entry.detail+"\n"+entry.result);startActivity(Intent.createChooser(send,"Share calculation"));}
            else if(which==4)openTool(entry.tool);
            else if(which==5)new AlertDialog.Builder(this).setTitle("Delete this calculation?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->CalcDb.get(this).deleteAsync(entry.id,this::afterMutation)).show();
        }).setNegativeButton("Close",null).show();
    }

    private void editEntry(final HistoryEntry entry){
        LinearLayout form=Ui.vertical(this);form.setPadding(Ui.dp(this,20),0,Ui.dp(this,20),0);EditText title=Ui.edit(this,"Title",false);title.setText(entry.title);EditText detail=Ui.edit(this,"Calculation steps",false);detail.setSingleLine(false);detail.setMinLines(4);detail.setGravity(Gravity.TOP);detail.setText(entry.detail);EditText result=Ui.edit(this,"Result",false);result.setText(entry.result);form.addView(title);form.addView(detail,Ui.margins(this,Ui.MATCH,Ui.dp(this,120),0,10,0,0));form.addView(result,Ui.margins(this,Ui.MATCH,Ui.dp(this,54),0,10,0,0));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Edit saved calculation").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(title.getText().toString().trim().isEmpty()){title.setError("Title is required");return;}HistoryEntry updated=new HistoryEntry();updated.id=entry.id;updated.tool=entry.tool;updated.title=title.getText().toString().trim();updated.detail=detail.getText().toString().trim();updated.result=result.getText().toString().trim();updated.createdAt=entry.createdAt;updated.favorite=entry.favorite;CalcDb.get(this).updateAsync(updated,this::afterMutation);dialog.dismiss();}));dialog.show();
    }

    private void afterMutation(Boolean changed,Exception failure){if(isDestroyed())return;if(failure!=null)error(failure);else reload();}

    private final class HistoryAdapter extends BaseAdapter{
        public int getCount(){return entries.size();}public HistoryEntry getItem(int p){return entries.get(p);}public long getItemId(int p){return entries.get(p).id;}
        public View getView(int position,View convertView,ViewGroup parent){HistoryRow row=convertView instanceof HistoryRow?(HistoryRow)convertView:new HistoryRow();row.bind(getItem(position));return row;}
    }

    private final class HistoryRow extends LinearLayout{
        final TextView title,detail,result,time;
        HistoryRow(){super(HistoryActivity.this);setOrientation(VERTICAL);setPadding(Ui.dp(HistoryActivity.this,16),Ui.dp(HistoryActivity.this,14),Ui.dp(HistoryActivity.this,16),Ui.dp(HistoryActivity.this,14));setBackground(Ui.roundRect(HistoryActivity.this,palette.surface,18,1,palette.line));setLayoutParams(new ListView.LayoutParams(Ui.MATCH,Ui.WRAP));title=Ui.text(HistoryActivity.this,"",14,palette.text);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);detail=Ui.text(HistoryActivity.this,"",12,palette.muted);detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);detail.setPadding(0,Ui.dp(HistoryActivity.this,4),0,Ui.dp(HistoryActivity.this,8));result=Ui.text(HistoryActivity.this,"",18,palette.accent);result.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);time=Ui.text(HistoryActivity.this,"",11,palette.muted);addView(title);addView(detail);addView(result);addView(time);}
        void bind(HistoryEntry e){Tool tool=ToolRegistry.find(e.tool);title.setText((e.favorite?"★  ":"")+e.title+"  ·  "+tool.title);detail.setText(e.detail);result.setText(e.result);time.setText(DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,I18n.locale(HistoryActivity.this)).format(new Date(e.createdAt)));}
    }
}
