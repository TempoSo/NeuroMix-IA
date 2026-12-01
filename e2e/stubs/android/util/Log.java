package android.util;

public final class Log {
    public static int d(String tag, String msg) {
        System.out.println("D/" + tag + ": " + msg);
        return 0;
    }
    public static int e(String tag, String msg, Throwable tr) {
        System.out.println("E/" + tag + ": " + msg);
        if (tr != null) tr.printStackTrace();
        return 0;
    }
    public static int i(String tag, String msg) { return d(tag, msg); }
    public static int w(String tag, String msg) { return d(tag, msg); }
}
