package app.nexus.mobile;

import java.io.*;
import java.util.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.*;

/** HTTP subset spoken by the existing firmware. One request per connection. */
final class Gateway implements Closeable {
    private final ServerSocket server;
    private final Legacy device;
    private final Set<Socket> clients=Collections.newSetFromMap(new ConcurrentHashMap<Socket,Boolean>());
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(4,4,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(4));
    private final AtomicBoolean capture=new AtomicBoolean();
    private final boolean test;
    private volatile boolean closed;
    Gateway(Legacy device,boolean loopbackTest)throws IOException{
        this.device=device;test=loopbackTest;
        server=new ServerSocket();server.setReuseAddress(true);
        server.bind(new InetSocketAddress(InetAddress.getByName(test?"127.0.0.1":"0.0.0.0"),test?0:8765),8);
        new Thread(this::accept,"NEXUS-2.0").start();
    }
    int port(){return server.getLocalPort();}
    private void accept(){
        while(!closed){
            try{
                Socket c=server.accept();
                if(closed||!test&&!Protocol.privateIP(c.getInetAddress().getHostAddress())){drop(c);continue;}
                clients.add(c);
                try{workers.execute(()->serve(c));}catch(RejectedExecutionException full){drop(c);}
            }catch(IOException e){if(!closed)close();}
        }
    }
    boolean running(){return !closed;}
    private void drop(Socket s){clients.remove(s);try{s.close();}catch(IOException ignored){}}
    @Override public void close(){
        closed=true;device.suspend();
        try{server.close();}catch(Exception ignored){}
        for(Socket s:clients)drop(s);workers.shutdownNow();
    }
    private void serve(Socket s){
        try{
            s.setSoTimeout(3500);
            Legacy.Result result;
            try{result=parse(new BufferedInputStream(s.getInputStream(),4096),s.getInetAddress().getHostAddress());}
            catch(IOException|JSONException|IllegalArgumentException ex){result=new Legacy.Result(400);}
            catch(Exception e){result=new Legacy.Result(500);}
            OutputStream out=s.getOutputStream();
            String reason=result.code==200?"OK":result.code==202?"Accepted":"Rejected";
            String head="HTTP/1.1 "+result.code+" "+reason+"\r\nConnection: close\r\nContent-Length: "+result.data.length+
                "\r\nContent-Type: "+(result.binary?"application/octet-stream":"application/json; charset=utf-8")+
                "\r\nCache-Control: no-store\r\n\r\n";
            out.write(head.getBytes(US_ASCII));out.write(result.data);out.flush();
        }catch(IOException ignored){}finally{drop(s);}
    }
    private static String line(InputStream in,int max,long end)throws IOException{
        StringBuilder text=new StringBuilder();
        while(text.length()<=max&&System.nanoTime()<end){
            int c=in.read();
            if(c=='\r'&&in.read()=='\n')return text.toString();
            if(c<32||c>126)throw new IOException("syntax");
            text.append((char)c);
        }
        throw new IOException("line size or timeout");
    }
    private static byte[] body(InputStream in,Map<String,String> headers,int max,long end)throws IOException{
        String te=headers.get("transfer-encoding"),length=headers.get("content-length");
        DataInputStream stream=new DataInputStream(in);
        if(te==null){
            if(length==null||!length.matches("[0-9]{1,7}")||Integer.parseInt(length)>max)throw new IOException("length");
            byte[] bytes=new byte[Integer.parseInt(length)];stream.readFully(bytes);return bytes;
        }
        if(length!=null||!"chunked".equalsIgnoreCase(te))throw new IOException("encoding");
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] chunk=new byte[8192];
        for(int i=0;i<10000;i++){
            String raw=line(in,7,end);
            if(!raw.matches("[0-9a-fA-F]{1,6}"))throw new IOException("chunk");
            int n=Integer.parseInt(raw,16);
            if(n>max-data.size()||n>chunk.length)throw new IOException("size");
            if(n>0){stream.readFully(chunk,0,n);data.write(chunk,0,n);}
            if(!line(in,0,end).isEmpty())throw new IOException("terminator");
            if(n==0)return data.toByteArray();
        }
        throw new IOException("too many chunks");
    }
    private Legacy.Result parse(InputStream in,String ip)throws Exception{
        long deadline=System.nanoTime()+5000000000L;
        String[] parts=line(in,150,deadline).split(" ");
        if(parts.length!=3||!parts[2].matches("HTTP/1\\.[01]"))return new Legacy.Result(400);
        String method=parts[0],path=parts[1];HashMap<String,String> headers=new HashMap<>();
        int count=0;
        for(;;){
            String h=line(in,1024,deadline);
            if(h.isEmpty())break;
            int k=h.indexOf(':');count+=h.length();
            if(k<1||count>8192||headers.size()>32)throw new IOException("headers");
            String name=h.substring(0,k).toLowerCase(Locale.ROOT);
            if(!name.matches("[a-z0-9-]+")||headers.put(name,h.substring(k+1).trim())!=null)throw new IOException("duplicate");
        }
        String hash=Legacy.fingerprint(headers.get("x-device-token"));
        if(method.equals("GET")&&path.equals("/status"))return device.status(ip,hash);
        int session=device.epoch();
        if(!device.permitted(ip,hash))return new Legacy.Result(401);
        if(method.equals("GET")&&path.matches("/tts/pcm\\?seq=[0-9]{1,10}"))
            return device.speak(Long.parseLong(path.substring(path.indexOf('=')+1)));
        if(!method.equals("POST"))return new Legacy.Result(404);
        if(path.equals("/voice/ptt-stream")||path.equals("/voice/pcm-stream")||path.equals("/voice")){
            if(!capture.compareAndSet(false,true))return new Legacy.Result(409);
            device.recording=true;
            try{
                byte[] payload=body(in,headers,3860000,System.nanoTime()+131000000000L);
                if(closed||!device.permitted(ip,hash))return new Legacy.Result(401);
                return device.audio(path,payload,session);
            }finally{device.recording=false;capture.set(false);}
        }
        if(!path.matches("/event|/device/settings"))return new Legacy.Result(404);
        JSONObject request=new JSONObject(new String(body(in,headers,4096,deadline),UTF_8));
        if(closed||session!=device.epoch())return new Legacy.Result(401);
        return device.message(path,request);
    }
}
