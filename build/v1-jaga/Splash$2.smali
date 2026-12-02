.class Lcom/jcomdroid_universal/jh/Splash$2;
.super Ljava/lang/Object;
.source "Splash.java"

.implements Landroid/content/DialogInterface$OnClickListener;

# instance fields
.field final $ga:Lcom/jcomdroid_universal/jh/Splash;

# direct methods
.method constructor <init>(Lcom/jcomdroid_universal/jh/Splash;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/jcomdroid_universal/jh/Splash$2;->$ga:Lcom/jcomdroid_universal/jh/Splash;

    return-void
.end method


# virtual methods
.method public onClick(Landroid/content/DialogInterface;I)V
    .locals 1

    iget-object v0, p0, Lcom/jcomdroid_universal/jh/Splash$2;->$ga:Lcom/jcomdroid_universal/jh/Splash;

    invoke-virtual {v0}, Lcom/jcomdroid_universal/jh/Splash;->finish()V

    return-void
.end method
