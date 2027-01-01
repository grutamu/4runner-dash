package dev.fourrunner.dash;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The two things drawn over other apps: alert banners, and the small readout over CarPlay.
 * Neither may cover the backup camera, so both are removed as soon as the radio reports reverse.
 */
class Overlays {
    private final Context ctx;
    private final WindowManager wm;
    private View banner;
    private LinearLayout strip;
    private String stripCorner = "";
    /** Set when the dash opens CarPlay, cleared when the dash is back on screen or opens something else. */
    volatile boolean carplay;

    Overlays(Context c) { ctx = c; wm = c.getSystemService(WindowManager.class); }

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    boolean alert(String title, String text) {
        if (!allowed(ctx)) return false;
        banner = remove(banner);
        LinearLayout row = box(new LinearLayout(ctx), "#15181C", 22, "#2E333B");
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(28, 16, 16, 16);
        LinearLayout words = new LinearLayout(ctx);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(label(title, 28, "#F2A33A"));
        words.addView(label(text, 22, "#A3ABB6"));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = box(label("Dismiss", 24, "#F3F5F7"), "#20242A", 16, "#20242A");
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(v -> banner = remove(banner));
        row.addView(b, new LinearLayout.LayoutParams(150, 77));
        WindowManager.LayoutParams p = params(850, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.y = 24;
        try { wm.addView(row, p); } catch (RuntimeException e) { return false; }
        banner = row;
        row.postDelayed(() -> { if (banner == row) banner = remove(banner); }, 20000);
        return true;
    }

    /** Whether an alert is on screen. */
    boolean showing() { return banner != null; }

    /** Draw or refresh the readout; called once a second. */
    void readout(boolean show, String corner, String[][] values) {
        if (!show || !carplay || !allowed(ctx)) { strip = (LinearLayout) remove(strip); return; }
        if (strip != null && !corner.equals(stripCorner)) strip = (LinearLayout) remove(strip);
        if (strip == null) {
            LinearLayout s = box(new LinearLayout(ctx), "#E615181C", 20, "#2E333B");
            s.setPadding(8, 8, 8, 8);
            for (String[] v : values) {
                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(16, 0, 16, 0);
                TextView n = label("", 30, "#F3F5F7"), u = label(v[1], 20, "#A3ABB6");
                n.setGravity(Gravity.CENTER); u.setGravity(Gravity.CENTER);
                cell.addView(n); cell.addView(u);
                s.addView(cell);
            }
            s.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            WindowManager.LayoutParams p = params(-2, (corner.startsWith("t") ? Gravity.TOP : Gravity.BOTTOM) | (corner.endsWith("l") ? Gravity.LEFT : Gravity.RIGHT));
            p.x = 18; p.y = 18;
            try { wm.addView(s, p); } catch (RuntimeException e) { return; }
            strip = s; stripCorner = corner;
        }
        for (int i = 0; i < values.length; i++) ((TextView) ((LinearLayout) strip.getChildAt(i)).getChildAt(0)).setText(values[i][0]);
    }

    void hideReadout() { strip = (LinearLayout) remove(strip); }
    void clearForCamera() { banner = remove(banner); strip = (LinearLayout) remove(strip); }

    private View remove(View v) { if (v != null) try { wm.removeViewImmediate(v); } catch (RuntimeException ignored) { } return null; }
    private static WindowManager.LayoutParams params(int width, int gravity) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        return p;
    }
    private TextView label(String s, int px, String color) {
        TextView t = new TextView(ctx);
        t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px); t.setTextColor(Color.parseColor(color));
        return t;
    }
    private static <T extends View> T box(T v, String fill, int radius, String line) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill)); d.setCornerRadius(radius); d.setStroke(1, Color.parseColor(line));
        v.setBackground(d);
        return v;
    }
}
