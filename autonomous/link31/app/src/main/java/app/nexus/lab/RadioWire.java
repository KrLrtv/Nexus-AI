package app.nexus.lab;

import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.*;
import java.security.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static app.nexus.lab.Protocol.Problem;

/** One authenticated challenge per transfer. All frames fit the minimum ATT payload. */
final class RadioWire {
    static final UUID SERVICE=id(0), HELLO=id(1), TX=id(2), RX=id(3);
    static UUID id(int n){return UUID.fromString("d978120"+n+"-23c1-4f15-9b05-30504e455855");}
    static byte[] readGyro(){return new byte[]{1,0,0,0,0,0,0,0};}
    static byte[] infrared(String code)throws Exception{
        if(code.matches("JVC [a-fA-F0-9]{2} [a-fA-F0-9]{2}")){
            String[] args=code.split(" ");
            return new byte[]{4,(byte)Integer.parseInt(args[1],16),(byte)Integer.parseInt(args[2],16),0,0,0,0,0};
        }
        if(code.matches("PULSE ([0-9A-Fa-f]{2}){1,4}")){
            int[] p=Upgrade.profile(new org.json.JSONArray(Pulse.SPEC));
            if(code.length()!=6+p[0]/4)throw new Problem("Проверь число байт профиля.");
            byte[] out=new byte[8];out[0]=5;String tag=Upgrade.tag(p);
            for(int i=0;i<p[0]/8;i++)out[1+i]=(byte)Integer.parseInt(code.substring(6+i*2,8+i*2),16);
            for(int i=0;i<3;i++)out[5+i]=(byte)Integer.parseInt(tag.substring(i*2,i*2+2),16);
            return out;
        }
        if(!code.matches("(NEC|SAMSUNG) [a-fA-F0-9]{4} [a-fA-F0-9]{2}"))
            throw new Problem("Нужны протокол, два байта адреса в порядке передачи и байт команды, например NEC 00FF 02.");
        String[] parts=code.split(" ");
        int a=Integer.parseInt(parts[1],16),cmd=Integer.parseInt(parts[2],16);
        return new byte[]{(byte)(parts[0].equals("NEC")?2:3),(byte)(a>>8),(byte)a,(byte)cmd,(byte)~cmd,0,0,0};
    }
    private final Mac mac;
    private final byte[] nonce;
    private byte[] request;
    private byte[] tag(int domain,byte[] body){
        mac.update((byte)domain);mac.update(nonce);
        if(body!=null)mac.update(body,0,8);
        return mac.doFinal();
    }
    RadioWire(String key,byte[] hello)throws Exception{
        if(key==null||!key.matches("[0-9a-f]{32}")||hello==null||hello.length!=20)throw new Problem("Повтори привязку через USB.");
        nonce=Arrays.copyOf(hello,12);
        mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key.getBytes(US_ASCII),"HmacSHA256"));
        if(!MessageDigest.isEqual(Arrays.copyOfRange(hello,12,20),Arrays.copyOf(tag(1,null),8)))
            throw new Problem("Чужой стик или сменился ключ. Команда не отправлена.");
    }
    byte[] send(byte[] op)throws Exception{
        if(request!=null||op.length!=8||op[0]<1||(op[0]>5&&op[0]!=7))throw new Problem("Повтор запрещён.");
        request=op.clone();byte[] frame=Arrays.copyOf(request,20);
        System.arraycopy(tag(2,request),0,frame,8,12);return frame;
    }
    boolean consumed;
    byte[] receive(byte[] b)throws Exception{
        if(consumed||request==null)throw new Problem("Нет ожидающего запроса.");
        consumed=true;
        if(b==null||b.length!=20||!MessageDigest.isEqual(Arrays.copyOfRange(b,8,20),Arrays.copyOf(tag(4,b),12)))
            throw new Problem("Нет подтверждения от стика. Проверь устройство. Повтор отключён.");
        byte[] data=tag(3,request);
        for(int i=0;i<8;i++)data[i]^=b[i];
        if(request[0]==1?data[0]!=1&&data[0]!=4:request[0]==7?data[0]!=7:data[0]!=2)
            throw new Problem("Стик не подтвердил действие. Проверь кнопки и питание.");
        return Arrays.copyOf(data,8);
    }
    static double[] sample(byte[] data)throws Problem{
        if(data.length!=8||data[0]!=1)throw new Problem("Нет свежего замера.");
        ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        return new double[]{b.getShort(2)/10.,b.getShort(4)/10.,b.getShort(6)/10.};
    }
}
