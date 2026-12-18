package app.nexus.mobile;

import java.io.*;
import java.util.*;
import java.nio.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static app.nexus.mobile.Protocol.*;

/** ESP32 ROM transport. The backup reader runs in RAM. No blind write retries. */
final class EspRom implements Restore.Flash {
    interface Serial {
        void pins(int bits)throws Exception;
        void sendBytes(byte[] data)throws Exception;
        int receive(byte[] buffer,int timeout);
        void pause(int millis);
    }
    private final Serial port;
    private final byte[] pending=new byte[512];
    private int pos,len,operation,block=-1;
    private final java.util.function.LongSupplier clock;
    EspRom(Serial port){this(port,System::nanoTime);}
    EspRom(Serial port,java.util.function.LongSupplier clock){this.port=port;this.clock=clock;}
    static byte[] words(int... values){
        ByteBuffer b=ByteBuffer.allocate(values.length*4).order(ByteOrder.LITTLE_ENDIAN);
        for(int w:values)b.putInt(w);
        return b.array();
    }
    static void slip(ByteArrayOutputStream out,byte[] buf){
        for(byte v:buf){
            if(v==(byte)0xc0){out.write(0xdb);out.write(0xdc);}
            else if(v==(byte)0xdb){out.write(0xdb);out.write(0xdd);}
            else out.write(v);
        }
    }
    private int next(long deadline)throws Exception{
        while(pos>=len){
            if(clock.getAsLong()-deadline>=0)throw new UsbProbe.Timeout(operation,block);
            pos=0;len=port.receive(pending,160);
            if(len<=0)port.pause(3);
        }
        return pending[pos++]&255;
    }
    private byte[] receive(int opcode,long end)throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        boolean inside=false;
        for(;;){
            int b=next(end);
            if(b==0xc0){
                if(inside&&buf.size()>0){
                    byte[] r=buf.toByteArray();buf.reset();
                    if(r.length<12||r[0]!=1||(r[1]&255)!=opcode)continue;
                    if(((r[2]&255)|((r[3]&255)<<8))!=r.length-8)throw new Problem("Нарушена длина ответа ESP32.");
                    if(r[r.length-4]!=0||r[r.length-3]!=0)throw new Problem(String.format(Locale.ROOT,
                        "ESP32 отклонил операцию 0x%02X, код 0x%02X.",opcode,r[r.length-3]&255));
                    return r;
                }
                inside=true;continue;
            }
            if(!inside)continue;
            if(b==0xdb){
                b=next(end);
                if(b==0xdc)b=0xc0;
                else if(b==0xdd)b=0xdb;
                else throw new Problem("Повреждён ответ USB.");
            }
            if(buf.size()>4096)throw new Problem("Слишком длинный ответ USB.");
            buf.write(b);
        }
    }
    private byte[] command(int op,byte[] payload,int checksum,int ms)throws Exception{
        operation=op;
        block=op==3?ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).getInt(4):-1;
        byte[] head=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).put((byte)0).put((byte)op)
            .putShort((short)payload.length).putInt(checksum).array();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(0xc0);slip(out,head);slip(out,payload);out.write(0xc0);
        port.sendBytes(out.toByteArray());
        return receive(op,clock.getAsLong()+ms*1000000L);
    }
    void start()throws Exception{
        boolean synced=false;byte[] sync=new byte[36];Arrays.fill(sync,(byte)0x55);
        sync[0]=7;sync[1]=7;sync[2]=0x12;sync[3]=0x20;
        for(int attempt=0;attempt<3&&!synced;attempt++){
            port.pins(0);port.pause(40);port.pins(2);port.pause(120);
            port.pins(1);port.pause(attempt==1?350:90);port.pins(0);port.pause(85);
            pos=len=0;
            for(int i=0;i<12&&port.receive(pending,40)>0;i++){}
            for(int i=0;i<4&&!synced;i++){
                try{command(8,sync,0,550);synced=true;}
                catch(UsbProbe.Timeout retry){pos=len=0;}
            }
        }
        if(!synced)throw new UsbProbe.Timeout(8,-1);
        // The ROM sends multiple SYNC replies. Drain pending packets before READ_REG.
        pos=len=0;
        for(int i=0;i<16&&port.receive(pending,40)>0;i++){}
        if(reg(0x40001000)!=0x00f01d83)
            throw new Problem("Подключён другой тип чипа. Запись запрещена.");
        int fuses=reg(0x3ff5a000),pkg=reg(0x3ff5a00c),flags=reg(0x3ff5a018);
        if((((pkg>>>9)&7)|(((pkg>>>2)&1)<<3))!=6)
            throw new Problem("Нужен M5StickC Plus2 с чипом ESP32-PICO-V3-02.");
        if((fuses&(0x7f<<20))!=0||(flags&0x1b0)!=0)
            throw new Problem("Загрузка или запись защищена. Операция отменена.");
        command(13,words(0,0),0,2500);
        command(11,words(0,8388608,65536,4096,256,65535),0,2500);
    }
    private int reg(int addr)throws Exception{
        byte[] r=command(10,words(addr),0,1800);
        return ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN).getInt(4);
    }
    public String digest(int address,int size)throws Exception{
        byte[] packet=command(19,words(address,size,0,0),0,16000);
        if(packet.length!=44)throw new Problem("ROM не вернул контрольную сумму ESP32.");
        String md5=new String(packet,8,32,US_ASCII).toLowerCase(Locale.ROOT);
        if(!md5.matches("[0-9a-f]{32}"))throw new Problem("Ошибка чтения контрольной суммы ESP32.");
        return md5;
    }
    public void begin(int address,int size)throws Exception{command(2,words(size,size/1024,1024,address),0,45000);}
    public void block(byte[] src,int off)throws Exception{
        byte[] body=Arrays.copyOf(words(1024,off/1024,0,0),1040);int sum=0xef;
        System.arraycopy(src,off,body,16,1024);
        for(int i=16;i<body.length;i++)sum^=body[i]&255;
        command(3,body,sum,5000);
    }
    byte[] identity()throws Exception{
        return Arrays.copyOf(FlashArchive.hash(words(reg(0x3ff5a004),reg(0x3ff5a008))),16);
    }
    byte[] backup(byte[] code,Restore.Progress log)throws Exception{
        if(code.length!=128||!Restore.hex(FlashArchive.hash(code)).equals("415b3eb2605c092815dd036dca779c12341619400d023b45dc1d65a3e18ac876"))
            throw new Problem("Повреждён модуль чтения.");
        String[] sums=new String[32];
        for(int i=0;i<32;i++){
            log.show("Проверка памяти · "+(i+1)+"/32");
            sums[i]=digest(i*262144,262144);
        }
        log.show("Запуск модуля чтения в ОЗУ…");
        command(5,words(128,1,128,0x40090000),0,2500);
        byte[] body=Arrays.copyOf(words(128,0,0,0),144);int sum=0xef;
        System.arraycopy(code,0,body,16,128);
        for(int i=16;i<body.length;i++)sum^=body[i]&255;
        command(7,body,sum,2500);
        command(6,words(0,0x40090014),0,3000);
        byte[] image=new byte[FlashArchive.SIZE];
        for(int n=0;n<2048;n++){
           if(n%16==0)log.show("Копирование · "+(n*100/2048)+"% · не отключай USB");
           operation=82;block=n;
           port.sendBytes(new byte[]{82});
           long end=clock.getAsLong()+4000000000L;
           if(next(end)!=78||next(end)!=(n&255)||next(end)!=(n>>8))throw new Problem("Нарушена последовательность блоков.");
           for(int i=0;i<4096;i++)image[n*4096+i]=(byte)next(end);
           if(n%64==63&&!sums[n/64].equals(Restore.md5(Arrays.copyOfRange(image,n/64*262144,(n/64+1)*262144))))
               throw new Problem("Ошибка чтения блока "+(n/64+1)+". Копия отклонена.");
        }
        return image;
    }
    void reset()throws Exception{port.pins(2);port.pause(130);port.pins(0);port.pause(100);}
}
