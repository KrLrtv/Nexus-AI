package app.nexus.lab;
import java.util.*;

final class Lab {
    static final String[] names={"Сила ускорения","Размах вибрации","Пиковая нагрузка","Среднее показание"};
    static final String[] goals={"Измерить ускорение при любом повороте стика.","Измерить разницу между крайними показаниями.","Найти самый сильный импульс независимо от знака.","Сгладить серию из трёх отсчётов."};
    static final String[] units={"g","g","g","g"};
    static final int COUNT=40;
    static final class Sample {
        final double[] xyz; final double goal;
        Sample(double a,double b,double c,double goal){xyz=new double[]{a,b,c};this.goal=goal;}
    }
    // Targets originate in a fixture, separately from the expression generator.
    static Sample sample(int type,int i,Random r) {
        double g=(1+r.nextInt(300))/100.0;
        if(i==0)return new Sample(0,0,0,0);
        if(type==0){
            if(i==1)return new Sample(0,0,-1,1);
            if(i==2)return new Sample(0.6,0.8,0,1);
            double a=6.28*r.nextDouble(),b=3.14*r.nextDouble();
            return new Sample(g*Math.cos(a)*Math.sin(b),g*Math.sin(a)*Math.sin(b),g*Math.cos(b),g);
        }
        double center=(r.nextInt(301)-150)/100.0;
        double[] v;double t;
        if(type==1){v=new double[]{center,center+g,center+g*r.nextDouble()};t=g;}
        else if(type==2){v=new double[]{i%2==0?g:-g,g*r.nextDouble(),-g*r.nextDouble()};t=g;}
        else {double k=r.nextDouble();v=new double[]{center+g,center-g*k,center-g*(1-k)};t=center;}
        for(int j=2;j>0;j--){int p=r.nextInt(j+1);double tmp=v[j];v[j]=v[p];v[p]=tmp;}
        return new Sample(v[0],v[1],v[2],t);
    }
    static Sample[] data(int type,long seed,int count){
        Random r=new Random(seed); Sample[] records=new Sample[count];
        for(int i=0;i<count;i++)records[i]=sample(type,count<=12?i:i+4,r);
        return records;
    }
    static double[] inputs(Sample[] s){
        double[] d=new double[s.length*3];
        for(int i=0;i<s.length;i++)System.arraycopy(s[i].xyz,0,d,i*3,3);
        return d;
    }
    static int score(Sample[] s,double[] out){
        if(out.length!=s.length)return 0;
        int n=0;for(int i=0;i<s.length;i++)if(Math.abs(out[i]-s[i].goal)<0.000001)n++;return n;
    }
    static int choose(int mask,long seed){
        double worst=-1;int best=-1;
        for(int i=0;i<names.length;i++){
            if((mask&(1<<i))!=0)continue;
            double error=0;
            for(Sample s:data(i,seed,10)) error+=Math.abs(s.goal-s.xyz[0]);
            if(error>worst){worst=error;best=i;}
        }
        return best;
    }
    // The synthesizer receives only observations. It has no task ID or access to the oracle.
    static String combine(int op,String a,String b){
        switch(op){case 0:return "("+a+"+"+b+")";case 1:return "("+a+"-"+b+")";
        case 2:return "math.max("+a+","+b+")";default:return "math.min("+a+","+b+")";}
    }
    static String transform(int op,String x){
        switch(op){case 1:return "math.abs("+x+")";case 2:return "("+x+"*"+x+")";default:return x;}
    }
    static class Search {
        int tried;
        String solve(Sample[] train){
            double[] in=inputs(train);List<String> base=new ArrayList<>();
            for(int t=0;t<3;t++)for(int k=0;k<4;k++){
                String a=transform(t,"x"),b=transform(t,"y"),c=transform(t,"z");
                base.add(combine(k,combine(k,a,b),c));
            }
            List<String> options=new ArrayList<>(base);
            for(String s:base){options.add("("+s+"/3)");options.add("math.sqrt("+s+")");}
            for(String s:base)for(String q:base)if(!s.equals(q))options.add(combine(1,s,q));
            for(String e:options){
                tried++;String src="return "+e;
                try{if(score(train,Formula.run(src,in))==train.length)return src;}
                catch(IllegalArgumentException ignored){}
            }
            throw new IllegalStateException("Нет подходящей формулы");
        }
    }
    interface Runner {double[] run(String source,double[] xyz)throws Exception;}
    static class Report {
        int type,first,passed,attempts;
        long seed;
        String src;
    }
    static Report develop(int type,long seed,Runner engine)throws Exception{
        Sample[] train=data(type,seed,12);
        Report report=new Report();report.type=type;report.seed=seed;
        report.first=score(train,engine.run("return x",inputs(train)));
        Search search=new Search();
        report.src=search.solve(train);report.attempts=search.tried;
        Sample[] test=data(type,seed^0x5678231a8da4L,COUNT);
        report.passed=score(test,engine.run(report.src,inputs(test)));
        if(report.passed!=COUNT)throw new IllegalStateException("Проверка не пройдена");
        return report;
    }
}
