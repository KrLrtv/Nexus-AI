package app.nexus.lab;
import java.nio.file.*;
import org.json.*;
public final class Restart {
    public static void main(String[] args)throws Exception{
        Archive ar=new Archive();
        Path p=Paths.get(args[0],"session.json"),h=p.resolveSibling("hash.txt");
        if(args.length>1){
            long seed=System.currentTimeMillis();JSONArray list=new JSONArray();int used=0;
            for(int i=0;i<4;i++){int t=Lab.choose(used,seed);used|=1<<t;list.put(ar.encode(Lab.develop(t,seed,Formula::run)));}
            String s=new JSONObject().put("seed",seed).put("records",list).toString();
            Files.writeString(p,s);Files.writeString(h,ar.digest(s));return;
        }
        String s=Files.readString(p),hash=Files.readString(h);
        try{ar.open(s+" ",hash);throw new AssertionError();}catch(IllegalArgumentException good){}
        JSONArray a=ar.open(s,hash).getJSONArray("records");
        int seen=0;
        for(int i=0;i<a.length();i++){
            Lab.Report r=ar.decode(a.getJSONObject(i));seen|=1<<r.type;
            for(int j=0;j<2;j++){
                Lab.Sample[] v=Lab.data(r.type,j==0?r.seed^0x5678231a8da4L:System.nanoTime(),j==0?40:32);
                if(Lab.score(v,Formula.run(r.src,Lab.inputs(v)))!=v.length)throw new AssertionError();
            }
        }
        if(seen!=15)throw new AssertionError();
        System.out.println("Archive roundtrip OK, 4 programs, previous and fresh samples, corrupt archive rejected");
    }
}
