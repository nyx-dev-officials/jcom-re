# -*- coding: utf-8 -*-
"""Add the exit dialog and the "12" safety (screen pin) toggle to a BrowserApp.

Works on v1 (no AI) and v1-ai (has JcAiSolver) projects. Idempotent: re-running
replaces the generated methods with the same body.

Codes:
  152298  leave the exam (performHardExit)
  11      toggle the AI pill        (only when JcAiSolver is present)
  13      copy this soal + ask the AI   (only when JcAiSolver is present)
  14      copy all soal + ask the AI    (only when JcAiSolver is present)
  15      check GitHub for an update    (only when JcAiSolver is present)
  16      show the quick-ask ball ✦     (only when JcAiSolver is present)
  12      toggle screen pinning      (startLockTask / stopLockTask)

The label chain is :cek13 -> :cek14 -> :cek15 -> :cek16 -> :cek12 (AI builds).
Every label an if-eqz targets must exist, or APKEditor fails with
"Missing target label".

Screen pinning without device-owner provisioning shows Android's own confirmation
dialog the first time; that is the platform rule, not something this patch can skip.

usage: python patch_pin_toggle.py <project-dir>
"""
import io
import os
import sys

PKG = 'com/jcomdroid_universal/jh'


def rd(p):
    with io.open(p, 'r', encoding='latin-1', newline='') as f:
        return f.read()


def wr(p, s):
    with io.open(p, 'w', encoding='latin-1', newline='') as f:
        f.write(s)


DIALOG = '''.method private showExitDialog()V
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

    new-instance v2, Lcom/jcomdroid_universal/jh/JcKode;
    invoke-direct {v2, p0, v0}, Lcom/jcomdroid_universal/jh/JcKode;-><init>(Lcom/jcomdroid_universal/jh/BrowserApp;Landroid/widget/EditText;)V

    const-string p0, "Keluar"
    invoke-virtual {v1, p0, v2}, Landroid/app/AlertDialog$Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;
    move-result-object p0

    invoke-virtual {p0}, Landroid/app/AlertDialog$Builder;->show()Landroid/app/AlertDialog;

    return-void
.end method'''

LISTENER = '''.class public Lcom/jcomdroid_universal/jh/JcKode;
.super Ljava/lang/Object;
.source "JcKode.java"

# interfaces
.implements Landroid/content/DialogInterface$OnClickListener;

# instance fields
.field final a:Lcom/jcomdroid_universal/jh/BrowserApp;
.field final b:Landroid/widget/EditText;

# direct methods
.method public constructor <init>(Lcom/jcomdroid_universal/jh/BrowserApp;Landroid/widget/EditText;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jcomdroid_universal/jh/JcKode;->a:Lcom/jcomdroid_universal/jh/BrowserApp;
    iput-object p2, p0, Lcom/jcomdroid_universal/jh/JcKode;->b:Landroid/widget/EditText;

    return-void
.end method

# virtual methods
.method public onClick(Landroid/content/DialogInterface;I)V
    .locals 3

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/JcKode;->b:Landroid/widget/EditText;
    invoke-virtual {v0}, Landroid/widget/EditText;->getText()Landroid/text/Editable;
    move-result-object v0
    invoke-virtual {v0}, Ljava/lang/Object;->toString()Ljava/lang/String;
    move-result-object v0
    invoke-virtual {v0}, Ljava/lang/String;->trim()Ljava/lang/String;
    move-result-object v0

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/JcKode;->a:Lcom/jcomdroid_universal/jh/BrowserApp;

    const-string v2, "152298"
    invoke-virtual {v2, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v2
    if-eqz v2, :coba

    invoke-virtual {v1}, Lcom/jcomdroid_universal/jh/BrowserApp;->exitSekarang()V
    return-void

    :coba
    invoke-virtual {v1, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->kode(Ljava/lang/String;)Z
    move-result v2
    if-eqz v2, :salah

    invoke-interface {p1}, Landroid/content/DialogInterface;->dismiss()V
    return-void

    :salah
    const-string v0, "Kode salah."
    const/4 v2, 0x1
    invoke-static {v1, v0, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
    move-result-object v0
    invoke-virtual {v0}, Landroid/widget/Toast;->show()V

    return-void
.end method
'''

PIN = '''    const-string v0, "12"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :bukan

    const-string v0, "activity"
    invoke-virtual {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->getSystemService(Ljava/lang/String;)Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Landroid/app/ActivityManager;
    invoke-virtual {v0}, Landroid/app/ActivityManager;->getLockTaskModeState()I
    move-result v1

    if-eqz v1, :nyala

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->stopLockTask()V

    const-string v1, "Safety OFF: layar bebas."
    const/4 v2, 0x0
    invoke-static {p0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
    move-result-object v1
    invoke-virtual {v1}, Landroid/widget/Toast;->show()V

    const/4 v0, 0x1
    return v0

    :nyala
    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->startLockTask()V

    const-string v1, "Safety ON: layar terkunci."
    const/4 v2, 0x0
    invoke-static {p0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
    move-result-object v1
    invoke-virtual {v1}, Landroid/widget/Toast;->show()V

    const/4 v0, 0x1
    return v0
'''


