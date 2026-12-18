package app.nexus.lab;
import java.util.*;
import org.json.*;
import java.nio.file.*;

public final class SimCheck {
    static int checks=0;
    static void ok(boolean b){if(!b)throw new AssertionError("case "+checks);checks++;}
    static Lab.Runner run=Formula::run;
    public static void main(String[] args)throws Exception{
        Path save=Paths.get(args[0],"world.json");
        if(args.length==1){
            Agent a=new Agent(Files.readString(save));ok(a.skills.length()==5);
            ok(a.local("Площадь 12 4 0",run).endsWith("48"));
            ok(a.local("заметки",run).contains("бумагу"));
            for(int i=0;i<4;i++){JSONObject s=a.skills.getJSONObject(i);
                Forge.Fixture f=new Forge.Fixture(s.getInt("kind"),223);
                Forge.Set c=f.observe(997,72);
                ok(c.matches(run.run(s.getString("src"),c.xyz))==72);
            }
            System.out.println("State restoration OK / "+checks);return;
        }
        System.out.println(Rig.selftest());
        Agent a=new Agent();
        for(int i=0;i<100;i++){
            int mask=0;
            for(int j=0;j<4;j++){
                long seed=i==0?223:81321111L+i;
                int type=Forge.choose(seed,mask).kind;
                Forge.Result r=Forge.auto(seed,mask,run,null);ok(r.passed==64);ok(r.tried>0);
                if(i==0){a.install(r,type);System.out.println(type+" "+r.src);}
                mask|=1<<type;
            }
            ok(mask==15);
        }
        Forge.Set examples=Forge.Set.parse("Площадь","2 3 0 = 6\n5 6 0 = 30\n7 2 0 = 14\n4 5 0 = 20");
        Forge.Result custom=Forge.custom(examples,run,null);
        a.install(custom,-1);ok(a.local("Площадь 12 4 0",run).endsWith("48"));
        ok(a.local("Выключи телевизор",run).contains("выключен"));ok(!a.rig.power);
        ok(a.local("выключи телевизор",run).contains("уже"));ok(a.rig.commands==1);
        a.local("Лампа 33%",run);ok(a.rig.brightness==33);
        a.local("Запомни купить бумагу",run);ok(a.local("заметки",run).contains("купить бумагу"));
        a.local("Стоп",run);a.local("Включи телевизор",run);ok(!a.rig.power);
        a.local("Продолжить",run);a.local("Включи ТВ",run);ok(a.rig.power);
        int[] calls={0};
        Forge.Result fix=Forge.custom(examples,run,prompt->{ok(!prompt.contains("4.0 5.0 0.0"));calls[0]++;return calls[0]==1?"return os.execute()":calls[0]==2?"return y":"return x*y";});
        ok(fix.cloud==3&&fix.via.equals("Gemini"));
        try{Forge.custom(examples,run,prompt->{throw new Protocol.Problem("429");});throw new AssertionError();}catch(Protocol.Problem expected){ok(true);}
        try{Forge.custom(Forge.Set.parse("Ошибка","1 0 0 2\n2 0 0 4\n3 0 0 41"),run,null);throw new AssertionError();}catch(Protocol.Problem expected){ok(true);}
        Files.writeString(save,a.save());a.remove(0);ok(!a.auto&&a.skills.length()==4);
        System.out.println("Simulation checks: "+checks);
    }
}
