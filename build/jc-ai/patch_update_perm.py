# -*- coding: utf-8 -*-
"""Add REQUEST_INSTALL_PACKAGES to a decoded AndroidManifest.xml.

The in-app updater hands a downloaded APK to the system installer. Apps targeting API 26+
must declare this permission or Android refuses to launch the install prompt.

Idempotent: running it twice leaves one entry.

usage: python patch_update_perm.py <project-dir>
"""
import io
import os
import re
import sys

PERM = 'android.permission.REQUEST_INSTALL_PACKAGES'


def main(project):
    p = os.path.join(project, 'AndroidManifest.xml')
    with io.open(p, 'r', encoding='utf-8', newline='') as f:
        s = f.read()
    if PERM in s:
        print('update permission already present')
        return 0

    m = re.search(r'[ \t]*<uses-sdk[^>]*/>\s*\n', s)
    if not m:
        print('uses-sdk not found', file=sys.stderr)
        return 1
    add = ('  <uses-permission android:name="%s" />\n' % PERM)
    s = s[:m.end()] + add + s[m.end():]
    with io.open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(s)
    print('update permission added')
    return 0


if __name__ == '__main__':
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    sys.exit(main(sys.argv[1]))
