package app.nexus.mobile;

import java.io.*;
import java.util.*;
import java.security.*;
import java.nio.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static app.nexus.mobile.Protocol.*;
import org.json.*;

/** NEXUS 2.0.7 M5 gateway. The device initiates all requests. */
final class Legacy {
    interface Host {
        void paired(String fingerprint)throws Exception;
        JSONObject options()throws Exception;
        boolean option(String key,boolean value)throws Exception;
        boolean accept(byte[] pcm,int epoch)throws Exception;
        void event(String name)throws Exception;
        byte[] speech(String answer)throws Exception;
    }
    static final class Result {
        final int code;final byte[] data;final boolean binary;
        Result(int code,byte[] bytes,boolean binary){this.code=code;this.data=bytes;this.binary=binary;}
        Result(int code,JSONObject doc){this(code,doc.toString().getBytes(UTF_8),false);}
        Result(int code){this(code,(code/100==2?"{\"ok\":true}":"{\"ok\":false}").getBytes(UTF_8),false);}
    }
    private final Host host;
    private final SecureRandom rng=new SecureRandom();
    private String trusted,candidate="",candidateIP="",code="";
    private long deadline=0;
    private int tries=0;
    private volatile int epoch;
    private long sequence=1,lastVoiceSeq=-1;
    private String state="READY",display="NEXUS AI готов",lastEvent="";
    volatile long seen=0;
    volatile String address="";
    volatile boolean recording;
    private static long now(){return System.nanoTime()/1000000;}
    Legacy(String saved,Host callbacks){trusted=saved;host=callbacks;}
    synchronized boolean paired(){return !trusted.isEmpty();}
    synchronized boolean waiting(){return deadline>now();}
    synchronized boolean hasChallenge(){return waiting()&&!candidate.isEmpty();}
    boolean online(){return seen!=0&&now()-seen<6000;}
    synchronized void openPair(){
        if(paired())return;
        deadline=now()+120000;candidate="";candidateIP="";tries=0;
        code=String.format(Locale.ROOT,"%06d",rng.nextInt(1000000));
    }
    synchronized void closePair(){deadline=0;candidate="";candidateIP="";code="";}
    synchronized boolean confirm(String digits)throws Exception{
        if(!hasChallenge())return false;
        if(!code.equals(digits.trim())){if(++tries>=5)closePair();return false;}
        host.paired(candidate);trusted=candidate;closePair();epoch++;
        publish("READY","Связь установлена. Удерживай A и говори.");return true;
    }
    synchronized void forget()throws Exception{
        host.paired("");trusted="";seen=0;address="";closePair();epoch++;
        publish("READY","NEXUS AI готов");
    }
    synchronized void suspend(){closePair();seen=0;recording=false;address="";epoch++;}
    int epoch(){return epoch;}
    synchronized void publish(String phase,String text){
        state=phase;display=card(text);sequence=sequence>=0x7ffffffeL?1:sequence+1;
    }
    static String fingerprint(String token)throws Exception{
        if(token==null||token.length()<8||token.length()>256||!token.matches("[!-~]+"))return "";
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(token.getBytes(UTF_8)));
    }
    synchronized boolean permitted(String ip,String hash){
        if(!paired()||!MessageDigest.isEqual(trusted.getBytes(UTF_8),hash.getBytes(UTF_8)))return false;
        address=ip;seen=now();return true;
    }
    private JSONObject screen(String status,String value,long seq)throws Exception{
        return new JSONObject().put("display",value).put("reply",value).put("state",status)
            .put("seq",seq).put("approval",JSONObject.NULL).put("last_event",lastEvent);
    }
    synchronized Result status(String ip,String hash)throws Exception{
        if(!permitted(ip,hash)){
            if(!waiting()||hash.isEmpty()||paired())return new Result(401);
            if(candidate.isEmpty()){candidate=hash;candidateIP=ip;}
            if(!candidate.equals(hash)||!candidateIP.equals(ip))return new Result(401);
            return new Result(200,screen("PAIR","Код для телефона\n"+code,0));
        }
        return new Result(200,screen(state,display,sequence).put("settings",host.options()));
    }
    Result speak(long requested)throws Exception{
        String answer;
        synchronized(this){
            if(requested!=sequence||requested==lastVoiceSeq||!state.startsWith("ANSWER")||!host.options().optBoolean("tts"))return new Result(404);
            answer=display;lastVoiceSeq=requested;
        }
        byte[] sound=host.speech(answer);
        synchronized(this){
            if(requested!=sequence||sound==null||sound.length<64||sound.length>120000)return new Result(404);
            return new Result(200,sound,true);
        }
    }
    Result message(String path,JSONObject request)throws Exception{
        if(path.equals("/device/settings")){
            String key=request.optString("key");
            if(!key.matches("tts|local_stt|streaming|autoscroll")||!(request.opt("value") instanceof Boolean))return new Result(400);
            boolean ok=host.option(key,request.getBoolean("value"));
            return new Result(ok?200:409,new JSONObject().put("settings",host.options()).put("reply",ok?"Готово":"Включи функцию на телефоне"));
        }
        if(!path.equals("/event"))return new Result(404);
        String event=request.optString("event");
        if(!event.matches("mode|session_start|session_stop|stop|confirm_button"))return new Result(400);
        synchronized(this){lastEvent=event;}
        if(event.equals("confirm_button"))return new Result(409);
        if(event.equals("session_start"))publish("SESSION","Диалог включён. Для каждого вопроса удерживай A.");
        if(event.equals("session_stop"))publish("READY","Диалог завершён.");
        if(event.equals("stop"))publish("STOPPED","Запрос отменён.");
        host.event(event);return new Result(200);
    }
    static byte[] unpack(String path,byte[] payload)throws IOException{
        if(path.equals("/voice/ptt-stream")){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            int p=0;boolean released=false;
            while(p+2<=payload.length){
                int size=(payload[p]&255)|((payload[p+1]&255)<<8);p+=2;
                if(size==0){released=true;break;}
                if((size&1)!=0||size>2048||size>payload.length-p||out.size()+size>3840000)throw new IOException("frame");
                out.write(payload,p,size);p+=size;
            }
            if(!released||p!=payload.length)throw new IOException("missing button release");
            payload=out.toByteArray();
        }else if(path.equals("/voice")){
            ByteBuffer b=ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);
            if(payload.length<44||b.getInt(0)!=0x46464952||b.getInt(4)!=payload.length-8||b.getInt(8)!=0x45564157||
                b.getInt(12)!=0x20746d66||b.getInt(16)!=16||b.getShort(20)!=1||b.getShort(22)!=1||
                b.getInt(24)!=16000||b.getShort(34)!=16||b.getInt(36)!=0x61746164||b.getInt(40)!=payload.length-44)
                throw new IOException("wav");
            payload=Arrays.copyOfRange(payload,44,payload.length);
        }else if(!path.equals("/voice/pcm-stream"))throw new IOException("path");
        if(payload.length<6400||payload.length>3840000||(payload.length&1)!=0)throw new IOException("audio");
        return payload;
    }
    Result audio(String path,byte[] data,int session)throws Exception{
        byte[] pcm=unpack(path,data);
        if(session!=epoch)return new Result(401);
        boolean accepted=host.accept(pcm,session);
        if(!accepted)return new Result(409);
        if(path.equals("/voice/ptt-stream"))return new Result(202);
        return new Result(200,screen("THINKING","Обрабатываю вопрос…",0));
    }
}
