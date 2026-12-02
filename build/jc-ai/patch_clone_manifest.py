# -*- coding: utf-8 -*-
"""Give a decoded project a second application ID so it installs beside the original.

Only the manifest identity is changed. Class names, smali package, resource ids and
the R class all stay at com.jcomdroid_universal.jh, which is legal: applicationId
and Java package are independent. The app does not call getPackageName() anywhere,
so nothing else needs to move.

usage: python patch_clone_manifest.py <project-dir> <new-app-id> [label]
"""
import io
import re
import sys

OLD = 'com.jcomdroid_universal.jh'
# These are identity strings (authorities / permission names), not class names.
IDENTITY_SUFFIXES = (
    'DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
    'androidx-startup',
    'com.squareup.picasso',
)


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    project, new_id = sys.argv[1], sys.argv[2]
    label = sys.argv[3] if len(sys.argv) > 3 else None

    path = project.rstrip('/\\') + '/AndroidManifest.xml'
    with io.open(path, encoding='utf-8', newline='') as f:
        s = f.read()

    old_attr = 'package="%s"' % OLD
    new_attr = 'package="%s"' % new_id
    if old_attr in s:
        s = s.replace(old_attr, new_attr, 1)
    elif new_attr not in s:
        sys.exit('neither old nor new package attribute found')

    for suffix in IDENTITY_SUFFIXES:
        old = OLD + '.' + suffix
        if old in s:
            s = s.replace(old, new_id + '.' + suffix)

    if label:
        start = s.find('<application')
        if start < 0:
            sys.exit('<application> not found')
        end = s.find('>', start)
        tag = s[start:end]
        if 'android:label="' in tag:
            tag = re.sub(r'android:label="[^"]*"', 'android:label="%s"' % label, tag, count=1)
        else:
            tag = tag.replace('<application', '<application android:label="%s"' % label, 1)
        s = s[:start] + tag + s[end:]

    with io.open(path, 'w', encoding='utf-8', newline='') as f:
        f.write(s)

    # guard: component class names must still point at the old Java package
    assert ('android:name="%s.Splash"' % OLD) in s
    assert ('android:name="%s.Splash"' % new_id) not in s
    print('clone manifest OK: %s -> %s%s' % (OLD, new_id, '  label="%s"' % label if label else ''))


if __name__ == '__main__':
    main()
