package app.holdtap;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.TouchInteractionController;
import android.accessibilityservice.GestureDescription;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;


public final class TapService extends AccessibilityService {
    public static volatile TapService instance;
    private static final String STOP="app.holdtap.STOP";
    private final Handler h=new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private Prefs prefs;
    private CircleView circle;
    private LinearLayout bar;
    private Button editButton;
    private WindowManager.LayoutParams cp,bp;
    private boolean editing=true,running=false,armed=false,inFlight=false;
    private TouchInteractionController controller;
    private int cancelled=0;
    private long gestureTime=0, gestureSerial=0;
    private long started, clicks;
    private int w,ht,top,bottom,finger=-1,targetX,targetY;
    
    private String message="Служба включена";
    private float downX,downY;
    private int origX,origY;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){hideOverlay("Остановлено");}
    };
    @Override public void onCreate(){
        super.onCreate();wm=getSystemService(WindowManager.class);prefs=new Prefs(this);
        IntentFilter f=new IntentFilter(STOP);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_SHUTDOWN);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,f);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("holdtap","HoldTap",NotificationManager.IMPORTANCE_LOW));
    }
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
    public boolean isShowing(){return circle!=null;}
    public String status(){return circle==null?message:(editing?"Переместите круг":running?"Отправка двойных касаний":"Касания отслеживаются")+"\nОтправлено касаний: "+clicks;}
    public void showOverlay(){
        if(circle!=null||!unlocked())return;
        try{
            measure();editing=true;clicks=0;
            circle=new CircleView(this);circle.setAlpha(prefs.opacity()/100f);
            cp=params(dp(prefs.size()),dp(prefs.size()));loadPosition();
            circle.setOnTouchListener(this::touch);wm.addView(circle,cp);
            bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg=new GradientDrawable();bg.setColor(0xF2222C36);bg.setCornerRadius(dp(14));bar.setBackground(bg);
            TextView grip=new TextView(this);grip.setText("⠿");grip.setTextSize(20);grip.setGravity(Gravity.CENTER);
            grip.setContentDescription("Переместить панель");bar.addView(grip,new LinearLayout.LayoutParams(dp(36),dp(48)));
            editButton=addButton("Готово",88,v->{stop();editing=!editing;circle.editing=editing;circle.invalidate();editButton.setText(editing?"Готово":"Двигать");savePosition();if(editing) disarm();else arm();});
            addButton("⚙",48,v->{hideOverlay("Настройки");startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));});
            addButton("×",48,v->hideOverlay("Кнопка скрыта"));
            bp=params(dp(220),dp(48));bp.x=Math.max(0,(w-bp.width)/2);bp.y=top+dp(8);
            grip.setOnTouchListener(new View.OnTouchListener(){
                float x,y;int bx,by;
                public boolean onTouch(View v,MotionEvent e){
                    if(e.getActionMasked()==MotionEvent.ACTION_DOWN){stop();x=e.getRawX();y=e.getRawY();bx=bp.x;by=bp.y;}
                    else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){bp.x=clamp(bx+Math.round(e.getRawX()-x),0,w-bp.width);bp.y=clamp(by+Math.round(e.getRawY()-y),top,ht-bottom-bp.height);wm.updateViewLayout(bar,bp);}
                    else if(e.getActionMasked()==MotionEvent.ACTION_UP)v.performClick();
                    return true;
                }
            });
            wm.addView(bar,bp);showNotification();h.post(watch);
        }catch(RuntimeException e){hideOverlay("Ошибка окна: "+e.getMessage());}
    }
    private Button addButton(String label,int width,View.OnClickListener action){
        Button b=new Button(this);b.setText(label);b.setTextSize(13);b.setAllCaps(false);b.setPadding(0,0,0,0);b.setMinimumWidth(0);b.setMinWidth(0);b.setBackgroundColor(Color.TRANSPARENT);b.setTextColor(Color.WHITE);b.setOnClickListener(action);
        bar.addView(b,new LinearLayout.LayoutParams(dp(width),dp(48)));return b;
    }
    private boolean touch(View v,MotionEvent e){
        int a=e.getActionMasked();
        if(editing){
            if(a==MotionEvent.ACTION_DOWN){downX=e.getRawX();downY=e.getRawY();origX=cp.x;origY=cp.y;}
            else if(a==MotionEvent.ACTION_MOVE){cp.x=clamp(origX+Math.round(e.getRawX()-downX),0,w-cp.width);cp.y=clamp(origY+Math.round(e.getRawY()-downY),top,ht-bottom-cp.height);wm.updateViewLayout(circle,cp);}
            else if(a==MotionEvent.ACTION_UP){savePosition();v.performClick();}
            return true;
        }
        // In the experimental locked mode, the accessibility touch controller
        // receives physical events before the overlay View. Its synthetic
        // cancellation does not decide the physical hold state here.
        return true;
    }
    private boolean inside(float x,float y){
        if(circle==null)return false;
        float dx=x-circle.getWidth()/2f,dy=y-circle.getHeight()/2f,r=Math.min(circle.getWidth(),circle.getHeight())/2f;
        return dx*dx+dy*dy<=r*r;
    }

    private final TouchInteractionController.Callback touchCallback=new TouchInteractionController.Callback() {
        @Override public void onMotionEvent(MotionEvent event) {
            if(!armed||editing||circle==null) return;
            // Accessibility gesture injections use VIRTUAL_KEYBOARD as device ID
            // and TOOL_TYPE_UNKNOWN. Never treat a synthetic tap as a new hold.
            if(event.getDeviceId()==android.view.KeyCharacterMap.VIRTUAL_KEYBOARD
                    || event.getToolType(0)==MotionEvent.TOOL_TYPE_UNKNOWN) return;
            final int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN) {
                int[] pos=new int[2];circle.getLocationOnScreen(pos);
                float lx=event.getRawX()-pos[0],ly=event.getRawY()-pos[1];
                if(inside(lx,ly)&&unlocked()&&!intersectsBar()) {
                    stop();
                    finger=event.getPointerId(0);
                    targetX=Math.round(event.getRawX()); targetY=Math.round(event.getRawY());
                    running=true; started=SystemClock.uptimeMillis(); cancelled=0;
                    circle.running=true;circle.invalidate();
                    h.postDelayed(tap,45);
                } else {
                    try {controller.requestDelegating();}
                    catch(RuntimeException e) {disarm();toast("Не удалось передать касание обычному интерфейсу");}
                }
            } else if(action==MotionEvent.ACTION_MOVE&&running) {
                int index=event.findPointerIndex(finger);
                if(index<0) {stop();return;}
                int[] pos=new int[2];circle.getLocationOnScreen(pos);
                if(!inside(event.getX(index)-pos[0],event.getY(index)-pos[1])) stop();
            } else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL
                    ||action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP) {
                stop();
            }
        }
        @Override public void onStateChanged(int state) {
            // Some Android builds may announce CLEAR after synthetic events.
            // Treat it as a release; fail closed rather than continuing forever.
            if(state==TouchInteractionController.STATE_CLEAR&&running) stop();
        }
    };
    private void arm(){
        if(android.os.Build.VERSION.SDK_INT<33){editing=true;editButton.setText("Готово");toast("Для эксперимента требуется Android 13+");return;}
        try {
            controller=getTouchInteractionController(Display.DEFAULT_DISPLAY);
            controller.registerCallback(null,touchCallback);
            AccessibilityServiceInfo info=getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE;
            setServiceInfo(info);
            armed=true;
            // Do not let the overlaid circle consume injected taps.
            cp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            wm.updateViewLayout(circle,cp);
            toast("Тест: удерживайте круг. Чтобы вернуть обычное управление, нажмите «Двигать».");
        }catch(Exception e) {
            disarm();editing=true;editButton.setText("Готово");
            if(circle!=null){circle.editing=true;circle.invalidate();}
            toast("Перехват касаний не поддерживается: "+e.getClass().getSimpleName());
        }
    }
    private void disarm(){
        stop();
        armed=false;
        if(controller!=null) {
            try{controller.unregisterCallback(touchCallback);}catch(Exception ignored){}
            controller=null;
        }
        try{
            AccessibilityServiceInfo info=getServiceInfo();
            if(info!=null){
                info.flags&=~AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE;
                setServiceInfo(info);
            }
        }catch(Exception ignored){}
        if(circle!=null){
            cp.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            try{wm.updateViewLayout(circle,cp);}catch(RuntimeException ignored){}
        }
    }
    private boolean intersectsBar(){
        if(circle==null||bar==null)return true;
        int[] a=new int[2],b=new int[2];
        circle.getLocationOnScreen(a);bar.getLocationOnScreen(b);
        return Rect.intersects(new Rect(a[0],a[1],a[0]+circle.getWidth(),a[1]+circle.getHeight()),
                               new Rect(b[0],b[1],b[0]+bar.getWidth(),b[1]+bar.getHeight()));
    }
    private void stop() {
        running=false;finger=-1;h.removeCallbacks(tap);
        if(circle!=null){circle.running=false;circle.invalidate();}
    }
    private final Runnable tap=new Runnable(){@Override public void run(){
        if(!running||!armed||circle==null||inFlight)return;
        long before=SystemClock.uptimeMillis();
        // Hard experimental 5-second cap to prevent a stuck auto-clicker if
        // the callback loses the hardware release event.
        if(!unlocked()||before-started>=5000){stop();return;}
        if(intersectsBar()){stop();return;}
        Path path=new Path();path.moveTo(targetX,targetY);
        // One dispatchGesture invocation with two *sequential* independent
        // down/up strokes. Android cancels the real finger when injection starts,
        // but the second tap is queued inside the same gesture.
        // Match Android CTS multiTap: tap timeout + 40ms inter-stroke gap.
        final long tapDuration=ViewConfiguration.getTapTimeout();
        GestureDescription g=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,tapDuration))
            .addStroke(new GestureDescription.StrokeDescription(path,tapDuration+40,tapDuration))
            .build();
        final long id=++gestureSerial;
        inFlight=true;gestureTime=before;
        try{
            boolean accepted=dispatchGesture(g,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription d){completeGesture(id,true);}
                @Override public void onCancelled(GestureDescription d){completeGesture(id,false);}
            },h);
            if(!accepted) completeGesture(id,false);
        }catch(RuntimeException e){completeGesture(id,false);}
    }};
    private void completeGesture(long id,boolean ok){
        if(id!=gestureSerial)return;
        inFlight=false;
        if(ok){clicks+=2;cancelled=0;}
        else if(++cancelled>=3){stop();toast("Android отменил жесты. Эксперимент не поддержан.");return;}
        if(running)h.postDelayed(tap,Math.max(1,prefs.intervalMs()-(SystemClock.uptimeMillis()-gestureTime)));
    }
    private final Runnable watch=new Runnable(){public void run(){
        if(circle==null)return;
        if(!unlocked()){hideOverlay("Экран заблокирован");return;}
        if(running&&SystemClock.uptimeMillis()-started>=5000)stop();
        if(inFlight&&SystemClock.uptimeMillis()-gestureTime>900){stop();inFlight=false;gestureSerial++;}
        h.postDelayed(this,50);
    }};
    public void hideOverlay(String why){
        disarm();inFlight=false;gestureSerial++;h.removeCallbacksAndMessages(null);
        if(circle!=null){try{wm.removeViewImmediate(circle);}catch(RuntimeException ignored){}circle=null;}
        if(bar!=null){try{wm.removeViewImmediate(bar);}catch(RuntimeException ignored){}bar=null;}
        getSystemService(NotificationManager.class).cancel(10);message=why;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(running&&e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)stop();
    }
    @Override public void onInterrupt(){hideOverlay("Служба прервана");}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(circle!=null){hideOverlay("Поворот экрана");showOverlay();}}
    @Override public void onDestroy(){hideOverlay("Служба отключена");try{unregisterReceiver(receiver);}catch(RuntimeException ignored){}if(instance==this)instance=null;super.onDestroy();}
    private WindowManager.LayoutParams params(int width,int height){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;return p;
    }
    private void measure(){Point p=new Point();wm.getDefaultDisplay().getRealSize(p);w=p.x;ht=p.y;top=dp(28);bottom=dp(30);}
    private void loadPosition(){cp.x=clamp(Math.round(prefs.x(w>ht)*Math.max(1,w-cp.width)),0,w-cp.width);cp.y=clamp(top+Math.round(prefs.y(w>ht)*Math.max(1,ht-top-bottom-cp.height)),top,ht-bottom-cp.height);}
    private void savePosition(){prefs.position(w>ht,cp.x/(float)Math.max(1,w-cp.width),(cp.y-top)/(float)Math.max(1,ht-top-bottom-cp.height));}
    private boolean unlocked(){return getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();}
    private void showNotification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getBroadcast(this,1,new Intent(STOP).setPackage(getPackageName()),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"holdtap").setSmallIcon(R.drawable.ic_notification).setContentTitle("HoldTap").setContentText("Плавающий круг").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Остановить",stop).build()).build();
        try{getSystemService(NotificationManager.class).notify(10,n);}catch(SecurityException ignored){}
    }
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(Math.max(lo,hi),x));}
    private void toast(String x){Toast.makeText(this,x,Toast.LENGTH_SHORT).show();}
}
