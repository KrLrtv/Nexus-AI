package app.nexus.mobile;

import java.io.ByteArrayOutputStream;
import java.nio.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Stand-ins for storage only. These classes never go into the Android source set. */
class Restore {
    interface Flash {
        String digest(int address,int size)throws Exception;
        void begin(int address,int size)throws Exception;
        void block(byte[] src,int off)throws Exception;
    }
    interface Progress {void show(String text);}
    static String hex(byte[] data){throw new AssertionError();}
    static String md5(byte[] data){throw new AssertionError();}
}
class FlashArchive {
    static final int SIZE=8388608;
    static byte[] hash(byte[] bytes){throw new AssertionError();}
}

public final class RomCheck implements EspRom.Serial {
    static final String HASH="0123456789abcdef0123456789abcdef";
    long nanos;
    int missing,sectorWrites,dataWrites,starts;
    boolean protect;
    ArrayDeque<Byte> queue=new ArrayDeque<>();
    EspRom rom=new EspRom(this,()->nanos);
    public void pins(int bits){}
    public void pause(int millis){nanos+=millis*1000000L;}
    public int receive(byte[] b,int timeout){
        if(queue.isEmpty()){pause(timeout);return -1;}
        int n=Math.min(3,queue.size());
        for(int i=0;i<n;i++)b[i]=queue.remove();
        return n;
    }
    void reply(int op,int value,byte[] content){
        byte[] raw=ByteBuffer.allocate(12+content.length).order(ByteOrder.LITTLE_ENDIAN)
            .put((byte)1).put((byte)op).putShort((short)(4+content.length)).putInt(value).put(content).array();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(192);EspRom.slip(out,raw);out.write(192);
        for(byte v:out.toByteArray())queue.add(v);
    }
    public void sendBytes(byte[] b){
        int op=b[2]&255,val=0;
        if(op==8)starts++;
        if(op==2)sectorWrites++;
        if(op==3)dataWrites++;
        if(op==missing)return;
        switch(op){
            case 8:for(int n=0;n<8;n++)reply(op,0,new byte[0]);return;
            case 10:
                switch(ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt(9)){
                    case 0x40001000:val=0x00f01d83;break;
                    case 0x3ff5a000:val=protect?1<<20:0;break;
                    case 0x3ff5a00c:val=6<<9;break;
                    case 0x3ff5a018:break;
                    default:throw new AssertionError("Bad register request");
                }
                break;
            case 19:reply(op,0,HASH.getBytes(US_ASCII));return;
            case 13:case 11:case 2:case 3:break;
            default:throw new AssertionError("Unexpected command");
        }
        reply(op,val,new byte[0]);
    }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        for(int lost:new int[]{8,10,13,11,19}){
            List<RomCheck> sessions=new ArrayList<>();
            String result=UsbProbe.check(speed->{
                RomCheck t=new RomCheck();sessions.add(t);
                if(speed==115200)t.missing=lost;
                t.rom.start();
                return t.rom.digest(65536,4096);
            });
            ok(sessions.size()==2&&result.equals(HASH));
            for(RomCheck t:sessions)ok(t.dataWrites==0&&t.sectorWrites==0);
        }
        RomCheck locked=new RomCheck();locked.protect=true;
        try{
            UsbProbe.check(rate->{locked.rom.start();return true;});
            throw new AssertionError();
        }catch(Protocol.Problem expected){ok(locked.starts==1&&locked.sectorWrites==0);}
        for(int lost:new int[]{2,3}){
            RomCheck t=new RomCheck();t.missing=lost;t.rom.start();
            try{
                t.rom.begin(65536,4096);
                t.rom.block(new byte[4096],0);
                throw new AssertionError();
            }catch(UsbProbe.Timeout timeout){
                ok(t.starts==1&&t.sectorWrites==1&&t.dataWrites==(lost==2?0:1));
                ok(timeout.getMessage().contains(lost==2?"USB 02":"USB 03"));
            }
        }
        System.out.println("PASS fragmented frames, five lost read responses, locked chip, two lost write acknowledgements");
    }
}