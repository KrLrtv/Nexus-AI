package app.holdtap;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public final class CircleView extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public boolean editing=true, running=false;
    public CircleView(Context c) {
        super(c); setClickable(true); setContentDescription("Удерживать для быстрых нажатий");
    }
    @Override public boolean performClick() { return super.performClick(); }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-3;
        int accent=Color.rgb(128,216,197);
        p.setStyle(Paint.Style.FILL); p.setColor(running?accent:Color.rgb(27,43,49));
        c.drawCircle(x,y,r,p);
        p.setStyle(Paint.Style.STROKE); p.setColor(accent); p.setStrokeWidth(2.5f);
        c.drawCircle(x,y,r,p);
        float z=r*0.32f;
        p.setStrokeWidth(Math.max(2,r*0.05f));
        p.setColor(running?Color.rgb(16,21,27):Color.WHITE);
        if (editing) {
            c.drawLine(x-z,y,x+z,y,p); c.drawLine(x,y-z,x,y+z,p);
            c.drawLine(x-z,y,x-z/2,y-z/3,p); c.drawLine(x-z,y,x-z/2,y+z/3,p);
            c.drawLine(x+z,y,x+z/2,y-z/3,p); c.drawLine(x+z,y,x+z/2,y+z/3,p);
            c.drawLine(x,y-z,x-z/3,y-z/2,p); c.drawLine(x,y-z,x+z/3,y-z/2,p);
            c.drawLine(x,y+z,x-z/3,y+z/2,p); c.drawLine(x,y+z,x+z/3,y+z/2,p);
        } else {
            c.drawCircle(x,y,z,p);
            p.setStyle(Paint.Style.FILL); c.drawCircle(x,y,Math.max(2,r*0.07f),p);
        }
    }
}
