package dev.fourrunner.dash;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What is playing when it is not the tuner: any app that tells Android (a media session), or a phone's music through
 * the radio's own Bluetooth app. Song names are only passed to the page, never saved.
 */
class NowPlaying {
    private static final String TW_BT = "com.tw.bt", ID3 = "com.unisound.intent.action.SEND_ID3_INFO", ASK = "com.unisound.intent.action.GET_ID3_INFO";
    private final App app;
    private final ComponentName access;
    private volatile MediaController current;
    // Bluetooth music. The radio repeats the last song long after it ended, so only a moving position counts as playing.
    private String btTitle = "", btArtist = "";
    private long btPosition = -1, btMovedAt, askedAt = -30_000;

    NowPlaying(App a) {
        app = a;
        access = new ComponentName(a, MediaAccess.class);
        a.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { try { bluetooth(i.getExtras()); } catch (RuntimeException ignored) { /* another app's odd data */ } }
        }, new IntentFilter(ID3));
    }
    private synchronized void bluetooth(Bundle b) {
        if (b == null) return;
        String t = text(b.getString("musicTitle"));
        Object p = b.get("musicProgress");
        long at = -1;
        try { at = Long.parseLong(String.valueOf(p)); } catch (NumberFormatException ignored) { }
        if (t.equals(btTitle) && at >= 0 && btPosition >= 0 && at != btPosition) btMovedAt = SystemClock.elapsedRealtime();
        btTitle = t; btArtist = text(b.getString("musicArtist")); btPosition = at;
    }
    private static String text(CharSequence s) { return s == null ? "" : s.toString().trim(); }

    private boolean allowed() {
        String on = android.provider.Settings.Secure.getString(app.getContentResolver(), "enabled_notification_listeners");
        if (on != null) for (String s : on.split(":")) if (access.equals(ComponentName.unflattenFromString(s))) return true;
        return false;
    }

    /** Called about once a second by the page while the dash is in front. */
    JSONObject json(boolean on) throws JSONException {
        JSONObject o = new JSONObject().put("allowed", allowed()).put("app", "").put("title", "").put("artist", "").put("playing", false)
            .put("audio", app.getSystemService(AudioManager.class).isMusicActive()); // some app is making sound, not which. Needs no permission
        if (!on) { current = null; return o; }
        MediaController best = null;
        if (o.getBoolean("allowed")) try {
            for (MediaController c : app.getSystemService(MediaSessionManager.class).getActiveSessions(access)) { // most recent first
                if (best == null && (playing(c) || !title(c).isEmpty())) best = c;
                if (playing(c) && !playing(best)) best = c;
            }
        } catch (SecurityException e) { o.put("allowed", false); }
        long now = SystemClock.elapsedRealtime();
        synchronized (this) {
            if (app.volume.btConnected == 1 && now - askedAt > 30_000) { askedAt = now; app.sendBroadcast(new Intent(ASK).setPackage(TW_BT)); }
            boolean bt = !btTitle.isEmpty() && app.volume.btConnected == 1 && btMovedAt > 0 && now - btMovedAt < 4_000;
            if (bt && (best == null || !playing(best))) { current = null; return o.put("app", "Bluetooth").put("title", btTitle).put("artist", btArtist).put("playing", true); }
        }
        current = best;
        if (best == null) return o;
        MediaMetadata m = best.getMetadata();
        String artist = m == null ? "" : text(m.getText(MediaMetadata.METADATA_KEY_ARTIST));
        if (artist.isEmpty() && m != null) artist = text(m.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
        return o.put("app", name(best.getPackageName())).put("title", title(best)).put("artist", artist).put("playing", playing(best));
    }
    private static boolean playing(MediaController c) { PlaybackState s = c == null ? null : c.getPlaybackState(); return s != null && s.getState() == PlaybackState.STATE_PLAYING; }
    private static String title(MediaController c) {
        MediaMetadata m = c.getMetadata();
        if (m == null) return "";
        String t = text(m.getText(MediaMetadata.METADATA_KEY_TITLE));
        return t.isEmpty() ? text(m.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)) : t;
    }
    private String name(String pkg) {
        if (pkg.equals(MainActivity.CARPLAY)) return "CarPlay";
        if (pkg.equals(TW_BT) || pkg.equals("com.android.bluetooth")) return "Bluetooth";
        PackageManager pm = app.getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (PackageManager.NameNotFoundException e) { return "Media"; }
    }

    boolean control(String cmd) {
        MediaController c = current;
        if (c == null) return app.volume.call(cmd.equals("next") ? Volume.BT_NEXT : cmd.equals("prev") ? Volume.BT_PREV : Volume.BT_PLAY);
        MediaController.TransportControls t = c.getTransportControls();
        if (cmd.equals("next")) t.skipToNext(); else if (cmd.equals("prev")) t.skipToPrevious(); else if (playing(c)) t.pause(); else t.play();
        return true;
    }
}
