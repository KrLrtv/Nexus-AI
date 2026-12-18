package app.nexus.lab;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.util.*;
import java.security.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

final class Snapshot {
 static final int LIMIT=2097152;
 static byte[] crypt(byte[] input,char[] pass,boolean seal)throws Exception{
    if(pass.length<10||pass.length>128||input.length>LIMIT||(!seal&&input.length<48))throw new IllegalArgumentException();
    byte[] head=new byte[32];
    if(seal){new SecureRandom().nextBytes(head);head[0]=78;head[1]=88;head[2]=83;head[3]=1;}
    else {System.arraycopy(input,0,head,0,32);if(head[0]!=78||head[1]!=88||head[2]!=83||head[3]!=1)throw new IllegalArgumentException();}
    PBEKeySpec spec=new PBEKeySpec(pass,Arrays.copyOfRange(head,4,20),210000,256);
    byte[] key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    spec.clearPassword();
    try{
     Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
     c.init(seal?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(head,20,32)));
     c.updateAAD(head);
     if(!seal)return c.doFinal(input,32,input.length-32);
     byte[] b=c.doFinal(input);if(b.length+32>LIMIT)throw new IllegalArgumentException();
     byte[] out=Arrays.copyOf(head,b.length+32);System.arraycopy(b,0,out,32,b.length);return out;
    }finally{Arrays.fill(key,(byte)0);}
 }
 static byte[] pack(Agent a,char[] pass)throws Exception{
    Agent copy=new Agent(a.save());copy.messages=new JSONArray();copy.rig.display="Восстановлено";copy.pending="";
    return crypt(copy.save().getBytes(StandardCharsets.UTF_8),pass,true);
 }
 static Agent unpack(byte[] buf,char[] pass,Lab.Runner vm)throws Exception{
    Agent a=new Agent(new String(crypt(buf,pass,false),StandardCharsets.UTF_8));
    if(a.skills.length()>40||a.notes.length()>80||a.events.length()>80||a.scenes.length()>12||a.seen.length()>202||
       (a.range!=127&&a.range!=255&&a.range!=1023))throw new IllegalArgumentException();
    a.learned=0;boolean[] imported=new boolean[3];
    Workshop.validate(a);Instruments.validate(a,vm);
    for(int i=0;i<a.skills.length();i++){
       JSONObject s=a.skills.getJSONObject(i);String src=s.getString("src");int k=s.getInt("kind");
       if(k< -7||k>3||(k==-7)!=s.has("discovery")||!new Archive().digest(src).equals(s.getString("hash")))throw new IllegalArgumentException();
       if(k>=0)a.learned|=1<<k;
       if(k==-7)Discovery.validate(a,s,vm);
       else if(k<=-4){
          int channel=-4-k;
          if(imported[channel])throw new IllegalArgumentException();
          imported[channel]=true;
          Investigator.validate(a,s,channel,vm);
       }else if(k==-2||k==-3){
          Agent probe=new Agent();probe.range=a.range;probe.inverted=a.inverted;Research.develop(probe,vm,k,"Проверка");
          if(!src.equals(probe.skills.getJSONObject(0).getString("src")))throw new IllegalArgumentException();
       }else{
          String rows=s.getString("rows");
          if(k>=0){
             // Older built-in calibration fixtures could repeat an identical measurement.
             String[] lines=rows.trim().split("[\\r\\n]+");
             if(lines.length>32)throw new IllegalArgumentException();
             rows=String.join("\n",new LinkedHashSet<>(Arrays.asList(lines)));
          }
          Forge.Set set=Forge.Set.parse(s.getString("title"),rows);
          if(set.matches(vm.run(src,set.xyz))!=set.answers.length)throw new IllegalArgumentException();
       }
    }
    a.messages=new JSONArray();a.pending="";a.auto=false;a.rig.paused=true;a.log("Копия проверена. Стенд приостановлен.");
    return a;
 }
}
