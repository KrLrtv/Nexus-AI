package app.nexus.mobile;
import java.io.*;
import java.util.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import static app.nexus.mobile.Protocol.Problem;

final class FlashArchive {
 static final int SIZE=8388608, HEADER=32, TOTAL=HEADER+SIZE+16+32+16;
 static byte[] hash(byte[] b)throws Exception{return MessageDigest.getInstance("SHA-256").digest(b);}
 static Cipher cipher(int mode,byte[] h,char[] pass)throws Exception{
    if(h.length!=HEADER||h[0]!='N'||h[1]!='X'||h[2]!='F'||h[3]!=1)throw new Problem("Неверный формат NXF.");
    PBEKeySpec p=new PBEKeySpec(pass,Arrays.copyOfRange(h,4,20),310000,256);
    try {
      SecretKeySpec k=new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(p).getEncoded(),"AES");
      Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
      c.init(mode,k,new GCMParameterSpec(128,h,20,12));c.updateAAD(h);return c;
    }finally{p.clearPassword();}
 }
 static void write(OutputStream out,char[] pass,byte[] id,byte[] image)throws Exception{
    if(image.length!=SIZE||id.length!=16||pass.length<12)throw new Problem("Нужны полная копия и пароль от 12 символов.");
    byte[] h=new byte[HEADER];new SecureRandom().nextBytes(h);
    h[0]='N';h[1]='X';h[2]='F';h[3]=1;
    Cipher c=cipher(Cipher.ENCRYPT_MODE,h,pass);
    byte[] v=Arrays.copyOf(image,SIZE+48);
    try{
       System.arraycopy(id,0,v,SIZE,16);System.arraycopy(hash(image),0,v,SIZE+16,32);
       byte[] body=c.doFinal(v);out.write(h);out.write(body);out.flush();
    }finally{Arrays.fill(v,(byte)0);}
 }
 static byte[] read(InputStream src,char[] pass,byte[] id)throws Exception{
    DataInputStream in=new DataInputStream(src);byte[] h=new byte[HEADER];in.readFully(h);
    byte[] body=new byte[TOTAL-HEADER];in.readFully(body);if(in.read()!=-1)throw new Problem("Лишние данные в копии.");
    byte[] v=cipher(Cipher.DECRYPT_MODE,h,pass).doFinal(body);
    try{
       if(v.length!=SIZE+48||id!=null&&!MessageDigest.isEqual(id,Arrays.copyOfRange(v,SIZE,SIZE+16)))throw new Problem("Копия другого стика.");
       byte[] image=Arrays.copyOf(v,SIZE);
       if(!MessageDigest.isEqual(hash(image),Arrays.copyOfRange(v,SIZE+16,v.length)))throw new Problem("Повреждение данных.");
       return image;
    }finally{Arrays.fill(v,(byte)0);}
 }
}
