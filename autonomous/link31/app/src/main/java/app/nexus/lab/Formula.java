package app.nexus.lab;
import java.util.*;

// Finite numeric subset of Lua: return, decimal numbers, x/y/z and pure math functions.
final class Formula {
    interface Expr { double eval(double[] v); }
    private final String s;
    private int pos,depth,nodes;
    private Map<String,Expr> helpers;
    private NumericProgram.Meter budget;
    private Map<String,Integer> names; private Formula(String src){ s=src; }
    static Expr compile(String src){
        if(src==null||src.length()>512||!src.startsWith("return "))throw new IllegalArgumentException("Нужна формула return");
        return expression(src.substring(7),Collections.emptyMap());
    }
    static Expr expression(String text,Map<String,Integer> vars){
        return expression(text,vars,Collections.emptyMap(),null);
    }
    static Expr expression(String text,Map<String,Integer> vars,Map<String,Expr> helpers,NumericProgram.Meter budget){
        if(text.length()>505)throw new IllegalArgumentException("Слишком длинное выражение");
        Formula c=new Formula(text);c.names=vars;c.helpers=helpers;c.budget=budget;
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
            space();
            if(pos<s.length()&&Character.isLetter(s.charAt(pos))&&!s.startsWith("math.",pos)){
                int start=pos++;while(pos<s.length()&&(Character.isLetterOrDigit(s.charAt(pos))||s.charAt(pos)=='_'))pos++;
                String key=s.substring(start,pos);
                if(key.equals("x"))return v->v[0];if(key.equals("y"))return v->v[1];if(key.equals("z"))return v->v[2];
                Expr fn=helpers.get(key);
                if(fn!=null){
                    need("(");Expr a=sum();need(",");Expr b=sum();need(",");Expr c=sum();need(")");
                    return v->{budget.tick();return finite(fn.eval(new double[]{a.eval(v),b.eval(v),c.eval(v)}));};
                }
                Integer n=names.get(key);if(n==null)throw bad();return v->v[n];
            }
            if(eat("math.")){
                int k=pos;while(pos<s.length()&&Character.isLetter(s.charAt(pos)))pos++;
                String op=s.substring(k,pos);need("(");Expr a=sum();Expr b=eat(",")?sum():null;need(")");
                if(b==null){
                    if(op.equals("abs"))return v->Math.abs(a.eval(v));
                    if(op.equals("floor"))return v->Math.floor(a.eval(v));
                    if(op.equals("ceil"))return v->Math.ceil(a.eval(v));
                    if(op.equals("sin"))return v->Math.sin(a.eval(v));
                    if(op.equals("cos"))return v->Math.cos(a.eval(v));
                    if(op.equals("sqrt"))return v->finite(Math.sqrt(a.eval(v)));
                }else{
                    if(op.equals("hypot"))return v->finite(Math.hypot(a.eval(v),b.eval(v)));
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
        if(src.indexOf('\n')>=0)return NumericProgram.run(src,xyz);
        Expr f=compile(src);double[] result=new double[xyz.length/3];
        for(int i=0;i<result.length;i++)result[i]=finite(f.eval(new double[]{finite(xyz[3*i]),finite(xyz[3*i+1]),finite(xyz[3*i+2])}));
        return result;
    }
}
