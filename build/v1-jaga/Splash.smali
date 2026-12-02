.class public Lcom/jcomdroid_universal/jh/Splash;
.super Landroidx/appcompat/app/AppCompatActivity;
.source "Splash.java"


# instance fields
.field private final splashHandler:Landroid/os/Handler;


# direct methods
.method public static synthetic $r8$lambda$RWOcq3jVpWy6vKElvLX0K0dd6JU(Lcom/jcomdroid_universal/jh/Splash;)V
    .locals 0

    invoke-direct {p0}, Lcom/jcomdroid_universal/jh/Splash;->lambda$onCreate$0()V

    return-void
.end method

.method public constructor <init>()V
    .locals 2

    invoke-direct {p0}, Landroidx/appcompat/app/AppCompatActivity;-><init>()V

    new-instance v0, Landroid/os/Handler;

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v1

    invoke-direct {v0, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    iput-object v0, p0, Lcom/jcomdroid_universal/jh/Splash;->splashHandler:Landroid/os/Handler;

    return-void
.end method

.method private synthetic lambda$onCreate$0()V
    .locals 2

    new-instance v0, Landroid/content/Intent;

    const-class v1, Lcom/jcomdroid_universal/jh/AlamatWeb;

    invoke-direct {v0, p0, v1}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V

    invoke-virtual {p0, v0}, Lcom/jcomdroid_universal/jh/Splash;->startActivity(Landroid/content/Intent;)V

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/Splash;->finish()V

    return-void
.end method

.method jalankan()V
    .locals 3

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash;->splashHandler:Landroid/os/Handler;

    new-instance v1, Lcom/jcomdroid_universal/jh/Splash$$ExternalSyntheticLambda0;

    invoke-direct {v1, p0}, Lcom/jcomdroid_universal/jh/Splash$$ExternalSyntheticLambda0;-><init>(Lcom/jcomdroid_universal/jh/Splash;)V

    const-wide/16 v2, 0xbb8

    invoke-virtual {v0, v1, v2, v3}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z

    return-void
.end method

.method sudahAktif()Z
    .locals 3

    const-string v0, "jc"

    const/4 v1, 0x0

    invoke-virtual {p0, v0, v1}, Landroid/content/Context;->getSharedPreferences(Ljava/lang/String;I)Landroid/content/SharedPreferences;

    move-result-object v0

    const-string v1, "akt"

    const/4 v2, 0x0

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getBoolean(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method simpanAktif()V
    .locals 3

    const-string v0, "jc"

    const/4 v1, 0x0

    invoke-virtual {p0, v0, v1}, Landroid/content/Context;->getSharedPreferences(Ljava/lang/String;I)Landroid/content/SharedPreferences;

    move-result-object v0

    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    const-string v1, "akt"

    const/4 v2, 0x1

    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences$Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences$Editor;

    move-result-object v0

    invoke-interface {v0}, Landroid/content/SharedPreferences$Editor;->apply()V

    return-void
.end method

.method mati()V
    .locals 4

    const-string v1, "Kode aktivasi salah"

    const/4 v2, 0x0

    invoke-static {p0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V

    new-instance v0, Landroid/os/Handler;

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v1

    invoke-direct {v0, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    new-instance v1, Lcom/jcomdroid_universal/jh/Splash$3;

    invoke-direct {v1}, Lcom/jcomdroid_universal/jh/Splash$3;-><init>()V

    const-wide/16 v2, 0x7d0

    invoke-virtual {v0, v1, v2, v3}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z

    return-void
.end method

.method mintaKode()V
    .locals 3

    new-instance v0, Landroid/widget/EditText;

    invoke-direct {v0, p0}, Landroid/widget/EditText;-><init>(Landroid/content/Context;)V

    const-string v1, "Masukkan kode"

    invoke-virtual {v0, v1}, Landroid/widget/EditText;->setHint(Ljava/lang/CharSequence;)V

    new-instance v1, Landroid/app/AlertDialog$Builder;

    invoke-direct {v1, p0}, Landroid/app/AlertDialog$Builder;-><init>(Landroid/content/Context;)V

    const-string v2, "Aktivasi"

    invoke-virtual {v1, v2}, Landroid/app/AlertDialog$Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog$Builder;

    invoke-virtual {v1, v0}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;

    new-instance v2, Lcom/jcomdroid_universal/jh/Splash$1;

    invoke-direct {v2, p0, v0}, Lcom/jcomdroid_universal/jh/Splash$1;-><init>(Lcom/jcomdroid_universal/jh/Splash;Landroid/widget/EditText;)V

    const-string v0, "Masuk"

    invoke-virtual {v1, v0, v2}, Landroid/app/AlertDialog$Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;

    new-instance v2, Lcom/jcomdroid_universal/jh/Splash$2;

    invoke-direct {v2, p0}, Lcom/jcomdroid_universal/jh/Splash$2;-><init>(Lcom/jcomdroid_universal/jh/Splash;)V

    const-string v0, "Keluar"

    invoke-virtual {v1, v0, v2}, Landroid/app/AlertDialog$Builder;->setNegativeButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;

    const/4 v0, 0x0

    invoke-virtual {v1, v0}, Landroid/app/AlertDialog$Builder;->setCancelable(Z)Landroid/app/AlertDialog$Builder;

    invoke-virtual {v1}, Landroid/app/AlertDialog$Builder;->show()Landroid/app/AlertDialog;

    move-result-object v0

    return-void
.end method


# virtual methods
.method protected onCreate(Landroid/os/Bundle;)V
    .locals 1

    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V

    sget p1, Lcom/jcomdroid_universal/jh/R$layout;->activity_splash:I

    invoke-virtual {p0, p1}, Lcom/jcomdroid_universal/jh/Splash;->setContentView(I)V

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/Splash;->sudahAktif()Z

    move-result p1

    if-nez p1, :cond_0

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/Splash;->mintaKode()V

    return-void

    :cond_0
    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/Splash;->jalankan()V

    return-void
.end method

.method protected onDestroy()V
    .locals 2

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash;->splashHandler:Landroid/os/Handler;

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/os/Handler;->removeCallbacksAndMessages(Ljava/lang/Object;)V

    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onDestroy()V

    return-void
.end method

.method public onWindowFocusChanged(Z)V
    .locals 1

    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onWindowFocusChanged(Z)V

    if-eqz p1, :cond_0

    invoke-virtual {p0}, Lcom/jcomdroid_universal/jh/Splash;->getWindow()Landroid/view/Window;

    move-result-object p1

    invoke-virtual {p1}, Landroid/view/Window;->getDecorView()Landroid/view/View;

    move-result-object p1

    const/16 v0, 0x1706

    invoke-virtual {p1, v0}, Landroid/view/View;->setSystemUiVisibility(I)V

    :cond_0
    return-void
.end method
