package app.holdtap;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;


public final class MainActivity extends Activity {
    private static final int TEXT=0xFFF0F4F7, MUTED=0xFF9AAAB8, ACCENT=0xFF80D8C5;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private LinearLayout root;
    private TextView state;
    private CircleView preview;
    private boolean resumed,notificationAsked;
    private final Runnable refresh=new Runnable() {
        @Override public void run() { if (resumed) { updateStatus(); main.postDelayed(this,500); } }
    };
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); prefs=new Prefs(this);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(24),dp(22),dp(28));
        scroll.addView(root); scroll.setBackgroundColor(0xFF10151B); setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            int l,t,r,b;
            if (Build.VERSION.SDK_INT>=30) {
                android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                l=a.left; t=a.top; r=a.right; b=a.bottom;
            } else {
                l=insets.getSystemWindowInsetLeft(); t=insets.getSystemWindowInsetTop();
                r=insets.getSystemWindowInsetRight(); b=insets.getSystemWindowInsetBottom();
            }
            root.setPadding(dp(22)+l,dp(22)+t,dp(22)+r,dp(28)+b); return insets;
        });
        label(root,"HOLDTAP",12,ACCENT,Typeface.BOLD);
        label(root,"Удерживай.\nНажимай быстрее.",31,TEXT,Typeface.BOLD);
        TextView lead=label(root,"Плавающая кнопка • Android 8+ • один палец",14,MUTED,Typeface.NORMAL);
        lead.setPadding(0,dp(8),0,dp(18));
        LinearLayout pre=card(); pre.setGravity(Gravity.CENTER_HORIZONTAL);
        preview=new CircleView(this); preview.editing=false; preview.setEnabled(false);
        pre.addView(preview,new LinearLayout.LayoutParams(dp(prefs.size()),dp(prefs.size())));
        TextView caption=label(pre,"Цель — под точкой касания пальца",13,MUTED,Typeface.NORMAL);
        caption.setGravity(Gravity.CENTER); caption.setPadding(0,dp(12),0,0);
        updatePreview();
        LinearLayout setup=card(); label(setup,"1. Разрешения",19,TEXT,Typeface.BOLD);
        state=label(setup,"Проверка…",13,MUTED,Typeface.NORMAL);
        state.setPadding(0,dp(10),0,dp(10));
        button(setup,"Включить специальные возможности",false,v -> {
            explainAccess();
        });
        LinearLayout options=card(); label(options,"2. Настройка кнопки",19,TEXT,Typeface.BOLD);
        slider(options,"Диаметр","size",36,160,prefs.size()," dp");
        slider(options,"Непрозрачность","opacity",15,90,prefs.opacity()," %");
        slider(options,"Интервал между нажатиями","interval_ms",10,1000,prefs.intervalMs()," мс");
        slider(options,"Лимит одного удержания","limit",5,60,prefs.limit()," с");
        label(options,"10 мс — до 100 нажатий/с. Фактическая скорость зависит от Android и приложения.",12,MUTED,Typeface.NORMAL);
        button(root,"Показать кнопку",true,v -> requestShow());
        button(root,"Проверить на счётчике",false,v -> startActivity(new Intent(this,TestActivity.class)));
        LinearLayout help=card(); label(help,"Как пользоваться",18,TEXT,Typeface.BOLD);
        label(help,"Перемести круг на точку, нажми «Готово» и удерживай палец в круге. Служба попробует перехватывать физическое касание через TouchInteractionController и отправлять искусственные нажатия. Если интерфейс перестал реагировать, нажми «Двигать», × или выключи службу специальных возможностей.",14,MUTED,Typeface.NORMAL);
        label(help,"Два касания планируются одним жестом Android, даже если удержание прервётся. Эксперимент для Android 13+. Режим перехвата может мешать обычным касаниям, а искусственные нажатия могут отменяться. Лимит удержания 5 секунд. Проверяй только на встроенном счётчике.",13,MUTED,Typeface.NORMAL).setPadding(0,dp(12),0,0);
        TextView privacy=label(root,"Не используется Shizuku, root, интернет или запись экрана. В экспериментальном режиме ОС может перехватывать физические касания по всему экрану; касания вне круга передаются обычным приложениям через системный контроллер.",12,MUTED,Typeface.NORMAL);
        privacy.setPadding(0,dp(10),0,dp(6));
        label(root,"0.3.1 • 2 касания одним жестом • Android 13+",11,MUTED,Typeface.NORMAL);
    }
    private void explainAccess() {
        new AlertDialog.Builder(this).setTitle("Доступ для нажатий")
                .setMessage("Служба HoldTap Probe выполняет действие на кнопке под точкой касания пальца и показывает её поверх окон. Нужен доступ к элементам интерфейса; текст не сохраняется и не передаётся. В системных настройках выберите HoldTap и включите службу.\n\nЭто чувствительное разрешение: предоставляйте его только приложению, исходному коду которого доверяете.")
                .setNegativeButton("Отмена",null).setPositiveButton("Открыть настройки",(d,w) ->
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
    }
    private void requestShow() {
        TapService s=TapService.instance;
        if (s==null) { explainAccess(); return; }
        if (Build.VERSION.SDK_INT>=33 && !notificationAsked
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            notificationAsked=true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},711); return;
        }
        s.showOverlay(); if (s.isShowing()) moveTaskToBack(true);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if (code==711) requestShow();
    }
    private void updateStatus() {
        if (state==null) return;
        TapService s=TapService.instance;
        String a="Спец. возможности: "+(s!=null?"включены":"не включены");
        state.setText(a+(s!=null?"\n\n"+s.status():""));
    }
    private void slider(LinearLayout parent,String title,String key,int min,int max,int value,String unit) {
        TextView text=label(parent,title+"  ·  "+value+unit,14,TEXT,Typeface.NORMAL);
        text.setPadding(0,dp(18),0,dp(2));
        SeekBar seek=new SeekBar(this); seek.setMax(max-min); seek.setProgress(value-min);
        parent.addView(seek,new LinearLayout.LayoutParams(-1,dp(44)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user) {
                int v=min+progress; text.setText(title+"  ·  "+v+unit);
                if (user) { prefs.set(key,v); updatePreview(); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
    }
    private void updatePreview() {
        if (preview==null) return;
        preview.setAlpha(prefs.opacity()/100f);
        preview.setLayoutParams(new LinearLayout.LayoutParams(dp(prefs.size()),dp(prefs.size())));
    }
    private LinearLayout card() {
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18),dp(18),dp(18),dp(18)); c.setBackground(shape(0xFF1B242D));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=dp(16);
        root.addView(c,lp); return c;
    }
    private TextView label(LinearLayout p,String text,int size,int color,int style) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT,style); t.setLineSpacing(dp(3),1f);
        p.addView(t,new LinearLayout.LayoutParams(-1,-2)); return t;
    }
    private Button button(LinearLayout p,String text,boolean primary,View.OnClickListener action) {
        Button b=new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(15);
        b.setPadding(dp(12),dp(8),dp(12),dp(8)); b.setTextColor(primary?0xFF10221E:TEXT);
        b.setBackground(shape(primary?ACCENT:0xFF2C3945)); b.setOnClickListener(action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(56)); lp.topMargin=dp(8); lp.bottomMargin=dp(6);
        p.addView(b,lp); return b;
    }
    private GradientDrawable shape(int color) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(18)); return d;
    }
    private void openWeb(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch (RuntimeException e) { toast("Не найден браузер"); }
    }
    @Override protected void onResume() {
        super.onResume(); resumed=true;
        TapService s=TapService.instance;
        if (s!=null && s.isShowing()) s.hideOverlay("Кнопка скрыта на время настройки");
        main.removeCallbacks(refresh); main.post(refresh);
    }
    @Override protected void onPause() { resumed=false; main.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null); super.onDestroy();
    }
    private int dp(float x) { return Math.round(x*getResources().getDisplayMetrics().density); }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
}
