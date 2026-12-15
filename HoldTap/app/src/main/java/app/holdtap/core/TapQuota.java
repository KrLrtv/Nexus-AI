package app.holdtap.core;

/** Limit *completed* taps per physical hold. mode=0 is continuous. */
public final class TapQuota {
    private int mode;
    private int completed;
    public void begin(int mode) {
        if (mode!=0 && mode!=2 && mode!=3) throw new IllegalArgumentException("Invalid quota");
        this.mode=mode; this.completed=0;
    }
    public boolean canSend() { return mode==0 || completed<mode; }
    public void completed() {
        if (canSend() && completed<Integer.MAX_VALUE) completed++;
    }
    public int count() { return completed; }
    public int mode() { return mode; }
}
