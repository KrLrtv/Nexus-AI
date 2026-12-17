package app.nexus.lab;
import java.nio.file.*;
import java.util.*;
public class Tests{
    static int checks=0;
    static void check(boolean b){if(!b)throw new AssertionError("case "+checks);checks++;}
    public static void main(String[] args)throws Exception{
        Path store=Paths.get(args[0]);
        if(args.length==1){
            for(int i=0;i<4;i++){
                String src=new String(Files.readAllBytes(store.resolve(i+".lua")),"UTF-8");
                for(int seed=200;seed<300;seed++){
                    Lab.Sample[] f=Lab.data(i,seed,100);
                    check(Lab.score(f,Formula.run(src,Lab.inputs(f)))==f.length);
                }
            }
            System.out.println("Fresh JVM, persisted skills replay: "+checks+" batches passed");
            return;
        }
        for(int seed=0;seed<50;seed++){
            int mask=0;
            for(int j=0;j<4;j++){
                int t=Lab.choose(mask,seed);check(t>=0&&(mask&1<<t)==0);
                mask|=1<<t; Lab.Report r=Lab.develop(t,seed,Formula::run);
                check(r.first<12);check(r.passed==40);
                if(seed==1){
                    System.out.println(t+" "+r.src+" "+r.first+"/12 -> "+r.passed+"/40");
                    Files.write(store.resolve(t+".lua"),r.src.getBytes("UTF-8"));
                }
            }
            check(Lab.choose(mask,seed)==-1);
        }
        for(String x:new String[]{"while true do end","os.execute()","return math.random()","return 1/0","return 0/0","return math.sqrt(-1)","return x;return y","return x--z","return _G","return math.max(1)","return z..x","return "+"(".repeat(24)+"x"+")".repeat(24),"return x"+" ".repeat(600)}){
            try{Formula.run(x,new double[]{1,2,3});throw new AssertionError(x);}catch(IllegalArgumentException ok){checks++;}
        }
        try{Lab.develop(0,42,(s,xyz)->new double[xyz.length/3]);throw new AssertionError();}catch(IllegalStateException ok){checks++;}
        System.out.println(checks+" checks passed");
    }
}
