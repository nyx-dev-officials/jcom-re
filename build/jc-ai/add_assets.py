# -*- coding: utf-8 -*-
"""Add files under a directory into an APK (zip) that APKEditor built.

APKEditor writes only files it indexed when the project was decoded, so files
added to <project>/assets/ afterwards are silently dropped. This injects them
into the unsigned APK before zipalign/sign.

usage: python add_assets.py <apk> <src-dir> <dest-prefix>
"""
import os
import sys
import zipfile


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    apk, src, prefix = sys.argv[1], sys.argv[2], sys.argv[3].strip('/')
    if not os.path.isdir(src):
        sys.exit('no such dir: ' + src)

    wanted = []
    for root, _, files in os.walk(src):
        for name in files:
            full = os.path.join(root, name)
            rel = os.path.relpath(full, src).replace('\\', '/')
            wanted.append((full, prefix + '/' + rel))

    with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
        have = set(z.namelist())
        added = 0
        for full, dest in wanted:
            if dest in have:
                continue
            z.write(full, dest)
            added += 1
    print('injected %d/%d files under %s/' % (added, len(wanted), prefix))

    with zipfile.ZipFile(apk) as z:
        got = [n for n in z.namelist() if n.startswith(prefix + '/')]
    if len(got) != len(wanted):
        sys.exit('verify failed: %d expected, %d present' % (len(wanted), len(got)))
    for n in sorted(got):
        print('  ' + n)


if __name__ == '__main__':
    main()
