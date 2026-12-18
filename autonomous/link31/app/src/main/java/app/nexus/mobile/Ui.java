package app.nexus.mobile;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.os.Build;

class Ui extends Activity {
    static int BG=0xff0b1017, PANEL=0xff161f2b, SOFT=0xff202c3b, MINT=0xff83f4cf, MUTED=0xffa4b4c7, WHITE=0xfff6f9ff, LILAC=0xffc1b4ff, WARN=0xffffb69c;
    static final int MATCH=-1, WRAP=-2;
    int tint(String family,int grade,int fallback){
        if(android.os.Build.VERSION.SDK_INT<31)return fallback;
        int id=getResources().getIdentifier("system_"+family+"_"+grade,"color","android");
        return id==0?fallback:getColor(id);
    }
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        boolean dark=(getResources().getConfiguration().uiMode&48)==32;
        BG=tint("neutral1",dark?900:50,dark?0xff111514:0xfff3f6f4);
        PANEL=tint("neutral2",dark?800:0,dark?0xff222b29:0xffffffff);
        SOFT=tint("accent1",dark?800:100,dark?0xff17372e:0xffd6f5eb);
        MINT=tint("accent1",dark?200:700,dark?0xff94d6c1:0xff105341);
        WHITE=tint("neutral1",dark?50:900,dark?0xffeef4f1:0xff15201d);
        MUTED=tint("neutral2",dark?200:600,dark?0xffc1cfca:0xff53615d);
        LILAC=tint("accent3",dark?200:700,dark?0xffc1b4ff:0xff4a357a);
        WARN=dark?0xffffb69c:0xff9f2418;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(8192|16);
    }
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable bg(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(row)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    void place(LinearLayout p,View v,int w,int h,float weight,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight);
        lp.topMargin=dp(top);p.addView(v,lp);
    }
    void add(LinearLayout p,View v,int top){place(p,v,MATCH,WRAP,0,top);}
    void space(LinearLayout p,int n){place(p,new Space(this),n,1,0,0);}
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setLineSpacing(dp(2),1); t.setIncludeFontPadding(true);
        return t;
    }
    TextView title(String s){return label(s,26,WHITE,true);}
    TextView hint(String s){return label(s,14,MUTED,false);}
    TextView action(String text,int color,int fill,Runnable handler){
        TextView b=label(text,15,color,true);
        b.setGravity(Gravity.CENTER);pad(b,12,10);b.setMinHeight(dp(48));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x35ffffff),bg(fill,17),bg(WHITE,17)));
        b.setOnClickListener(v->handler.run());b.setFocusable(true);return b;
    }
    TextView action(String text,Runnable handler){return action(text,BG,MINT,handler);}
    EditText field(String s,String h,boolean secret){
        EditText e=new EditText(this);
        e.setSingleLine(true);e.setSaveEnabled(false);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        if(secret){e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);}
        e.setHint(h);e.setHintTextColor(MUTED);e.setTextColor(WHITE);e.setTextSize(16);e.setTypeface(Typeface.DEFAULT);
        e.setBackground(bg(PANEL,16));pad(e,16,14);e.setMinHeight(dp(52));e.setText(s);return e;
    }
    LinearLayout panel(){LinearLayout card=box(false);card.setBackground(bg(PANEL,22));pad(card,18,16);return card;}
    void hideIme(){View f=getCurrentFocus();if(f!=null){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(f.getWindowToken(),0);f.clearFocus();}}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    void mark(TextView t,String s,int color){t.setTextColor(color);t.setText(s);t.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);}
}
