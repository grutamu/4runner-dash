package android.tw.john;

import android.os.Handler;

/** Compile-time stand-in only. The real class is built into the Topway firmware. */
public class TWUtil {
    public TWUtil() {}
    public int open(short[] ids) { throw new RuntimeException("stub"); }
    public void start() {}
    public void stop() {}
    public void close() {}
    public int write(int what, int arg1) { return 0; }
    public int write(int what, int arg1, int arg2) { return 0; }
    public void addHandler(String tag, Handler h) {}
    public void removeHandler(String tag) {}
}
