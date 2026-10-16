#!/usr/bin/env python3
"""Set android:versionCode in a built APK's binary AndroidManifest.xml (in place, same size).
Used only on the builder's own output when the project sets its version outside Gradle.
Usage: set_version_code.py <in.apk> <out.apk> <code>"""
import struct, sys, zipfile

VERSION_CODE_ATTR = 0x0101021B

def patch(axml: bytes, code: int) -> bytes:
    b = bytearray(axml)
    off = struct.unpack_from("<HHI", b, 0)[1]  # header size of the XML chunk
    res_ids = []
    while off < len(b):
        ctype, hsize, csize = struct.unpack_from("<HHI", b, off)
        if ctype == 0x0180:  # resource map
            n = (csize - hsize) // 4
            res_ids = list(struct.unpack_from(f"<{n}I", b, off + hsize))
        elif ctype == 0x0102:  # start element
            ext = off + hsize
            attr_start, attr_size, attr_count = struct.unpack_from("<HHH", b, ext + 8)
            for i in range(attr_count):
                a = ext + attr_start + i * attr_size
                name_idx = struct.unpack_from("<I", b, a + 4)[0]
                if name_idx < len(res_ids) and res_ids[name_idx] == VERSION_CODE_ATTR:
                    struct.pack_into("<I", b, a + 8, 0xFFFFFFFF)  # no raw string
                    struct.pack_into("<HBBI", b, a + 12, 8, 0, 0x10, code)  # TYPE_INT_DEC
                    return bytes(b)
            raise SystemExit("versionCode attribute not found on the first element")
        off += csize
    raise SystemExit("No manifest element found")

src, dst, code = sys.argv[1], sys.argv[2], int(sys.argv[3])
with zipfile.ZipFile(src) as zi, zipfile.ZipFile(dst, "w") as zo:
    for info in zi.infolist():
        if info.filename.startswith("META-INF/") and info.filename.upper().endswith((".SF", ".RSA", ".DSA", ".EC", "MANIFEST.MF")):
            continue  # old signature; the APK is re-signed after this
        data = zi.read(info.filename)
        if info.filename == "AndroidManifest.xml":
            data = patch(data, code)
        zo.writestr(info, data)
print(f"versionCode set to {code}")
