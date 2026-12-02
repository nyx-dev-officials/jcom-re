.class Lcom/jcomdroid_universal/jh/Splash$1;
.super Ljava/lang/Object;
.source "Splash.java"

.implements Landroid/content/DialogInterface$OnClickListener;

# instance fields
.field final $et:Landroid/widget/EditText;

.field final $ga:Lcom/jcomdroid_universal/jh/Splash;


# direct methods
.method constructor <init>(Lcom/jcomdroid_universal/jh/Splash;Landroid/widget/EditText;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jcomdroid_universal/jh/Splash$1;->$ga:Lcom/jcomdroid_universal/jh/Splash;

    iput-object p2, p0, Lcom/jcomdroid_universal/jh/Splash$1;->$et:Landroid/widget/EditText;

    return-void
.end method


# virtual methods
.method public onClick(Landroid/content/DialogInterface;I)V
    .locals 3

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash$1;->$et:Landroid/widget/EditText;

    invoke-virtual {v0}, Landroid/widget/EditText;->getText()Landroid/text/Editable;

    move-result-object v0

    invoke-virtual {v0}, Ljava/lang/Object;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v0}, Ljava/lang/String;->trim()Ljava/lang/String;

    move-result-object v0

    const-string v1, "152298"

    invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v1

    if-eqz v1, :salah

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash$1;->$ga:Lcom/jcomdroid_universal/jh/Splash;

    invoke-virtual {v0}, Lcom/jcomdroid_universal/jh/Splash;->simpanAktif()V

    invoke-virtual {v0}, Lcom/jcomdroid_universal/jh/Splash;->jalankan()V

    return-void

    :salah
    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash$1;->$ga:Lcom/jcomdroid_universal/jh/Splash;

    invoke-virtual {v0}, Lcom/jcomdroid_universal/jh/Splash;->mati()V

    return-void
.end method
