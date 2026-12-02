# -*- coding: utf-8 -*-
"""Build a self-contained test variant of the v1-ai project.

What it changes, and only in these files:
  Splash.smali            launcher goes straight to ExamEntryActivity (skips AlamatWeb/login)
  ExamEntryActivity.smali loadConfig() points at file:///android_asset/fake/ujian.html?n=50
                          and calls checkDevice() directly (no school server needed)
  BrowserApp.smali        enables file access so the WebView can load the bundled page
  assets/fake/*           the fake CBT pages (test/fake-ujian)

The AI pill still opens with code 11 in the "Keluar ujian" dialog, exit is 152298.
This variant is for testing only: it does not touch the canonical base2 project.
"""
import os
import shutil
import sys

REPO = r'C:\Users\bian\jcom-re'
WORK = os.path.join(os.environ.get('TEMP', r'C:\Users\bian\AppData\Local\Temp'), 'jcom')
SRC = os.path.join(WORK, 'base2')
DST = os.path.join(WORK, 'base2fake')
PKG = os.path.join(DST, 'smali', 'classes3', 'com', 'jcomdroid_universal', 'jh')
ASSET_URL = 'file:///android_asset/fake/ujian.html?n=50'


def read(p):
    with open(p, encoding='utf-8', newline='') as f:
        return f.read()


def write(p, s):
    with open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(s)


def copy_project():
    if os.path.isdir(DST):
        print('project exists, reusing', DST)
        return
    print('copying base2 -> base2fake ...')
    shutil.copytree(SRC, DST)


def copy_assets():
    out = os.path.join(DST, 'assets', 'fake')
    os.makedirs(out, exist_ok=True)
    for name in ('index.html', 'ujian.html', 'bank.js', 'solver.js'):
        shutil.copy2(os.path.join(REPO, 'test', 'fake-ujian', name), os.path.join(out, name))
    print('assets/fake:', ', '.join(sorted(os.listdir(out))))


def patch_splash():
    p = os.path.join(PKG, 'Splash.smali')
    s = read(p)
    old = ('const-class v1, Lcom/jcomdroid_universal/jh/AlamatWeb;')
    new = ('const-class v1, Lcom/jcomdroid_universal/jh/ExamEntryActivity;')
    if new in s:
        print('splash: already patched')
        return
    if s.count(old) != 1:
        sys.exit('splash: expected exactly one AlamatWeb reference, found %d' % s.count(old))
    write(p, s.replace(old, new))
    print('splash: destination -> ExamEntryActivity')


LOAD_CONFIG = """.method private loadConfig()V
.locals 2

# fake-exam test build: no school server, load the bundled CBT page
const-string v0, "%s"

iput-object v0, p0, Lcom/jcomdroid_universal/jh/ExamEntryActivity;->examLogin:Ljava/lang/String;

new-instance v0, Lorg/json/JSONObject;

invoke-direct {v0}, Lorg/json/JSONObject;-><init>()V

iput-object v0, p0, Lcom/jcomdroid_universal/jh/ExamEntryActivity;->config:Lorg/json/JSONObject;

invoke-direct {p0}, Lcom/jcomdroid_universal/jh/ExamEntryActivity;->checkDevice()V

return-void
.end method
""" % ASSET_URL


def patch_exam_entry():
    p = os.path.join(PKG, 'ExamEntryActivity.smali')
    s = read(p)
    start = s.find('.method private loadConfig()V')
    if start < 0:
        sys.exit('exam entry: loadConfig not found')
    end = s.find('.end method', start)
    if end < 0:
        sys.exit('exam entry: loadConfig end not found')
    end += len('.end method')
    body = s[start:end]
    if ASSET_URL in body:
        print('exam entry: already patched')
        return
    s = s[:start] + LOAD_CONFIG.rstrip('\n') + s[end:]
    write(p, s)
    print('exam entry: loadConfig -> bundled asset page')


def patch_browserapp():
    p = os.path.join(PKG, 'BrowserApp.smali')
    s = read(p)
    changed = 0
    for sig in ('setAllowFileAccess(Z)V', 'setAllowContentAccess(Z)V'):
        call = 'invoke-virtual {v1, v3}, Landroid/webkit/WebSettings;->%s' % sig
        if 'const/4 v3, 0x1\n\n' + call in s:
            continue
        if s.count(call) != 1:
            sys.exit('browserapp: expected one %s call, found %d' % (sig, s.count(call)))
        s = s.replace(call, 'const/4 v3, 0x1\n\n' + call)
        changed += 1
    if changed:
        write(p, s)
    print('browserapp: file access enabled (%d calls)' % changed)


def main():
    copy_project()
    copy_assets()
    patch_splash()
    patch_exam_entry()
    patch_browserapp()
    print('OK ->', DST)


if __name__ == '__main__':
    main()
