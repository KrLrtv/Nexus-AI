package app.nexus.mobile;

import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.*;
import static java.nio.charset.StandardCharsets.*;
import static app.nexus.mobile.Protocol.*;
import org.json.*;

public class GatewayCheck {
    static int checks;
    static final String TOKEN="mock-stick-auth-abcdefghij";
    static void ok(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
    interface Job{void run()throws Exception;}
    static void fail(Job j)throws Exception{try{j.run();}catch(IOException e){ok(true);return;}throw new AssertionError("negative check");}
    static void write(ByteArrayOutputStream o,String s)throws Exception{o.write(s.getBytes(US_ASCII));}
    static final class Fake implements Legacy.Host{
        volatile byte[] samples;
        volatile String saved="",event="";
        volatile int recordings;
        boolean busy;
        JSONObject prefs;
        Fake()throws Exception{prefs=new JSONObject().put("tts",true).put("streaming",false).put("local_stt",false).put("autoscroll",true);}
        public void paired(String hash){saved=hash;}
        public JSONObject options(){return prefs;}
        public boolean option(String key,boolean value)throws Exception{
            if(key.equals("local_stt"))return false;prefs.put(key,value);return true;
        }
        public boolean accept(byte[] pcm,int epoch){if(busy)return false;samples=pcm;recordings++;return true;}
        public void event(String s){event=s;}
        public byte[] speech(String answer){return answer.equals("Ответ на экране")?new byte[120000]:null;}
    }
    static class Reply{
        int code;byte[] data;
        Reply(byte[] all)throws Exception{
            String hdr=new String(all,ISO_8859_1);int end=hdr.indexOf("\r\n\r\n");
            if(end<0||!hdr.startsWith("HTTP/1.1 "))throw new IOException("status");
            code=Integer.parseInt(hdr.substring(9,12));data=Arrays.copyOfRange(all,end+4,all.length);
            if(!hdr.contains("Content-Length: "+data.length+"\r\n"))throw new AssertionError("length");
        }
        JSONObject obj()throws Exception{return new JSONObject(new String(data,UTF_8));}
    }
    static Reply fetch(Gateway g,String method,String path,String token,String headers,byte[] body)throws Exception{
        try(Socket s=new Socket("127.0.0.1",g.port())){
            s.setSoTimeout(5000);
            OutputStream out=s.getOutputStream();
            out.write((method+" "+path+" HTTP/1.1\r\nHost: 192.168.43.1:8765\r\n"+
                (token==null?"":"X-Device-Token: "+token+"\r\n")+headers+"Connection: close\r\n\r\n").getBytes(US_ASCII));
            out.write(body);out.flush();s.shutdownOutput();
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] part=new byte[2048];
            int n;while((n=s.getInputStream().read(part))>0)bytes.write(part,0,n);
            return new Reply(bytes.toByteArray());
        }
    }
    static Reply get(Gateway g,String path,String token)throws Exception{return fetch(g,"GET",path,token,"",new byte[0]);}
    static Reply post(Gateway g,String path,byte[] data)throws Exception{
        return fetch(g,"POST",path,TOKEN,"Content-Type: application/json\r\nContent-Length: "+data.length+"\r\n",data);
    }
    static Reply stream(Gateway g,String path,byte[] data)throws Exception{
        return fetch(g,"POST",path,TOKEN,"Content-Type: application/octet-stream\r\nTransfer-Encoding: chunked\r\n",data);
    }
    static byte[] chunks(byte[] pcm,boolean released,boolean httpEnd,boolean prefix)throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        for(int p=0;p<pcm.length;p+=1024){
            int n=Math.min(1024,pcm.length-p);
            write(o,Integer.toHexString(n+(prefix?2:0))+"\r\n");
            if(prefix){o.write(n&255);o.write(n>>8);}
            o.write(pcm,p,n);write(o,"\r\n");
        }
        if(released&&prefix){write(o,"2\r\n");o.write(0);o.write(0);write(o,"\r\n");}
        if(httpEnd)write(o,"0\r\n\r\n");
        return o.toByteArray();
    }
    static void protocol()throws Exception{
        Fake host=new Fake();Legacy link=new Legacy("",host);
        try(Gateway g=new Gateway(link,true)){
            ok(get(g,"/status",TOKEN).code==401);link.openPair();
            ok(get(g,"/status",null).code==401);
            Reply pair=get(g,"/status",TOKEN);ok(pair.code==200);ok(pair.obj().getString("state").equals("PAIR"));
            String pin=pair.obj().getString("display").split("\n")[1];ok(pin.matches("[0-9]{6}"));
            ok(link.hasChallenge());ok(get(g,"/status","otherdevice").code==401);
            ok(!link.confirm("invalid"));ok(!link.paired());ok(link.confirm(pin));ok(link.paired());
            ok(!host.saved.equals(TOKEN)&&host.saved.equals(Legacy.fingerprint(TOKEN)));
            ok(get(g,"/status","badsecret").code==401);ok(get(g,"/status",TOKEN).code==200);ok(link.online());
            ok(get(g,"/status",TOKEN).obj().getJSONObject("settings").getBoolean("tts"));
            ok(get(g,"/status",TOKEN).obj().isNull("approval"));ok(!link.confirm(pin));
            ok(post(g,"/device/settings","{\"key\":\"autoscroll\",\"value\":false}".getBytes(UTF_8)).code==200);
            ok(!get(g,"/status",TOKEN).obj().getJSONObject("settings").getBoolean("autoscroll"));
            ok(post(g,"/device/settings","{\"key\":\"local_stt\",\"value\":true}".getBytes(UTF_8)).code==409);
            ok(post(g,"/device/settings","{\"key\":\"cloud_audio\",\"value\":true}".getBytes(UTF_8)).code==400);
            ok(post(g,"/event","{\"event\":\"session_start\"}".getBytes(UTF_8)).code==200);ok(host.event.equals("session_start"));
            ok(post(g,"/event","{\"event\":\"session_stop\"}".getBytes(UTF_8)).code==200);ok(host.event.equals("session_stop"));
            ok(post(g,"/event","{\"event\":\"confirm_button\"}".getBytes(UTF_8)).code==409);
            ok(post(g,"/gesture/sample","{\"features\":[1,2,3,4,5,6]}".getBytes(UTF_8)).code==404);
            ok(post(g,"/learn","{}".getBytes(UTF_8)).code==404);
            ok(post(g,"/extensions/propose","{}".getBytes(UTF_8)).code==404);
            ok(post(g,"/api","{}".getBytes(UTF_8)).code==404);
            ok(get(g,"/v1/drafts",TOKEN).code==404);
            ok(get(g,"/ask",TOKEN).code==404);ok(get(g,"/status",null).code==401);
            byte[] wave=new byte[32000];new Random(91).nextBytes(wave);
            String p="/voice/ptt-stream";
            ok(stream(g,p,chunks(wave,true,true,true)).code==202);
            ok(Arrays.equals(wave,host.samples));ok(host.recordings==1&&!link.recording);
            ok(stream(g,p,chunks(wave,false,true,true)).code==400);
            ok(stream(g,p,chunks(wave,true,false,true)).code==400);
            ok(stream(g,p,chunks(new byte[3072],true,true,true)).code==400);
            ok(stream(g,p,chunks(new byte[7201],true,true,true)).code==400);
            ok(stream(g,p,"5\r\nabcde\r\n0\r\n\r\n".getBytes(US_ASCII)).code==400);
            ok(stream(g,p,"FFFFFF\r\n".getBytes(US_ASCII)).code==400);
            ok(host.recordings==1);
            ok(fetch(g,"POST",p,TOKEN,"Transfer-Encoding: chunked\r\nContent-Length: 0\r\n",new byte[0]).code==400);
            ok(fetch(g,"POST",p,TOKEN,"Content-Length: 0\r\nContent-Length: 0\r\n",new byte[0]).code==400);
            ok(fetch(g,"POST",p,"notpaired","Content-Length: 0\r\n",new byte[0]).code==401);
            ok(host.recordings==1);host.busy=true;ok(stream(g,p,chunks(wave,true,true,true)).code==409);host.busy=false;
            ok(stream(g,"/voice/pcm-stream",chunks(wave,false,true,false)).code==200);
            ok(Arrays.equals(host.samples,wave));ok(post(g,"/voice",wav(wave)).code==200);ok(Arrays.equals(host.samples,wave));
            ok(post(g,"/voice",new byte[6400]).code==400);
            byte[] full=new byte[3840000];full[full.length-1]=55;
            ok(stream(g,p,chunks(full,true,true,true)).code==202);ok(Arrays.equals(host.samples,full));ok(host.recordings==4);
            link.publish("ANSWER","Ответ на экране");
            JSONObject status=get(g,"/status",TOKEN).obj();
            ok(status.getString("display").equals("Ответ на экране"));ok(status.getString("state").equals("ANSWER"));
            long seq=status.getLong("seq");String url="/tts/pcm?seq="+seq;
            ok(get(g,url,"badsecret").code==401);ok(get(g,url,TOKEN).data.length==120000);ok(get(g,url,TOKEN).code==404);
            Legacy restarted=new Legacy(host.saved,host);ok(restarted.status("192.168.1.12",Legacy.fingerprint(TOKEN)).code==200);
            int epoch=link.epoch();link.forget();ok(host.saved.isEmpty());ok(!link.paired()&&!link.online());
            ok(link.audio("/voice",wav(wave),epoch).code==401);ok(get(g,"/status",TOKEN).code==401);
            link.openPair();get(g,"/status",TOKEN);for(int i=0;i<5;i++)ok(!link.confirm("invalid"));ok(!link.waiting());
        }
        ok(!link.online());
    }
    static void audio()throws Exception{
        ok(privateIP("192.168.43.2"));ok(privateIP("172.16.0.9"));ok(privateIP("10.0.0.2"));
        for(String ip:new String[]{"0.0.0.0","8.8.8.8","127.0.0.1","172.32.0.1","192.168.2.256","::1"})ok(!privateIP(ip));
        byte[] pcm=new byte[6400];ok(wav(pcm).length==6444);
        fail(()->wav(new byte[6398]));fail(()->wav(new byte[6401]));fail(()->wav(new byte[3840002]));
        ok(wav(new byte[3840000]).length==3840044);
        fail(()->Legacy.unpack("/voice/ptt-stream",new byte[]{0,0,1,1}));
        fail(()->Legacy.unpack("/voice/ptt-stream",new byte[]{-1,-1,0,0}));
        byte[] s=AudioFormat20.buzzer(new byte[32000],16000,1);ok(s.length==8000);ok((s[0]&255)==128);
        ok(AudioFormat20.buzzer(new byte[1000000],16000,1).length==120000);
        fail(()->AudioFormat20.buzzer(new byte[16000],1,1));
        ok(Remotes.local("ВЫКЛЮЧИ телевизор!").equals("power"));ok(Remotes.local("Как выключить телевизор?").isEmpty());
        ok(Remotes.local("Запомни фразу").isEmpty());ok(Remotes.hex(Remotes.press("mute")).equals("E200"));
        fail(()->Remotes.press("write"));fail(()->Remotes.bytes("F"));
        ok(card("**Проверка**").equals("Проверка"));
    }
    public static void main(String[] args)throws Exception{protocol();audio();System.out.println("OK "+checks+" NEXUS 2.0 checks");}
}
