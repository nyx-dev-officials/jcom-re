# -*- coding: utf-8 -*-
"""Remove the v1 activation dialog from a clone so first launch matches the original.

The v1 rebuild gates Splash behind a "Aktivasi" dialog (one-time per install). The
original Play app has no such dialog, so a clone that is meant to look/behave like the
original should skip it. Only Splash.sudahAktif() is rewritten to return true; the
activation code path is left in place (unused) and the v1-locked build keeps it.

usage: python patch_clone_no_activation.py <project-dir>
"""
import io
import sys

BODY = '''.method sudahAktif()Z
    .locals 1

    const/4 v0, 0x1

    return v0
.end method'''


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    path = (sys.argv[1].rstrip('/\\')
            + '/smali/classes3/com/jcomdroid_universal/jh/Splash.smali')
    with io.open(path, encoding='latin-1', newline='') as f:
        s = f.read()

    start = s.find('.method sudahAktif()Z')
    if start < 0:
        sys.exit('sudahAktif not found')
    end = s.find('.end method', start)
    if end < 0:
        sys.exit('sudahAktif end not found')
    end += len('.end method')

    s = s[:start] + BODY + s[end:]
    with io.open(path, 'w', encoding='latin-1', newline='') as f:
        f.write(s)
    print('splash: sudahAktif() -> true (no activation dialog)')


if __name__ == '__main__':
    main()
