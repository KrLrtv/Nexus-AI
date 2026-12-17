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
    static final int BG=0xff0b1017, PANEL=0xff161f2b, SOFT=0xff202c3b, MINT=0xff83f4cf, MUTED=0xffa4b4c7, WHITE=0xfff6f9ff, LILAC=0xffc1b4ff, WARN=0xffffb69c;
    static final int MATCH=-1, WRAP=-2;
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
    View wave(){
        return new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w=getWidth(), h=getHeight(),cx=w/2, cy=h/2;
                p.setShader(new RadialGradient(cx,cy,h*.72f,0x2435c8ae,0x0035c8ae,Shader.TileMode.CLAMP));
                c.drawRect(0,0,w,h,p);
                p.setShader(new LinearGradient(w*.15f,0,w*.85f,0,new int[]{0xff579691,MINT,0xff85c4ff,LILAC},null,Shader.TileMode.CLAMP));
                p.setStrokeCap(Paint.Cap.ROUND);float step=Math.min(w/45f,h/18f);p.setStrokeWidth(step*.55f);
                for(int i=-18;i<=18;i++){
                    double a=Math.exp(-i*i/115.0);
                    float v=(float)(h*(.012+a*(.055+.16*(1+Math.cos(i*.86+.32))*.83+.042*Math.sin(i*2.7))));
                    p.setAlpha((int)(86+169*a));c.drawLine(cx+i*step,cy-v,cx+i*step,cy+v,p);
                }
            }
        };
    }
    View icon(String kind,String desc,Runnable onClick){
        View v=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(dp(1)*1.12f,dp(1)*1.12f);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(kind.equals("send")?BG:WHITE);
                if(kind.equals("send")){
                    c.drawLine(0,8,0,-8,p);c.drawLine(-7,-1,0,-8,p);c.drawLine(0,-8,7,-1,p);
                }else if(kind.equals("mic")){
                    c.drawRoundRect(-3,-9,3,3,3,3,p);c.drawArc(-6.5f,-6,6.5f,7,0,180,false,p);c.drawLine(0,7,0,10,p);
                }else{
                    for(int i=-1;i<=1;i++){float y=i*6,x=(i==0?4:-3);c.drawLine(-8,y,x-2,y,p);c.drawLine(x+2,y,8,y,p);c.drawCircle(x,y,2,p);}
                }
                c.restore();
            }
        };
        v.setContentDescription(desc);v.setFocusable(true);v.setOnClickListener(x->onClick.run());
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40ffffff),bg(kind.equals("send")?MINT:SOFT,24),bg(WHITE,24)));
        return v;
    }
}
