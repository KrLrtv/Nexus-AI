package app.nexus.lab;
import java.util.*;
import java.util.regex.*;

// Closed grammar. The only mutable values are slots in this invocation's numeric frame.
final class NumericProgram {
 static final int MAX=1536, STEPS=4096, TOTAL=32768;
 static final class Meter {
    int left=TOTAL,row;
    final long start=System.nanoTime();
    void tick(){
       if(--left<0||--row<0||Thread.currentThread().isInterrupted()||System.nanoTime()-start>=1500000000L)
          throw new IllegalArgumentException("Превышен лимит вычислений");
    }
 }
 interface Op {void execute(double[] frame,Meter meter);}
 static final Pattern ASSIGN=Pattern.compile("(local +)?([a-z][a-z0-9_]{0,15}) *= *(.+)");
 static final Pattern IF=Pattern.compile("if +([^<>=]+)(<=|>=|<|>|==|~=)(.+) +then");
 static final Pattern LOOP=Pattern.compile("for +([a-z][a-z0-9_]{0,15}) *= *1 *, *([1-9][0-9]?) +do");
 static final Pattern FUNCTION=Pattern.compile("local +function +([a-z][a-z0-9_]{0,15}) *\\( *x *, *y *, *z *\\) +return +(.+) +end");
 final Map<String,Formula.Expr> helpers=new HashMap<>();
 final Meter budget=new Meter();
 final Map<String,Integer> slots=new HashMap<>();
 final Set<String> counters=new HashSet<>();
 final String[] lines;
 int at,next=3;
 private NumericProgram(String src){
    lines=src.replace("\r\n","\n").split("\n",-1);
    if(lines.length>48)throw bad();
    for(int i=0;i<lines.length;i++)lines[i]=lines[i].trim();
 }
 IllegalArgumentException bad(){return new IllegalArgumentException("Недопустимая команда около строки "+Math.max(1,at));}
 int declare(String name){
    if(next>=19||slots.containsKey(name)||Arrays.asList("x","y","z","math","local","if","else","then","end","do","for","while","return","true","false","nil","in","and","or","not","function","break","goto","elseif","repeat","until").contains(name))throw bad();
    slots.put(name,next);return next++;
 }
 Formula.Expr expr(String s){return Formula.expression(s.trim(),slots,helpers,budget);}
 static boolean test(double a,String sign,double b){
    switch(sign){
      case "<":return a<b;case ">":return a>b;case "<=":return a<=b;
      case ">=":return a>=b;case "==":return a==b;case "~=":return a!=b;
      default:throw new IllegalArgumentException();
    }
 }
 void end(){if(at>=lines.length||!lines[at++].equals("end"))throw bad();}
 Op block(int depth){
    if(depth>4)throw bad();
    ArrayList<Op> ops=new ArrayList<>();
    while(at<lines.length){
       String line=lines[at];
       if(line.equals("end")||line.equals("else")||line.startsWith("return "))break;
       at++;if(line.isEmpty())continue;
       Matcher a=ASSIGN.matcher(line),b=IF.matcher(line),c=LOOP.matcher(line);
       if(b.matches()){
          Formula.Expr l=expr(b.group(1)),r=expr(b.group(3));String sign=b.group(2);
          Op yes=block(depth+1);Op no=(v,m)->{};
          if(at<lines.length&&lines[at].equals("else")){at++;no=block(depth+1);}
          end();Op other=no;
          ops.add((v,m)->{if(test(l.eval(v),sign,r.eval(v)))yes.execute(v,m);else other.execute(v,m);});
       }else if(c.matches()){
          int n=Integer.parseInt(c.group(2));if(n>64)throw bad();
          String name=c.group(1);int idx=declare(name);counters.add(name);
          Op body=block(depth+1);end();slots.remove(name);counters.remove(name);
          ops.add((v,m)->{for(int j=1;j<=n;j++){m.tick();v[idx]=j;body.execute(v,m);}});
       }else if(a.matches()){
          String name=a.group(2);Formula.Expr value=expr(a.group(3));
          if(a.group(1)!=null){if(depth!=0)throw bad();declare(name);}
          if(!slots.containsKey(name)||counters.contains(name)||helpers.containsKey(name))throw bad();
          int idx=slots.get(name);ops.add((v,m)->v[idx]=Formula.finite(value.eval(v)));
       }else throw bad();
    }
    return (v,m)->{for(Op op:ops){m.tick();op.execute(v,m);}};
 }
 static double[] run(String src,double[] xyz){
    if(src.length()>MAX||src.indexOf('\0')>=0||src.contains("--"))throw new IllegalArgumentException("Недопустимый исходный текст");
    NumericProgram p=new NumericProgram(src.trim());Meter meter=p.budget;
    while(p.at<p.lines.length){
       Matcher h=FUNCTION.matcher(p.lines[p.at]);if(!h.matches())break;
       if(p.helpers.size()>=4)throw p.bad();
       String name=h.group(1);p.declare(name);
       // Helpers see only their three arguments. No calls, recursion or shared frame.
       p.helpers.put(name,Formula.expression(h.group(2),Collections.emptyMap()));p.at++;
    }
    Op program=p.block(0);
    if(p.at!=p.lines.length-1||!p.lines[p.at].startsWith("return "))throw p.bad();
    Formula.Expr result=p.expr(p.lines[p.at].substring(7));
    double[] out=new double[xyz.length/3];
    for(int i=0;i<out.length;i++){
       double[] frame=new double[p.next];
       for(int j=0;j<3;j++)frame[j]=Formula.finite(xyz[3*i+j]);
       meter.row=STEPS;meter.tick();program.execute(frame,meter);
       out[i]=Formula.finite(result.eval(frame));
    }
    return out;
 }
}
