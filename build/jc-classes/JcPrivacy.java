package com.jcomdroid_universal.jh;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Anti-peeking layer: a fine dark mesh over the activity content plus reduced brightness.
 * No visible control - it is toggled from the "Keluar ujian" dialog by typing 11.
 * Every entry point is defensive: this must never be able to stop the exam from opening.
 */
public final class JcPrivacy {

    private static final String TAG = "jcpriv";
    private static View mesh;
    private static Activity act;
    private static boolean nyala;

    private JcPrivacy() {
    }

    public static void pasang(Activity a) {
        try {
            if (a == null || a.getWindow() == null) {
                return;
            }
            View c = a.findViewById(android.R.id.content);
            if (!(c instanceof ViewGroup)) {
                return;
            }
            ViewGroup root = (ViewGroup) c;
            if (root.findViewWithTag(TAG) != null) {
                return;
            }
            Mesh m = new Mesh(a);
            m.setTag(TAG);
            root.addView(m, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            m.setVisibility(View.GONE);
            mesh = m;
            act = a;
            nyala = false;
        } catch (Throwable t) {
            mesh = null;
            act = null;
            nyala = false;
        }
    }

    /** Toggles the layer; called by typing 11 in the exit dialog. */
    public static void alih() {
        try {
            nyala = !nyala;
            if (mesh != null) {
                mesh.setVisibility(nyala ? View.VISIBLE : View.GONE);
            }
            if (act != null && act.getWindow() != null) {
                WindowManager.LayoutParams lp = act.getWindow().getAttributes();
                lp.screenBrightness = nyala
                        ? 0.30f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                act.getWindow().setAttributes(lp);
            }
        } catch (Throwable t) {
            nyala = false;
        }
    }

    static final class Mesh extends View {

        private final Paint garis = new Paint();
        private final Paint selubung = new Paint();
        private final int jarak;
        private final float tebal;

        Mesh(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            jarak = Math.max(4, (int) (3.0f * d));
            tebal = Math.max(1.0f, d);
            garis.setColor(0xB4000000);
            garis.setStrokeWidth(tebal);
            garis.setStyle(Paint.Style.STROKE);
            selubung.setColor(0x33000000);
            setClickable(false);
            setFocusable(false);
            setEnabled(false);
        }

        public boolean onTouchEvent(MotionEvent e) {
            return false;
        }

        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            canvas.drawRect(0, 0, w, h, selubung);
            for (int x = 0; x < w; x += jarak) {
                canvas.drawLine(x, 0, x, h, garis);
            }
            for (int y = 0; y < h; y += jarak) {
                canvas.drawLine(0, y, w, y, garis);
            }
        }
    }
}
