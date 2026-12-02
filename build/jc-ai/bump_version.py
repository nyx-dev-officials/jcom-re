# -*- coding: utf-8 -*-
"""Set android:versionCode / android:versionName in a decoded AndroidManifest.xml.

The release tag and the versionCode must match (see AGENTS.md): the in-app updater compares the
numeric part of the GitHub tag against PackageInfo.versionCode, so a tag that never moves means
no update is ever offered.

usage: python bump_version.py <project-dir> <versionCode> [versionName]
       python bump_version.py --show <project-dir>
"""
import io
import os
import re
import sys


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    if sys.argv[1] == '--show':
        p = os.path.join(sys.argv[2], 'AndroidManifest.xml')
        with io.open(p, 'r', encoding='utf-8', newline='') as f:
            s = f.read()
        code = re.search(r'android:versionCode="(\d+)"', s)
        name = re.search(r'android:versionName="([^"]*)"', s)
        print('%s %s' % (code.group(1) if code else '?', name.group(1) if name else '?'))
        return 0

    project = sys.argv[1].rstrip('/\\')
    code = int(sys.argv[2])
    name = sys.argv[3] if len(sys.argv) > 3 else '%d.0' % code
    p = os.path.join(project, 'AndroidManifest.xml')
    with io.open(p, 'r', encoding='utf-8', newline='') as f:
        s = f.read()

    s2, n1 = re.subn(r'android:versionCode="\d+"',
                     'android:versionCode="%d"' % code, s, count=1)
    s2, n2 = re.subn(r'android:versionName="[^"]*"',
                     'android:versionName="%s"' % name, s2, count=1)
    if not n1 or not n2:
        print('version attrs not found in %s' % p, file=sys.stderr)
        return 1
    if s2 != s:
        with io.open(p, 'w', encoding='utf-8', newline='') as f:
            f.write(s2)
        print('bumped %s -> versionCode %d, versionName %s' % (project, code, name))
    else:
        print('already versionCode %d, versionName %s' % (code, name))
    return 0


if __name__ == '__main__':
    sys.exit(main())
