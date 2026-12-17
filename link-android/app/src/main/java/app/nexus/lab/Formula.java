package app.nexus.lab;
import java.util.*;

// Finite numeric subset of Lua: return, decimal numbers, x/y/z and pure math functions.
final class Formula {
    interface Expr { double eval(double[] v); }
    private final String s;
    private int pos,depth,nodes;
    private Formula(String src){ s=src; }
    static Expr compile(String src){
        if(src==null||src.length()>512||!src.startsWith("return "))throw new IllegalArgumentException("Нужна формула return");
        Formula c=new Formula(src.substring(7));
        Expr e=c.sum(); c.space();
        if(c.pos!=c.s.length())throw c.bad();
        return e;
    }
    private IllegalArgumentException bad(){return new IllegalArgumentException("Недопустимая операция, позиция "+(pos+8));}
    private void space(){while(pos<s.length()&&s.charAt(pos)==' ')pos++;}
    private boolean eat(String t){space();if(!s.startsWith(t,pos))return false;pos+=t.length();return true;}
    private void need(String t){if(!eat(t))throw bad();}
    private Expr sum(){
        Expr e=product();
        for(;;){Expr l=e;
            if(eat("+")){Expr r=product();e=v->finite(l.eval(v)+r.eval(v));}
            else if(eat("-")){Expr r=product();e=v->finite(l.eval(v)-r.eval(v));}
            else return e;
        }
    }
    private Expr product(){
        Expr e=atom();
        for(;;){Expr l=e;
            if(eat("*")){Expr r=atom();e=v->finite(l.eval(v)*r.eval(v));}
            else if(eat("/")){Expr r=atom();e=v->finite(l.eval(v)/r.eval(v));}
            else return e;
        }
    }
    private Expr atom(){
        if(++depth>16||++nodes>80)throw bad();
        try{
            if(eat("(")){Expr e=sum();need(")");return e;}
            if(eat("-")){if(s.startsWith("-",pos))throw bad();Expr e=atom();return v->-e.eval(v);}
            if(eat("x"))return v->v[0];if(eat("y"))return v->v[1];if(eat("z"))return v->v[2];
            if(eat("math.")){
                int k=pos;while(pos<s.length()&&Character.isLetter(s.charAt(pos)))pos++;
                String op=s.substring(k,pos);need("(");Expr a=sum();Expr b=eat(",")?sum():null;need(")");
                if(b==null){
                    if(op.equals("abs"))return v->Math.abs(a.eval(v));
                    if(op.equals("sqrt"))return v->finite(Math.sqrt(a.eval(v)));
                }else{
                    if(op.equals("min"))return v->Math.min(a.eval(v),b.eval(v));
                    if(op.equals("max"))return v->Math.max(a.eval(v),b.eval(v));
                    if(op.equals("atan"))return v->{double y=a.eval(v),x=b.eval(v);if(x==0&&y==0)throw bad();return Math.atan2(y,x);};
                }
                throw bad();
            }
            int k=pos;
            while(pos<s.length()&&"0123456789.".indexOf(s.charAt(pos))>=0)pos++;
            if(k==pos||pos-k>10)throw bad();
            double d=finite(Double.parseDouble(s.substring(k,pos)));return v->d;
        }finally{depth--;}
    }
    static double finite(double d){if(!Double.isFinite(d)||Math.abs(d)>1e12)throw new IllegalArgumentException("Выход за диапазон");return d;}
    static double[] run(String src,double[] xyz){
        if(xyz==null||xyz.length<3||xyz.length%3!=0||xyz.length>384||src==null||src.contains("--"))throw new IllegalArgumentException("Неверный пакет");
        Expr f=compile(src);double[] result=new double[xyz.length/3];
        for(int i=0;i<result.length;i++)result[i]=finite(f.eval(new double[]{finite(xyz[3*i]),finite(xyz[3*i+1]),finite(xyz[3*i+2])}));
        return result;
    }
}
