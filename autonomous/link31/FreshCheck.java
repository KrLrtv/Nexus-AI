package app.nexus.mobile;

import static app.nexus.mobile.Restore.*;
import static app.nexus.mobile.Protocol.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

import static app.nexus.mobile.Restore.Mode.*;
public class FreshCheck implements Restore.Flash {
 byte[] mem=new byte[8388608]; int pos,limit,writes,drop=-1; boolean corrupt;
 public String digest(int a,int n)throws Exception{ok(a>=0&&a+n<=mem.length);return Restore.md5(Arrays.copyOfRange(mem,a,a+n));}
 public void begin(int a,int n){ok((a|n)%4096==0);pos=a;limit=a+n;Arrays.fill(mem,pos,limit,(byte)-1);}
 public void block(byte[] s,int o)throws Exception{
    if(writes==drop)throw new java.io.IOException();
    ok(pos+1024<=limit);System.arraycopy(s,o,mem,pos,1024);if(corrupt)mem[pos]^=1;pos+=1024;writes++;
 }
 static void ok(boolean b){if(!b)throw new AssertionError();}
 interface Action{void run()throws Exception;}
 static void deny(Action a)throws Exception{try{a.run();throw new AssertionError();}catch(Protocol.Problem expected){}}
 public static void main(String[] args)throws Exception{new FreshCheck().run(Path.of(args[0]));}
 void run(Path p)throws Exception{
   SerialCheck.test(p);Restore.Assets assets=n->Files.readAllBytes(p.resolve(n));
   Restore r=new Restore(this,assets,t->{});
   deny(()->new Restore(this,n->{byte[] b=assets.read(n);b[0]^=1;return b;},t->{}));
   Arrays.fill(mem,(byte)-1);ok(r.check()==CLEAN);deny(()->r.install(null));deny(()->r.install(RESUME));
   for(int a:new int[]{0,4096,32768,36864,57344,65536,0x310000,0x400000,0x7fffff}){
     mem[a]=42;deny(()->r.install(CLEAN));mem[a]=-1;
   }
   ok(writes==0);corrupt=true;deny(()->r.install(CLEAN));deny(r::check);corrupt=false;
   int n=r.images[0].length/1024;
   for(int d:new int[]{1,n,n+11,2*n+1,2*n+5,2*n+13}){
     Arrays.fill(mem,(byte)-1);drop=d;writes=0;
     try{r.install(CLEAN);throw new AssertionError();}catch(java.io.IOException expected){}
     ok(r.check()==RESUME);drop=-1;r.install(RESUME);mem[36864]=0;
     ok(r.check()==INSTALLED&&mem[0x400000]==(byte)233&&mem[0xe000]==1);deny(()->r.install(CLEAN));
   }
   System.out.println("PASS clean install, 9 occupied regions, altered asset, corruption, 6 disconnects + recovery, NVS");
 }
}
/** Fake CH9102/ROM, no physical USB calls. Exercises full images and read-back, including SLIP fragmentation. */
class SerialCheck {
    static final int MAIN=65536,BOOT=4096,OTA=57344,TABLE=32768,S=4096;
    static byte[] blank(int n){byte[] b=new byte[n];Arrays.fill(b,(byte)-1);return b;}
    static Path folder;
    static int checks;
    static void ok(boolean v){checks++;if(!v)throw new AssertionError("restore check "+checks);}
    static byte[] asset(String n)throws IOException{return Files.readAllBytes(folder.resolve(n));}
    static class Fake implements EspRom.Serial{
        final byte[] mem=blank(8388608);
        List<Integer> writes=new ArrayList<>();
        byte[] response=new byte[0];
        int cursor,pos,base,seq,stopAt=-1,stopSector=MAIN;
        boolean broken=false,wrongChip=false,encrypted=false,locked=false,wrongPackage=false,fixture=false;
        int page,fail=-1;boolean running;
        Fake(){}
        byte[] bytes(int offset,int size){return Arrays.copyOfRange(mem,offset,offset+size);}
        String digest(int address,int size)throws Exception{
            return md5(bytes(address,size));
        }
        public void pins(int bits){}
        public void pause(int millis){}
        public int receive(byte[] b,int timeout){
            int n=Math.min(3,response.length-cursor);
            if(n<=0)return -1;
            System.arraycopy(response,cursor,b,0,n);cursor+=n;return n;
        }
        public void sendBytes(byte[] b)throws Exception{
            if(running){
                ok(b.length==1&&b[0]==82&&page<2048);
                response=new byte[4099];cursor=0;response[0]=78;response[1]=(byte)page;response[2]=(byte)(page>>8);
                System.arraycopy(mem,page*4096,response,3,4096);if(page++==fail)response[43]^=1;return;
            }
            if(b[0]!=-64||b[b.length-1]!=-64)throw new AssertionError("SLIP");
            ByteArrayOutputStream raw=new ByteArrayOutputStream();
            for(int i=1;i<b.length-1;i++){
                int x=b[i]&255;
                if(x==0xc0)throw new AssertionError("invalid slip");
                if(x==0xdb){x=b[++i]&255;if(x==0xdc)x=0xc0;else if(x==0xdd)x=0xdb;else throw new AssertionError("escape");}
                raw.write(x);
            }
            ByteBuffer p=ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
            if(p.get()!=0)throw new AssertionError();int op=p.get()&255;
            if(p.getShort()!=p.limit()-8)throw new AssertionError("request length");
            int sum=p.getInt(),v=0;byte[] extra=new byte[0];
            switch(op){
                case 5:ok(p.getInt()==128&&p.getInt()==1&&p.getInt()==128&&p.getInt()==0x40090000);break;
                case 7:{
                    ok(p.getInt()==128&&p.getInt()==0&&p.getLong()==0);
                    byte[] helper=asset("read.bin");int x=239;
                    for(byte c:helper){ok(p.get()==c);x^=c&255;}ok(x==sum);break;
                }
                case 6:ok(p.getInt()==0&&p.getInt()==0x40090014);running=true;break;
                case 8:ok(p.getInt()==0x20120707);break;
                case 10:
                    switch(p.getInt()){
                        case 0x3ff5a004:v=911;break;case 0x3ff5a008:v=123;break;case 0x40001000:v=wrongChip?0:0xf01d83;break;
                        case 0x3ff5a000:v=encrypted?1<<20:0;break;
                        case 0x3ff5a00c:v=(wrongPackage?5:6)<<9;break;
                        case 0x3ff5a018:v=locked?0x10:0;break;
                        default:throw new AssertionError("register");
                    }
                    break;
                case 13:ok(p.remaining()==8);break;
                case 11:ok(p.getInt()==0&&p.getInt()==8388608);break;
                case 19:extra=digest(p.getInt(),p.getInt()).getBytes(US_ASCII);break;
                case 2:
                    int n=p.getInt();ok(n%4096==0&&p.getInt()==n/1024&&p.getInt()==1024);
                    pos=base=p.getInt();seq=0;writes.add(base);
                    ok(base==0x400000&&base+n<=0x5f0000||base==MAIN&&base+n<=0x310000||base==TABLE&&n==S||base==BOOT&&n==7*S||base==OTA&&n==2*S);
                    Arrays.fill(mem,pos,pos+n,(byte)255);break;
                case 3:
                    if(p.getInt()!=1024||p.getInt()!=seq++||p.getLong()!=0||p.remaining()!=1024)throw new AssertionError("sequence");
                    if(stopSector==base&&stopAt==seq-1)throw new Problem("interrupted");
                    int xor=0xef;
                    while(p.hasRemaining()){byte x=p.get();mem[pos++]=x;xor^=x&255;}
                    if(sum!=xor)throw new AssertionError("XOR");
                    if(broken&&base==MAIN)mem[pos-1]^=1;break;
                default:throw new AssertionError("opcode "+op);
            }
            ByteBuffer buf=ByteBuffer.allocate(12+extra.length).order(ByteOrder.LITTLE_ENDIAN);
            buf.put((byte)1).put((byte)op).putShort((short)(4+extra.length)).putInt(v).put(extra).putInt(0);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            for(int i=0;i<(op==8?8:1);i++){out.write(192);EspRom.slip(out,buf.array());out.write(192);}
            response=out.toByteArray();cursor=0;
        }

