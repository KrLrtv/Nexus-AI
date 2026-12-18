package app.nexus.lab;

import java.io.*;
import java.util.*;
import java.net.*;
import javax.net.ssl.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static app.nexus.lab.Protocol.Problem;

/** The model never chooses a URL, a socket address, a redirect or an HTTP header. */
final class Sources {
    static final String BOARD="https://docs.m5stack.com/en/core/StickC-Plus2";
    static final String SENSOR="https://raw.githubusercontent.com/m5stack/M5Unified/master/src/utility/IMU_Class.hpp";
    static final String NEC="https://raw.githubusercontent.com/Arduino-IRremote/Arduino-IRremote/master/src/ir_NEC.hpp";
    static final String RELEASE="https://api.github.com/repos/KrLrtv/Nexus-AI/releases/latest";
    static boolean allowed(String u){
        return BOARD.equals(u)||SENSOR.equals(u)||NEC.equals(u)||RELEASE.equals(u);
    }
    static boolean external(InetAddress ip){
        if(!(ip instanceof Inet4Address)||ip.isSiteLocalAddress()||ip.isLoopbackAddress()||
            ip.isLinkLocalAddress()||ip.isMulticastAddress()||ip.isAnyLocalAddress())return false;
        byte[] raw=ip.getAddress();int a=raw[0]&255,b=raw[1]&255;
        return a>0&&a<224&&!(a==100&&b>=64&&b<=127)&&!(a==192&&(b==0||b==88))&&
            !(a==198&&(b==18||b==19||b==51))&&!(a==203&&b==0);
    }
    static String line(InputStream in)throws Exception{
        StringBuilder s=new StringBuilder();int ch;
        while((ch=in.read())!=-1&&s.length()<=4096){
            if(ch==10&&s.length()>0&&s.charAt(s.length()-1)==13)return s.substring(0,s.length()-1);
            s.append((char)ch);
        }
        throw new IOException();
    }
    static byte[] body(InputStream in,int max,long end)throws Exception{
        if(!line(in).matches("HTTP/1\\.[01] 200( .*)?"))throw new IOException();
        boolean chunks=false;int length=-1;
        for(int count=0;;count++){
            if(count>=80)throw new IOException();
            String h=line(in).toLowerCase(Locale.ROOT);
            if(h.isEmpty())break;
            if(h.startsWith("content-length:")){
                if(length!=-1)throw new IOException();
                length=Integer.parseInt(h.substring(15).trim());if(length<0||length>max)throw new IOException();
            }
            if(h.startsWith("transfer-encoding:")){
                if(!h.substring(18).trim().equals("chunked")||chunks)throw new IOException();
                chunks=true;
            }
            if(h.startsWith("content-encoding:")&&!h.substring(17).trim().equals("identity"))throw new IOException();
        }
        if(chunks==(length!=-1))throw new IOException();
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];
        int blocks=0;
        do{
            if(++blocks>2048||System.nanoTime()>end)throw new IOException();
            if(chunks){
                String size=line(in);
                if(!size.matches("[a-fA-F0-9]{1,7}"))throw new IOException();
                length=Integer.parseInt(size,16);if(length==0)break;
            }
            if(length>max-out.size())throw new IOException();
            while(length>0){
                if(System.nanoTime()>end||Thread.currentThread().isInterrupted())throw new IOException();
                int n=in.read(buf,0,Math.min(length,buf.length));if(n<=0)throw new EOFException();
                length-=n;out.write(buf,0,n);
            }
            if(chunks&&!line(in).isEmpty())throw new IOException();
        }while(chunks);
        return out.toByteArray();
    }
    static String fetch(String url)throws Exception{
        if(!allowed(url))throw new Problem("Адрес отсутствует в списке документации.");
        URL u=new URL(url);String host=u.getHost();long end=System.nanoTime()+12000000000L;
        InetAddress dest=null;
        for(InetAddress ip:InetAddress.getAllByName(host))if(external(ip)){dest=ip;break;}
        if(dest==null)throw new IOException();
        try(Socket raw=new Socket(Proxy.NO_PROXY)){
            raw.connect(new InetSocketAddress(dest,443),4500);
            try(SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(raw,host,443,true)){
                tls.setSoTimeout(4500);
                SSLParameters params=tls.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");tls.setSSLParameters(params);
                tls.startHandshake();
                String q="GET "+u.getFile()+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: NexusLink/3.1\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
                tls.getOutputStream().write(q.getBytes(StandardCharsets.US_ASCII));
                return new String(body(new BufferedInputStream(tls.getInputStream()),786432,end),StandardCharsets.UTF_8);
            }
        }
    }
    static String excerpt(String page,boolean ir)throws Exception{
        if(page.length()>150000)page=page.substring(0,150000);
        String plain=page.replaceAll("(?is)<(script|style|noscript)\\b[^>]*>.*?</\\1>"," ")
            .replaceAll("<[^>]{1,512}>"," ").replaceAll("\\s+"," ").trim();
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(ir?"(?i)NEC_(?:BITS|HEADER|UNIT)|IR Emitter":"(?i)gyro|MPU6886|BMI270|IMU sensor").matcher(plain);
        if(!m.find())throw new IOException();
        return plain.substring(Math.max(0,m.start()-120),Math.min(plain.length(),m.start()+1050));
    }
    static JSONObject reference(boolean ir)throws Exception{
        for(String url:new String[]{ir?NEC:SENSOR,BOARD}){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            try{
                String data=fetch(url);
                return new JSONObject().put("url",url).put("time",System.currentTimeMillis())
                    .put("revision",new Archive().digest(data)).put("scope",ir?"NEC":"M5StickC Plus2")
                    .put("use","Только справка. Не импортировать код.").put("extract",excerpt(data,ir));
            }catch(Exception ignored){}
        }
        throw new Problem("Справочник недоступен. Проверь интернет. Ссылки не подставлялись.");
    }
}
