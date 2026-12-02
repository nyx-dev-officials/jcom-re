# -*- coding: utf-8 -*-
# Adds typed codes 12..16 and pairs code 11 with brightness 1%.
import io, sys

BA = 'build/smali/classes3/com/jcomdroid_universal/jh/BrowserApp.smali'
DLG = 'build/smali/classes3/com/jcomdroid_universal/jh/BrowserApp$16.smali'

def rd(p):
    with io.open(p, 'r', encoding='latin-1', newline='') as f:
        return f.read()

def wr(p, s):
    with io.open(p, 'w', encoding='latin-1', newline='') as f:
        f.write(s)

ba = rd(BA)
dlg = rd(DLG)

# ---- 1. field for brightness state ----
anchor = '.field private isUserLeaving:Z'
assert ba.count(anchor) == 1, 'field anchor'
if 'layarRendah' not in ba:
    ba = ba.replace(anchor, anchor + '\n\n.field private layarRendah:Z')

# ---- 2. new methods in BrowserApp ----
METHODS = r'''
.method private pesan(Ljava/lang/String;)V
    .locals 1

    const/4 v0, 0x0

    invoke-static {p0, p1, v0}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V

    return-void
.end method

.method private terapkanLayar(F)V
    .locals 2

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->getWindow()Landroid/app/Window;
    move-result-object v0

    if-nez v0, :selesai

    invoke-virtual {v0}, Landroid/app/Window;->getAttributes()Landroid/view/WindowManager$LayoutParams;
    move-result-object v1

    iput p1, v1, Landroid/view/WindowManager$LayoutParams;->screenBrightness:F

    invoke-virtual {v0, v1}, Landroid/app/Window;->setAttributes(Landroid/view/WindowManager$LayoutParams;)V

    :selesai
    return-void
.end method

.method private layarSatu()V
    .locals 2

    const/4 v0, 0x1
    iput-boolean v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->layarRendah:Z

    const/high16 v0, 0x3c23d70a
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->terapkanLayar(F)V

    const-string v0, "Kecerahan layar 1%."
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->pesan(Ljava/lang/String;)V

    return-void
.end method

.method private layarNormal()V
    .locals 2

    const/4 v0, 0x0
    iput-boolean v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->layarRendah:Z

    const/high16 v0, -0x40800000
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->terapkanLayar(F)V

    const-string v0, "Kecerahan layar normal."
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->pesan(Ljava/lang/String;)V

    return-void
.end method

.method private alihLayar()V
    .locals 2

    iget-boolean v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->layarRendah:Z
    xor-int/lit8 v0, v0, 0x1
    iput-boolean v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->layarRendah:Z

    if-eqz v0, :normal

    const/high16 v0, 0x3c23d70a
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->terapkanLayar(F)V

    return-void

    :normal
    const/high16 v0, -0x40800000
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->terapkanLayar(F)V

    return-void
.end method

.method public kode(Ljava/lang/String;)Z
    .locals 3

    const-string v0, "11"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :k12

    invoke-static {}, Lcom/jcomdroid_universal/jh/JcPrivacy;->alih()V
    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->alihLayar()V

    const/4 v0, 0x1
    return v0

    :k12
    const-string v0, "12"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :k13

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    if-eqz v0, :p12
    invoke-virtual {v0}, Landroid/webkit/WebView;->reload()V
    :p12
    const-string v0, "Halaman dimuat ulang."
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->pesan(Ljava/lang/String;)V

    const/4 v0, 0x1
    return v0

    :k13
    const-string v0, "13"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :k14

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    if-eqz v0, :p13
    iget-object v1, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->baseUrl:Ljava/lang/String;
    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->loadUrl(Ljava/lang/String;)V
    :p13
    const-string v0, "Membuka halaman login CBT."
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->pesan(Ljava/lang/String;)V

    const/4 v0, 0x1
    return v0

    :k14
    const-string v0, "14"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :k15

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/BrowserApp;->webView:Landroid/webkit/WebView;
    if-eqz v0, :p14
    const/4 v1, 0x1
    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->clearCache(Z)V
    invoke-virtual {v0}, Landroid/webkit/WebView;->clearHistory()V
    invoke-virtual {v0}, Landroid/webkit/WebView;->clearFormData()V
    :p14
    invoke-static {}, Landroid/webkit/CookieManager;->getInstance()Landroid/webkit/CookieManager;
    move-result-object v0
    const/4 v1, 0x0
    invoke-virtual {v0, v1}, Landroid/webkit/CookieManager;->removeAllCookies(Landroid/webkit/ValueCallback;)V
    invoke-virtual {v0}, Landroid/webkit/CookieManager;->flush()V

    const-string v0, "Cache dan cookie dibersihkan."
    invoke-direct {p0, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->pesan(Ljava/lang/String;)V

    const/4 v0, 0x1
    return v0

    :k15
    const-string v0, "15"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :k16

    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->layarSatu()V

    const/4 v0, 0x1
    return v0

    :k16
    const-string v0, "16"
    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0

    if-eqz v0, :tidak

    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/BrowserApp;->layarNormal()V

    const/4 v0, 0x1
    return v0

    :tidak
    const/4 v0, 0x0
    return v0
.end method

'''
if 'method public kode(' not in ba:
    hook = '.method public onBackPressed()V'
    assert ba.count(hook) == 1, 'method anchor'
    ba = ba.replace(hook, METHODS.lstrip('\n') + hook)

# ---- 3. dialog dispatch ----
old = '''    :cek11
    const-string v2, "11"
    invoke-virtual {v2, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v2
    if-eqz v2, :salah

    invoke-interface {p1}, Landroid/content/DialogInterface;->dismiss()V

    invoke-static {}, Lcom/jcomdroid_universal/jh/JcPrivacy;->alih()V
    return-void
'''
new = '''    :cek11
    invoke-virtual {v1, v0}, Lcom/jcomdroid_universal/jh/BrowserApp;->kode(Ljava/lang/String;)Z
    move-result v2
    if-eqz v2, :salah

    invoke-interface {p1}, Landroid/content/DialogInterface;->dismiss()V
    return-void
'''
assert dlg.count(old) == 1, 'dialog block'
dlg = dlg.replace(old, new)

wr(BA, ba)
wr(DLG, dlg)
print('patched OK')
