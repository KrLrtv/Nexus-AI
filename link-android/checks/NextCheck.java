package app.nexus.lab;
import java.util.*;
public class NextCheck{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
 Lab.Runner vm=Formula::run;
 Agent d=new Agent();d.remember("стереть");d.answer("заметки",d.local("заметки",vm));d.forget(0);check(!d.save().contains("стереть"));
 for(int m:new int[]{127,255,1023})for(boolean inv:new boolean[]{false,true}){
 Agent a=new Agent();a.range=m;a.inverted=inv;
 a.local("Научись управлять этой лампой",vm);
 for(int i=0;i<=100;i++){check(a.local("Светильник "+i+"%",vm).contains("BLE"));check(a.second==i);}
 a.local("Изучи уровень",vm);check(a.local("Уровень 1 0 1",vm).contains("45.00"));
 check(a.local("Уровень 0 0 0",vm).contains("Нет"));
 for(int k=0;k<4;k++){Forge.Fixture f=Forge.choose(42,a.learned);a.install(Forge.auto(42,a.learned,vm,null),f.kind);}
 a.remember("пример");a.answer("secret","hidden");
 char[] pass="test-password".toCharArray();
 byte[] buf=Snapshot.pack(a,pass);Agent b=Snapshot.unpack(buf,pass,vm);
 check(b.rig.paused&&!b.auto&&b.messages.length()==0&&b.notes.length()==1&&b.skills.length()==6);
 b.rig.paused=false;check(b.local("Светильник 37%",vm).contains("BLE")&&b.second==37);
 buf[39]^=1;try{Snapshot.unpack(buf,pass,vm);throw new Error();}catch(javax.crypto.BadPaddingException ok){}
 Research.find(b,-3).put("hash","wrong");
 for(int n=0;n<3;n++)b.local("Светильник 60%",vm);
 check(b.local("Светильник 60%",vm).contains("карантине")&&b.second==37);
 }
 System.out.println("606 BLE levels, 6 inclinometers, restore, tamper, quarantine OK");
 }
}