        Mode inspect()throws Exception{
            EspRom rom=new EspRom(this);rom.start();
            Restore r=new Restore(rom,SerialCheck::asset,s->{});
            Mode result=r.check();rom.reset();return result;
        }
        void install(Mode m)throws Exception{
            EspRom rom=new EspRom(this);rom.start();
            Restore r=new Restore(rom,SerialCheck::asset,s->{});
            r.install(m);rom.reset();
        }
        void reject()throws Exception{
            try{inspect();}catch(Problem e){ok(writes.isEmpty());return;}
            throw new AssertionError("unknown device admitted");
        }
        void refuse(Mode mode)throws Exception{
            try{install(mode);}catch(Problem e){return;}
            throw new AssertionError("unsafe flash");
        }
    }
    static class Setup implements EspRom.Serial{
        byte[] response;int at,sends;
        public void pins(int bits){throw new AssertionError("reset");}
        public void pause(int millis){}
        public int receive(byte[] b,int timeout){
            int n=Math.min(3,response.length-at);if(n==0)throw new AssertionError("unexpected poll");
            System.arraycopy(response,at,b,0,n);at+=n;return n;
        }
        public void sendBytes(byte[] b)throws Exception{
            String s=new String(b,StandardCharsets.UTF_8);at=0;
            if(++sends==1){
                ok(s.equals("\nN2?\n"));
                response="N2 READY OTHER\nN2 READY PLUS2 3.1.0\r\n".getBytes(US_ASCII);
            }else{
                ok(s.startsWith("N2SET ")&&s.endsWith("\n"));
                JSONObject j=new JSONObject(s.substring(6));
                ok(j.getString("ble").equals("0123456789abcdef0123456789abcdef"));
                ok(j.getString("ssid").equals("Сеть \"1\"")&&j.getString("pass").equals("test\\wifi"));
                response="N2 SAVED\r\n".getBytes(US_ASCII);
            }
        }
    }
    static void rejects(byte[] file,char[] password,byte[] id)throws Exception{
        try{FlashArchive.read(new ByteArrayInputStream(file),password,id);throw new AssertionError();}
        catch(java.security.GeneralSecurityException|IOException correct){checks++;}
    }
    static void archive()throws Exception{
        Fake f=new Fake();new Random(73).nextBytes(f.mem);EspRom rom=new EspRom(f);rom.start();
        byte[] code=asset("read.bin"),id=rom.identity(),raw=rom.backup(code,t->{});
        ok(f.page==2048&&f.writes.isEmpty()&&Arrays.equals(f.mem,raw));
        ByteArrayOutputStream out=new ByteArrayOutputStream();char[] pass="test-1234-example".toCharArray();
        FlashArchive.write(out,pass,id,raw);
        byte[] file=out.toByteArray();ok(file.length==FlashArchive.TOTAL);
        byte[] restored=FlashArchive.read(new ByteArrayInputStream(file),pass,id);
        ok(Arrays.equals(f.mem,restored));
        ok(Rehearsal.run(restored,SerialCheck::asset).equals("не распознана"));
        ok(Arrays.equals(f.mem,restored));
        System.arraycopy(asset("layout.bin"),0,restored,32768,4096);
        ok(Rehearsal.run(restored,SerialCheck::asset).equals("A/B 2.1–3.1"));
        System.out.println("PASS virtual 310 install and full sector restore x2");
        rejects(file,"wrong-password".toCharArray(),id);rejects(file,pass,new byte[16]);
        file[1234]^=1;rejects(file,pass,id);file[1234]^=1;
        rejects(Arrays.copyOf(file,file.length-1),pass,id);
        rejects(Arrays.copyOf(file,file.length+1),pass,id);
        Fake bad=new Fake();bad.fail=48;EspRom r=new EspRom(bad);r.start();
        try{r.backup(code,t->{});throw new AssertionError();}catch(Problem correct){ok(bad.page==64&&bad.writes.isEmpty());}
        System.out.println("PASS RAM reader protocol, 2048 pages, read corruption, archive roundtrip + 5 rejections");
    }
    static void test(Path path)throws Exception{
        folder=path;archive();
        Fake f=new Fake();ok(f.inspect()==Mode.CLEAN);f.install(Mode.CLEAN);
        ok(f.inspect()==Mode.INSTALLED&&f.writes.equals(Arrays.asList(MAIN,0x400000,TABLE,OTA,BOOT)));
        f=new Fake();f.wrongChip=true;f.reject();f.wrongChip=false;f.locked=true;f.reject();
        f.locked=false;f.encrypted=true;f.reject();f.encrypted=false;f.wrongPackage=true;f.reject();
        UsbSetup.send(new Setup(),"\u0421\u0435\u0442\u044c \"1\"","test\\wifi","0123456789abcdef0123456789abcdef");
        System.out.println("PASS serial ROM + provisioning, "+checks+" checks");
    }
}
