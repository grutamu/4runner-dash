package dev.fourrunner.dash;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A banner drawn over whatever is on screen, including CarPlay. */
class AlertOverlay {
    private final Context ctx;
    private final WindowManager wm;
    private View shown;

    AlertOverlay(Context c) { ctx = c; wm = c.getSystemService(WindowManager.class); }

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    boolean show(String title, String text) {
        if (!allowed(ctx)) return false;
        hide();
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(28, 16, 16, 16);
        row.setBackground(box("#15181C", 22, "#2E333B"));
        LinearLayout words = new LinearLayout(ctx);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(label(title, 28, "#F2A33A"));
        words.addView(label(text, 22, "#A3ABB6"));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = label("Dismiss", 24, "#F3F5F7");
        b.setGravity(Gravity.CENTER);
        b.setBackground(box("#20242A", 16, "#20242A"));
        b.setOnClickListener(v -> hide());
        row.addView(b, new LinearLayout.LayoutParams(150, 77));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(850, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = 24;
        try { wm.addView(row, p); shown = row; } catch (RuntimeException e) { return false; }
        View mine = row;
        row.postDelayed(() -> { if (shown == mine) hide(); }, 20000);
        return true;
    }
    void hide() { if (shown != null) { wm.removeView(shown); shown = null; } }

    private TextView label(String s, int px, String color) {
        TextView t = new TextView(ctx);
        t.setText(s); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px); t.setTextColor(Color.parseColor(color));
        return t;
    }
    private static GradientDrawable box(String fill, int radius, String line) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill)); d.setCornerRadius(radius); d.setStroke(1, Color.parseColor(line));
        return d;
    }
}
