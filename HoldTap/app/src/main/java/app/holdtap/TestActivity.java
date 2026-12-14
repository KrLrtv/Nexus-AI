package app.holdtap;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class TestActivity extends Activity {
    private int count;
    private Button target;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); count=saved==null?0:saved.getInt("count");
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL); root.setPadding(dp(24),dp(40),dp(24),dp(24));
        root.setBackgroundColor(0xFF10151B); setContentView(root);
        root.setOnApplyWindowInsetsListener((v,i) -> {
            if (Build.VERSION.SDK_INT>=30) {
                android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                root.setPadding(dp(24)+a.left,dp(24)+a.top,dp(24)+a.right,dp(24)+a.bottom);
            } else root.setPadding(dp(24),dp(24)+i.getSystemWindowInsetTop(),dp(24),dp(24)+i.getSystemWindowInsetBottom());
            return i;
        });
        TextView title=new TextView(this); title.setText("Проверка удержания"); title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD); title.setTextColor(0xFFF0F4F7);
        root.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView hint=new TextView(this); hint.setText("Покажи круг, перемести его на счётчик ниже и нажми «Готово». Удерживай и отпусти: после завершения последнего жеста счёт должен перестать расти.");
        hint.setTextColor(0xFF9AAAB8); hint.setTextSize(15); hint.setPadding(0,dp(12),0,dp(12));
        root.addView(hint,new LinearLayout.LayoutParams(-1,-2));
        target=new Button(this); target.setTextSize(40); target.setAllCaps(false); setCount();
        target.setOnClickListener(v -> { count++; setCount(); });
        LinearLayout.LayoutParams goal=new LinearLayout.LayoutParams(-1,0,1); goal.topMargin=dp(18); goal.bottomMargin=dp(18);
        root.addView(target,goal);
        Button show=new Button(this); show.setText("Показать плавающую кнопку"); show.setAllCaps(false);
        show.setOnClickListener(v -> {
            TapService s=TapService.instance;
            if (s==null) Toast.makeText(this,"Сначала включите службу в настройках HoldTap",Toast.LENGTH_LONG).show();
            else s.showOverlay();
        }); root.addView(show,new LinearLayout.LayoutParams(-1,dp(56)));
        Button reset=new Button(this); reset.setText("Сбросить счётчик"); reset.setAllCaps(false);
        reset.setOnClickListener(v -> { count=0; setCount(); }); root.addView(reset,new LinearLayout.LayoutParams(-1,dp(56)));
    }
    private void setCount() { target.setText(count+"\nнажатий"); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putInt("count",count); super.onSaveInstanceState(out); }
    @Override protected void onPause() {
        TapService s=TapService.instance; if (s!=null) s.hideOverlay("Проверка завершена"); super.onPause();
    }
    private int dp(float x) { return Math.round(x*getResources().getDisplayMetrics().density); }
}
