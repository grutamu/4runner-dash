package android.tw.john;

import android.os.Handler;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Pretend radio for the emulator, compiled only into the test copy of the app (FAKE_RADIO=1 app/build.sh).
 * Repeats the messages listed in /data/local/tmp/tw.txt, one per line: what arg1 arg2 hexbytes, all in hex.
 */
public class TWUtil {
    private final List<Handler> handlers = new ArrayList<>();
    public TWUtil() {}
    public int open(short[] ids) { return 0; }
    public void start() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    for (String l : Files.readAllLines(new File("/data/local/tmp/tw.txt").toPath())) {
                        String[] p = l.trim().split(" +");
                        if (p.length < 3) continue;
                        byte[] b = new byte[p.length - 3];
                        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(p[i + 3], 16);
                        for (Handler h : handlers) h.obtainMessage(Integer.parseInt(p[0], 16), Integer.parseInt(p[1], 16), Integer.parseInt(p[2], 16), b.length == 0 ? null : b).sendToTarget();
                    }
                } catch (Exception ignored) { /* no file yet */ }
                try { Thread.sleep(300); } catch (InterruptedException e) { return; }
            }
        });
        t.setDaemon(true); t.start();
    }
    public void stop() {}
    public void close() {}
    public int write(int what, int arg1) { return 0; }
    public int write(int what, int arg1, int arg2) { return 0; }
    public void addHandler(String tag, Handler h) { handlers.add(h); }
    public void removeHandler(String tag) {}
}
