package app.holdtap;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import app.holdtap.core.HoldGate;
import app.holdtap.core.TapQuota;
import rikka.shizuku.Shizuku;

public final class TapService extends AccessibilityService {
    public static volatile TapService instance;
    public static final String STOP="app.holdtap.STOP";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HoldGate gate=new HoldGate();
    private final TapQuota quota=new TapQuota();
    // Latch the completed batch until the physical finger is fully lifted.
    private boolean burstDone;
    private float tapX,tapY;
    private WindowManager wm;
    private Prefs prefs;
    private CircleView circle;
    private LinearLayout bar;
    private Button mode;
    private WindowManager.LayoutParams cp,bp;
    private IInputMonitor monitor;
    private Shizuku.UserServiceArgs args;
    private boolean bound, wanted, ready, editing=true, loop, inFlight, passThrough;
    private boolean destroyed;
    private int epoch, failures, width, height, topSafe, bottomSafe;
    private long gestureSerial,tapStarted,taps;
    private String message="Служба включена. Подключите Shizuku и покажите кнопку.";
    private String sensor="";
    private float dragX,dragY;
    private int dragStartX,dragStartY;
    private final Shizuku.OnBinderDeadListener binderDead=() -> {
        monitor=null; bound=false; hideOverlay("Shizuku остановлен. Клики отключены.");
    };
    private final BroadcastReceiver receiver=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {
            hideOverlay(STOP.equals(i.getAction())?"Остановлено":"Экран выключен. Клики отключены.");
        }
    };
    private final ServiceConnection connection=new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name,IBinder binder) {
            main.post(() -> {
                if (destroyed) return;
                monitor=IInputMonitor.Stub.asInterface(binder);
                if (wanted) startMonitor();
            });
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            main.post(() -> {
                monitor=null; bound=false;
                hideOverlay("Связь с Shizuku потеряна. Клики отключены.");
            });
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        wm=(WindowManager)getSystemService(WINDOW_SERVICE); prefs=new Prefs(this);
        args=new Shizuku.UserServiceArgs(new ComponentName(this,InputMonitor.class))
                .daemon(false).processNameSuffix("touch_monitor").version(1);
        Shizuku.addBinderDeadListener(binderDead);
        IntentFilter filter=new IntentFilter(STOP);
        filter.addAction(Intent.ACTION_SCREEN_OFF); filter.addAction(Intent.ACTION_SHUTDOWN);
        if (Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,filter);
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("holdtap","Плавающая кнопка",NotificationManager.IMPORTANCE_LOW));
    }
    @Override protected void onServiceConnected() { super.onServiceConnected(); instance=this; }
    public String status() {
        if (circle!=null) return (editing?"Переместите круг и нажмите «Готово»":gate.reason())
                +"\nРежим: "+(prefs.mode()==0?"непрерывно":prefs.mode()+" нажатия")
                +"\nЗавершённых жестов: "+taps+"\n"+sensor;
        return message;
    }
    public boolean isShowing() { return circle!=null || wanted; }
    public void showOverlay() {
        if (destroyed || wanted) return;
        if (!isUnlocked()) { message="Сначала разблокируйте экран"; return; }
        try {
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED) {
                message="Запустите Shizuku и предоставьте HoldTap Shizuku доступ."; toast(message); return;
            }
            wanted=true; ready=false; taps=0; failures=0; burstDone=false; epoch++;
            gate.block("Отпустите все пальцы");
            message="Подключение к сенсору…";
            int token=epoch;
            main.postDelayed(() -> {
                if (token==epoch && wanted && !ready) hideOverlay("Сенсор не подключился. Проверьте Shizuku.");
            },8000);
            if (monitor!=null) startMonitor();
            else if (!bound) { bound=true; Shizuku.bindUserService(args,connection); }
        } catch (RuntimeException e) {
            bound=false; hideOverlay("Ошибка Shizuku: "+e.getMessage());
        }
    }
    private void startMonitor() {
        final int token=epoch;
        try {
            monitor.start(new IHoldListener.Stub() {
                @Override public void onReady(String deviceName) {
                    main.post(() -> {
                        if (destroyed || token!=epoch || !wanted) return;
                        sensor=deviceName; ready=true;
                        if (circle==null) createOverlay();
                    });
                }
                @Override public void onState(long sentAt,int[] ids) {
                    main.post(() -> {
                        if (destroyed || token!=epoch || !wanted || !ready) return;
                        gate.frame(SystemClock.uptimeMillis(),sentAt,ids);
                        syncLoop();
                    });
                }
                @Override public void onError(String reason) {
                    main.post(() -> {
                        if (!destroyed && token==epoch && wanted) hideOverlay("Сенсор: "+reason);
                    });
                }
            });
        } catch (Exception e) { hideOverlay("Не удалось запустить сенсор: "+e.getMessage()); }
    }
    private WindowManager.LayoutParams params(int w,int h) {
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        |WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        if (Build.VERSION.SDK_INT>=28)
            p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return p;
    }
    @SuppressWarnings("deprecation") private void measureScreen() {
        Point p=new Point(); wm.getDefaultDisplay().getRealSize(p); width=p.x; height=p.y;
        int status=getResources().getIdentifier("status_bar_height","dimen","android");
        int nav=getResources().getIdentifier("navigation_bar_height","dimen","android");
        topSafe=status!=0?getResources().getDimensionPixelSize(status):dp(24);
        bottomSafe=nav!=0?getResources().getDimensionPixelSize(nav):dp(24);
    }
    private void createOverlay() {
        try {
            measureScreen(); editing=true; passThrough=false;
            int size=dp(prefs.size());
            circle=new CircleView(this); circle.setAlpha(prefs.opacity()/100f);
            cp=params(size,size); loadPosition();
            circle.setOnTouchListener(this::circleTouch);
            wm.addView(circle,cp);
            bar=new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(4),dp(2),dp(4),dp(2));
            GradientDrawable bg=new GradientDrawable(); bg.setColor(0xF2222C36); bg.setCornerRadius(dp(18));
            bg.setStroke(dp(1),0xFF415461); bar.setBackground(bg);
            TextView grip=new TextView(this); grip.setText("⠿"); grip.setTextSize(24);
            grip.setTextColor(Color.WHITE); grip.setGravity(Gravity.CENTER);
            grip.setContentDescription("Переместить панель");
            bar.addView(grip,new LinearLayout.LayoutParams(dp(36),dp(44)));
            mode=barButton("Готово",96,v -> switchMode());
            barButton("⚙",48,v -> {
                hideOverlay("Настройки");
                startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            }).setContentDescription("Настройки");
            barButton("×",48,v -> hideOverlay("Кнопка скрыта")).setContentDescription("Остановить и скрыть");
            bp=params(dp(236),dp(48)); bp.x=Math.max(0,(width-bp.width)/2); bp.y=topSafe+dp(8);
            grip.setOnTouchListener(new View.OnTouchListener() {
                float x,y; int sx,sy;
                @Override public boolean onTouch(View v,MotionEvent e) {
                    if (e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                        gate.block("Перемещение панели"); syncLoop();
                        x=e.getRawX(); y=e.getRawY(); sx=bp.x; sy=bp.y; return true;
                    }
                    if (e.getActionMasked()==MotionEvent.ACTION_MOVE) {
                        bp.x=clamp(sx+Math.round(e.getRawX()-x),0,width-bp.width);
                        bp.y=clamp(sy+Math.round(e.getRawY()-y),topSafe,height-bottomSafe-bp.height);
                        update(bar,bp); return true;
                    }
                    if (e.getActionMasked()==MotionEvent.ACTION_UP) { v.performClick(); return true; }
                    return true;
                }
            });
            wm.addView(bar,bp); showNotification();
            main.removeCallbacks(watchdog); main.post(watchdog);
            toast("Переместите круг на цель, затем нажмите «Готово».");
        } catch (RuntimeException e) { hideOverlay("Не удалось показать кнопку: "+e.getMessage()); }
    }
    private Button barButton(String text,int w,View.OnClickListener action) {
        Button b=new Button(this); b.setText(text); b.setTextSize(13); b.setAllCaps(false);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setPadding(0,0,0,0); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.TRANSPARENT);
        b.setOnClickListener(action); bar.addView(b,new LinearLayout.LayoutParams(dp(w),dp(44))); return b;
    }
    private boolean circleTouch(View v,MotionEvent e) {
        if (editing) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragX=e.getRawX(); dragY=e.getRawY(); dragStartX=cp.x; dragStartY=cp.y; return true;
                case MotionEvent.ACTION_MOVE:
                    cp.x=clamp(dragStartX+Math.round(e.getRawX()-dragX),0,width-cp.width);
                    cp.y=clamp(dragStartY+Math.round(e.getRawY()-dragY),topSafe,height-bottomSafe-cp.height);
                    update(circle,cp); return true;
                case MotionEvent.ACTION_UP:
                    savePosition(); v.performClick(); return true;
                default: return true;
            }
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (isUnlocked() && ready && !inFlight) {
                    // Physical tap location on the overlay, not its center.
                    tapX=e.getRawX(); tapY=e.getRawY();
                    gate.request(SystemClock.uptimeMillis());
                }
                syncLoop(); return true;
            case MotionEvent.ACTION_UP:
                gate.touchUp(); syncLoop(); v.performClick(); return true;
            case MotionEvent.ACTION_CANCEL:
                // dispatchGesture / changing the touchable region cancels the View stream.
                // Only the independent hardware monitor may end an established hold.
                if (gate.state()==HoldGate.State.WAITING) {
                    gate.block("Касание отменено до запуска"); syncLoop();
                }
                return true;
            default: return true;
        }
    }
    private void switchMode() {
        gate.block("Отпустите все пальцы"); syncLoop(); editing=!editing;
        circle.editing=editing; circle.invalidate(); mode.setText(editing?"Готово":"Двигать");
        if (!editing) { savePosition(); toast("Удерживайте круг. Отпускание останавливает клики."); }
    }
    private void syncLoop() {
        boolean physicallyHolding=gate.running();
        if (!physicallyHolding) burstDone=false;
        boolean shouldRun=wanted && ready && !editing && circle!=null && physicallyHolding && !burstDone;
        if (shouldRun && !loop) {
            loop=true; failures=0; quota.begin(prefs.mode());
            // Make the button non-touchable BEFORE injecting into its center.
            setPassThrough(true);
            // Allow two display traversals for the new window input region to take effect.
            main.postDelayed(tap,50);
        } else if (!shouldRun && loop) {
            loop=false; main.removeCallbacks(tap);
            if (!inFlight && !physicallyHolding) setPassThrough(false);
        }
        // Keep the circle untouchable after the 2/3-tap quota until physical
        // release, so a held finger cannot accidentally start another series.
        if (!physicallyHolding && !inFlight) setPassThrough(false);
        if (circle!=null) { circle.running=loop; circle.invalidate(); }
    }
    private void setPassThrough(boolean enabled) {
        if (circle==null || passThrough==enabled) return;
        passThrough=enabled;
        if (enabled) cp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else cp.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        update(circle,cp);
    }
    private final Runnable tap=new Runnable() {
        @Override public void run() {
            if (!loop || !gate.running() || circle==null || inFlight) return;
            if (!isUnlocked()) { hideOverlay("Экран заблокирован"); return; }
            gate.tick(SystemClock.uptimeMillis(),prefs.limit()*1000L); syncLoop();
            if (!loop) return;
            // Use the physical finger's first-down coordinates on the circle.
            Path path=new Path(); path.moveTo(tapX,tapY);
            GestureDescription gesture=new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path,0,8)).build();
            inFlight=true; tapStarted=SystemClock.uptimeMillis(); long serial=++gestureSerial;
            try {
                boolean accepted=dispatchGesture(gesture,new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) { finishGesture(serial,true); }
                    @Override public void onCancelled(GestureDescription g) { finishGesture(serial,false); }
                },main);
                if (!accepted) {
                    inFlight=false; gate.block("Android отклонил жест. Отпустите палец."); syncLoop();
                }
            } catch (RuntimeException e) {
                inFlight=false; gate.block("Ошибка отправки жеста"); syncLoop();
            }
        }
    };
    private void finishGesture(long serial,boolean completed) {
        if (serial!=gestureSerial || destroyed) return;
        inFlight=false;
        if (completed) {
            taps++; failures=0; quota.completed();
            if (!quota.canSend()) burstDone=true;
        } else failures++;
        if (failures>=12) gate.block("Жесты отменяются. Держите палец неподвижно.");
        syncLoop();
        if (loop) {
            long interval=prefs.intervalMs();
            long delay=Math.max(0,interval-(SystemClock.uptimeMillis()-tapStarted));
            main.postDelayed(tap,delay);
        } else if (!gate.running()) setPassThrough(false);
    }
    private final Runnable watchdog=new Runnable() {
        @Override public void run() {
            if (!wanted || circle==null) return;
            if (!isUnlocked()) { hideOverlay("Экран выключен или заблокирован"); return; }
            long now=SystemClock.uptimeMillis();
            gate.tick(now,prefs.limit()*1000L); syncLoop();
            if (inFlight && now-tapStarted>800) { hideOverlay("Android не завершил жест. Клики отключены."); return; }
            main.postDelayed(this,50);
        }
    };
    public void hideOverlay(String why) {
        wanted=false; ready=false; epoch++; gestureSerial++;
        gate.block(why); loop=false; inFlight=false; burstDone=false;
        main.removeCallbacks(tap); main.removeCallbacks(watchdog);
        if (circle!=null) { try { wm.removeViewImmediate(circle); } catch (RuntimeException ignored) {} circle=null; }
        if (bar!=null) { try { wm.removeViewImmediate(bar); } catch (RuntimeException ignored) {} bar=null; }
        if (monitor!=null) { try { monitor.stop(); } catch (Exception ignored) {} }
        getSystemService(NotificationManager.class).cancel(10);
        passThrough=false; message=why;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // Observe only window-transition metadata, never screen contents or nodes.
        if (gate.running() && event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName()!=null && !getPackageName().contentEquals(event.getPackageName())) {
            gate.block("Окно приложения изменилось. Отпустите палец."); syncLoop();
        }
    }
    @Override public void onInterrupt() { hideOverlay("Служба прервана"); }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (circle==null) return;
        gate.block("Поворот экрана. Отпустите палец."); syncLoop();
        editing=true; circle.editing=true; mode.setText("Готово");
        measureScreen(); loadPosition(); update(circle,cp);
        bp.x=Math.max(0,(width-bp.width)/2); bp.y=topSafe+dp(8); update(bar,bp);
    }
    @Override public void onDestroy() {
        destroyed=true; hideOverlay("Служба отключена");
        Shizuku.removeBinderDeadListener(binderDead);
        if (bound) { try { Shizuku.unbindUserService(args,connection,true); } catch (RuntimeException ignored) {} }
        try { unregisterReceiver(receiver); } catch (RuntimeException ignored) {}
        main.removeCallbacksAndMessages(null); if (instance==this) instance=null; super.onDestroy();
    }
    private void loadPosition() {
        boolean land=width>height;
        cp.x=clamp(Math.round(prefs.x(land)*Math.max(1,width-cp.width)),0,width-cp.width);
        cp.y=clamp(topSafe+Math.round(prefs.y(land)*Math.max(1,height-topSafe-bottomSafe-cp.height)),
                topSafe,height-bottomSafe-cp.height);
    }
    private void savePosition() {
        prefs.position(width>height,cp.x/(float)Math.max(1,width-cp.width),
                (cp.y-topSafe)/(float)Math.max(1,height-topSafe-bottomSafe-cp.height));
    }
    private boolean isUnlocked() {
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private void update(View v,WindowManager.LayoutParams p) {
        if (v==null) return;
        try { wm.updateViewLayout(v,p); }
        catch (RuntimeException e) { hideOverlay("Плавающая кнопка потеряла окно"); }
    }
    private void showNotification() {
        Intent open=new Intent(this,MainActivity.class);
        Intent stop=new Intent(STOP).setPackage(getPackageName());
        PendingIntent pi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent ps=PendingIntent.getBroadcast(this,1,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"holdtap").setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("HoldTap Shizuku • автоклик")
                .setContentText("Удержание • режимы ∞ / 2 / 3 • остановить")
                .setContentIntent(pi).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Остановить",ps).build()).build();
        try { getSystemService(NotificationManager.class).notify(10,n); } catch (SecurityException ignored) {}
    }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private static int clamp(int x,int a,int b) { return Math.max(a,Math.min(Math.max(a,b),x)); }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
}
