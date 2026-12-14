package app.holdtap;
import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.List;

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
    private boolean editing=true,running=false;
    private long started, clicks;
    private int w,ht,top,bottom,finger=-1,targetX,targetY;
    private AccessibilityNodeInfo target;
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
    public String status(){return circle==null?message:(editing?"Переместите круг":running?"Нажатия":"Удерживайте круг")+"\nНажатий: "+clicks;}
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
            editButton=addButton("Готово",88,v->{stop();editing=!editing;circle.editing=editing;circle.invalidate();editButton.setText(editing?"Готово":"Двигать");savePosition();});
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
        if(a==MotionEvent.ACTION_DOWN){
            stop();
            if(!inside(e.getX(),e.getY()))return true;
            finger=e.getPointerId(0);targetX=Math.round(e.getRawX());targetY=Math.round(e.getRawY());
            if(unlocked()){
                target=findTarget(targetX,targetY);
                if(target==null){toast("Под пальцем нет доступной кнопки");stop();}
                else{running=true;started=SystemClock.uptimeMillis();circle.running=true;circle.invalidate();h.post(tap);}
            }
        }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_DOWN){stop();}
        else if(a==MotionEvent.ACTION_MOVE){
            int i=e.findPointerIndex(finger);
            if(i<0||!inside(e.getX(i),e.getY(i)))stop();
        }
        return true;
    }
    private boolean inside(float x,float y){
        if(circle==null)return false;
        float dx=x-circle.getWidth()/2f,dy=y-circle.getHeight()/2f,r=Math.min(circle.getWidth(),circle.getHeight())/2f;
        return dx*dx+dy*dy<=r*r;
    }
    private void stop(){
        running=false;finger=-1;h.removeCallbacks(tap);
        if(target!=null){target.recycle();target=null;}
        if(circle!=null){circle.running=false;circle.invalidate();}
    }
    private final Runnable tap=new Runnable(){public void run(){
        if(!running||target==null||circle==null)return;
        long before=SystemClock.uptimeMillis();
        if(!unlocked()||before-started>=prefs.limit()*1000L){stop();return;}
        try{
            Rect b=new Rect();
            if(!target.refresh()||!target.isEnabled()||!target.isVisibleToUser()||!target.isClickable()){stop();return;}
            target.getBoundsInScreen(b);
            if(!b.contains(targetX,targetY)||!target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){stop();return;}
            clicks++;
        }catch(RuntimeException e){stop();return;}
        if(running)h.postDelayed(this,Math.max(1,(long)prefs.intervalMs()-(SystemClock.uptimeMillis()-before)));
    }};
    private AccessibilityNodeInfo findTarget(int x,int y){
        List<AccessibilityWindowInfo> windows=getWindows();
        try{
            for(AccessibilityWindowInfo window:windows){
                if(window.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
                Rect b=new Rect();window.getBoundsInScreen(b);
                if(!b.contains(x,y))continue;
                if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)return null;
                AccessibilityNodeInfo root=window.getRoot();if(root==null)return null;
                try{return search(root,x,y,new int[]{500},0);}finally{root.recycle();}
            }
        }catch(RuntimeException e){return null;}
        finally{for(AccessibilityWindowInfo win:windows)win.recycle();}
        return null;
    }
    private AccessibilityNodeInfo search(AccessibilityNodeInfo n,int x,int y,int[] budget,int depth){
        if(--budget[0]<0||depth>32||!n.isVisibleToUser())return null;
        Rect b=new Rect();n.getBoundsInScreen(b);if(!b.contains(x,y))return null;
        for(int i=n.getChildCount()-1;i>=0&&budget[0]>0;i--){
            AccessibilityNodeInfo c=n.getChild(i);if(c==null)continue;
            try{AccessibilityNodeInfo found=search(c,x,y,budget,depth+1);if(found!=null)return found;}finally{c.recycle();}
        }
        return n.isEnabled()&&n.isClickable()?AccessibilityNodeInfo.obtain(n):null;
    }
    private final Runnable watch=new Runnable(){public void run(){
        if(circle==null)return;
        if(!unlocked()){hideOverlay("Экран заблокирован");return;}
        if(running&&SystemClock.uptimeMillis()-started>=prefs.limit()*1000L)stop();
        h.postDelayed(this,50);
    }};
    public void hideOverlay(String why){
        stop();h.removeCallbacksAndMessages(null);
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