def kode_method(has_ai, updater=False):
    updater = updater or has_ai
    after15 = ':cek16' if has_ai else ':cek12'
    nxt = ':cek15' if updater else after15
    ai = ''
    if has_ai:
        ai = '''    const-string v0, "11"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :cek13

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->buka(Landroid/app/Activity;Landroid/webkit/WebView;)V

    const/4 v0, 0x1
    return v0

    :cek13
    const-string v0, "13"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :cek14

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->salinKeAi(Landroid/app/Activity;Landroid/webkit/WebView;)V

    const/4 v0, 0x1
    return v0

    :cek14
    const-string v0, "14"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, ''' + nxt + '''

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->salinSemua(Landroid/app/Activity;Landroid/webkit/WebView;)V

    const/4 v0, 0x1
    return v0

'''
    upd = ''
    if updater:
        panggil = ('''    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->cekPembaruan(Landroid/app/Activity;Landroid/webkit/WebView;)V
''' if has_ai else
                 '''    invoke-static {p0}, Lcom/jcomdroid_universal/jh/JcUpdater;->cek(Landroid/app/Activity;)V
''')
        upd = '''    :cek15
    const-string v0, "15"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, ''' + after15 + '''

''' + panggil + '''
    const/4 v0, 0x1
    return v0

    ''' + after15 + '''
'''
    # 16: the quick-ask ball. Only an AI build knows JcAiSolver, so the whole
    # block (and the label 15 falls through to) exists only when has_ai.
    bola = ''
    if has_ai:
        awal = '' if updater else '    :cek16\n'
        bola = awal + '''    const-string v0, "16"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :cek12

    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    invoke-static {p0, v1}, Lcom/jcomdroid_universal/jh/JcAiSolver;->bola(Landroid/app/Activity;Landroid/webkit/WebView;)V

    const/4 v0, 0x1
    return v0

'''
    ekor = '    :cek12\n' if (has_ai or not updater) else ''
    return ('.method public kode(Ljava/lang/String;)Z\n'
            '    .locals 3\n\n'
            + ai + upd + bola + ekor + PIN +
            '\n    :bukan\n'
            '    const/4 v0, 0x0\n\n'
            '    return v0\n.end method')


def replace_method(s, signature, body):
    start = s.find(signature)
    if start < 0:
        return None
    end = s.find('.end method', start)
    if end < 0:
        sys.exit('end of %s not found' % signature)
    return s[:start] + body + s[end + len('.end method'):]


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    if len(args) != 1:
        sys.exit(__doc__)
    updater = '--updater' in flags
    project = args[0].rstrip('/\\')
    jhd = os.path.join(project, 'smali', 'classes3', *PKG.split('/'))
    ba_path = os.path.join(jhd, 'BrowserApp.smali')
    ba = rd(ba_path)
    has_ai = 'JcAiSolver' in ba

    # 1. listener class
    wr(os.path.join(jhd, 'JcKode.smali'), LISTENER)

    # 2. exit dialog
    if 'Kode keluar' not in ba:
        start = ba.find('.method private showExitDialog()V')
        if start < 0:
            sys.exit('showExitDialog not found')
        end = ba.find('.end method', start) + len('.end method')
        ba = ba[:start] + DIALOG + ba[end:]

    # 3. exitSekarang
    if '.method public exitSekarang()V' not in ba:
        wrap = ('.method public exitSekarang()V\n'
                '    .locals 0\n\n'
                '    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->performHardExit()V\n\n'
                '    return-void\n.end method\n\n')
        anchor = '.method public onOptionsItemSelected(Landroid/view/MenuItem;)Z'
        if anchor not in ba:
            sys.exit('onOptionsItemSelected anchor missing')
        ba = ba.replace(anchor, wrap + anchor, 1)

    # 4. kode(): 11 (optional) + 15 (optional) + 12
    new_kode = kode_method(has_ai, updater)
    replaced = replace_method(ba, '.method public kode(Ljava/lang/String;)Z', new_kode)
    if replaced is None:
        anchor = '.method public onOptionsItemSelected(Landroid/view/MenuItem;)Z'
        ba = ba.replace(anchor, new_kode + '\n\n' + anchor, 1)
    else:
        ba = replaced

    wr(ba_path, ba)
    print('pin toggle patched: ai=%s updater=%s' % (has_ai, updater))


if __name__ == '__main__':
    main()
