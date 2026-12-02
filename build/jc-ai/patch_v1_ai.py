# -*- coding: utf-8 -*-
# v1 (base2) patch: exit dialog (152298 / 11), kode() dispatch, solver teardown.
import io, os, shutil, sys

WORK = os.path.join(os.environ.get('TEMP', r'C:/Users/bian/AppData/Local/Temp'), 'jcom')
BASE = os.environ.get('JCOM_BASE') or os.path.join(WORK, 'base2')
JHD = os.path.join(BASE, 'smali', 'classes3', 'com', 'jcomdroid_universal', 'jh')
BA = os.path.join(JHD, 'BrowserApp.smali')
SRC16 = os.path.join(WORK, 'build', 'smali', 'classes3', 'com', 'jcomdroid_universal', 'jh', 'BrowserApp$16.smali')
DST16 = os.path.join(JHD, 'BrowserApp$16.smali')


def rd(p):
    with io.open(p, 'r', encoding='latin-1', newline='') as f:
        return f.read()


def wr(p, s):
    with io.open(p, 'w', encoding='latin-1', newline='') as f:
        f.write(s)


ba = rd(BA)

# ---------------------------------------------------------------- 1. dialog
OLD_DIALOG = '''.method private showExitDialog()V
    .locals 0

    .line 295
    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->performHardExit()V

    return-void
.end method'''

NEW_DIALOG = '''.method private showExitDialog()V
    .locals 3

    new-instance v0, Landroid/widget/EditText;

    invoke-direct {v0, p0}, Landroid/widget/EditText;-><init>(Landroid/content/Context;)V

    const/16 v1, 0x81
    invoke-virtual {v0, v1}, Landroid/widget/EditText;->setInputType(I)V

    const-string v1, "Kode keluar"
    invoke-virtual {v0, v1}, Landroid/widget/EditText;->setHint(Ljava/lang/CharSequence;)V

    new-instance v1, Landroid/app/AlertDialog$Builder;
    invoke-direct {v1, p0}, Landroid/app/AlertDialog$Builder;-><init>(Landroid/content/Context;)V

    const-string v2, "Keluar ujian"
    invoke-virtual {v1, v2}, Landroid/app/AlertDialog$Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog$Builder;
    move-result-object v1

    const-string v2, "Masukkan kode dari pengawas."
    invoke-virtual {v1, v2}, Landroid/app/AlertDialog$Builder;->setMessage(Ljava/lang/CharSequence;)Landroid/app/AlertDialog$Builder;
    move-result-object v1

    invoke-virtual {v1, v0}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;
    move-result-object v1

    const/4 v2, 0x0
    invoke-virtual {v1, v2}, Landroid/app/AlertDialog$Builder;->setCancelable(Z)Landroid/app/AlertDialog$Builder;
    move-result-object v1

    const-string v2, "Batal"
    invoke-virtual {v1, v2, v2}, Landroid/app/AlertDialog$Builder;->setNegativeButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;
    move-result-object v1

    new-instance v2, Lcom/jcomdroid_universal/jh/BrowserApp$16;
    invoke-direct {v2, p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp$16;-><init>(Lcom/jcomdroid_universal/jh/BrowserApp;Landroid/widget/EditText;)V

    const-string p0, "Keluar"
    invoke-virtual {v1, p0, v2}, Landroid/app/AlertDialog$Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;
    move-result-object p0

    invoke-virtual {p0}, Landroid/app/AlertDialog$Builder;->show()Landroid/app/AlertDialog;

    return-void
.end method'''

if 'Kode keluar' not in ba:
    assert ba.count(OLD_DIALOG) == 1, 'showExitDialog anchor not found'
    ba = ba.replace(OLD_DIALOG, NEW_DIALOG)

# ------------------------------------------------------- 2. exitSekarang/kode
METHODS = '''.method public exitSekarang()V
    .locals 0

    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->performHardExit()V

    return-void
.end method

.method public kode(Ljava/lang/String;)Z
    .locals 2

    const-string v0, "11"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :bukan

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->buka(Landroid/app/Activity;Landroid/webkit/WebView;)V

    const/4 v0, 0x1
    return v0

    :bukan
    const/4 v0, 0x0
    return v0
.end method

'''

if 'method public kode(' not in ba:
    anchor = '.method public onOptionsItemSelected(Landroid/view/MenuItem;)Z'
    assert ba.count(anchor) == 1, 'onOptionsItemSelected anchor'
    ba = ba.replace(anchor, METHODS + anchor)

# ------------------------------------------------------------ 3. onDestroy
OD = '.method protected onDestroy()V\n    .locals 5\n'
if 'JcAiSolver;->lepas' not in ba:
    assert ba.count(OD) == 1, 'onDestroy anchor'
    ba = ba.replace(OD, OD + '\n    invoke-static {}, Lcom/jcomdroid_universal/jh/JcAiSolver;->lepas()V\n')

wr(BA, ba)

# ------------------------------------------------- 4. dialog listener class
if not os.path.exists(DST16):
    shutil.copyfile(SRC16, DST16)
print('patched v1 BrowserApp OK')
