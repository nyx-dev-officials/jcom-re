# -*- coding: utf-8 -*-
# The v2 dialog passed the title String where the listener goes; pass a real null instead.
import io, os

WORK = os.path.join(os.environ.get('TEMP', r'C:/Users/bian/AppData/Local/Temp'), 'jcom')
BA = os.path.join(WORK, 'base2', 'smali', 'classes3', 'com', 'jcomdroid_universal', 'jh', 'BrowserApp.smali')

with io.open(BA, 'r', encoding='latin-1', newline='') as f:
    s = f.read()

head = s.index('.method private showExitDialog()V')
tail = s.index('.end method', head) + len('.end method')
blok = s[head:tail]

blok = blok.replace('.locals 3', '.locals 4', 1)
blok = blok.replace(
    '    const-string v2, "Batal"\n'
    '    invoke-virtual {v1, v2, v2}, Landroid/app/AlertDialog$Builder;->setNegativeButton'
    '(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)'
    'Landroid/app/AlertDialog$Builder;',
    '    const/4 v3, 0x0\n'
    '    const-string v2, "Batal"\n'
    '    invoke-virtual {v1, v2, v3}, Landroid/app/AlertDialog$Builder;->setNegativeButton'
    '(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)'
    'Landroid/app/AlertDialog$Builder;')

s = s[:head] + blok + s[tail:]
with io.open(BA, 'w', encoding='latin-1', newline='') as f:
    f.write(s)
print('dialog fixed')
