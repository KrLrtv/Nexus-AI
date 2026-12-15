package app.holdtap;
import android.content.Context;
import android.content.SharedPreferences;
public final class Prefs {
    private final SharedPreferences p;
    public Prefs(Context c) { p=c.getSharedPreferences("holdtap",Context.MODE_PRIVATE); }
    public int size() { return clamp(p.getInt("size",72),36,160); }
    public int opacity() { return clamp(p.getInt("opacity",45),15,90); }
    public int intervalMs() { return clamp(p.getInt("interval_ms",10),10,1000); }
    /** 0 = continuous, 2/3 = successful taps per physical hold. */
    public int mode() { int value=p.getInt("mode",0); return value==2||value==3?value:0; }
    public int limit() { return clamp(p.getInt("limit",20),5,60); }
    public void set(String key,int value) { p.edit().putInt(key,value).apply(); }
    public float x(boolean landscape) { return p.getFloat("x"+landscape,0.65f); }
    public float y(boolean landscape) { return p.getFloat("y"+landscape,0.50f); }
    public void position(boolean landscape,float x,float y) {
        p.edit().putFloat("x"+landscape,Math.max(0,Math.min(1,x)))
                .putFloat("y"+landscape,Math.max(0,Math.min(1,y))).apply();
    }
    private static int clamp(int x,int a,int b) { return Math.max(a,Math.min(b,x)); }
}
