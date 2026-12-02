# -*- coding: utf-8 -*-
# Add/replace classes5.dex inside an APK, stored uncompressed so ART can load it.
import shutil, sys, zipfile

apk, dex = sys.argv[1], sys.argv[2]
tmp = apk + '.new'
with zipfile.ZipFile(apk, 'r') as zin:
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            if item.filename == 'classes5.dex':
                continue
            data = zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            zout.writestr(info, data)
        with open(dex, 'rb') as f:
            blob = f.read()
        info = zipfile.ZipInfo('classes5.dex', date_time=(2026, 12, 2, 0, 0, 0))
        info.compress_type = zipfile.ZIP_STORED
        info.external_attr = 0o644 << 16
        zout.writestr(info, blob)
shutil.move(tmp, apk)
print('classes5.dex injected (%d bytes)' % len(open(dex, 'rb').read()))
