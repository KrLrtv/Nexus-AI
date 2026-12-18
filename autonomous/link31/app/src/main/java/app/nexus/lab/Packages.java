package app.nexus.lab;

import java.util.*;
import java.nio.*;
import java.security.*;
import java.security.spec.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static app.nexus.lab.Protocol.Problem;

final class Packages {
    static final String SIGNER="302ae1859ce92dd3a8a8f6685df43ee4d04f1ba087f14664051db954d9b76e45";
    static final int MAX_NXO=144+0x1f0000,MAX_APK=16777216;
    static String sha(byte[] b)throws Exception{
        StringBuilder out=new StringBuilder();for(byte v:MessageDigest.getInstance("SHA-256").digest(b))out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();
    }
    static void apk(String name,String signer,String installed,long current,long next)throws Problem{
        if(!"app.nexus.lab".equals(name)||!SIGNER.equals(installed)||!SIGNER.equals(signer))
            throw new Problem("Пакет или подпись отличаются от NEXUS.");
        if(next==31&&current!=30)throw new Problem("Версия восстановления 31 подходит только для сборки 30.");
        if(current<1||next<=current)throw new Problem("Это не более новая версия приложения.");
    }
    static int firmware(byte[] pkg,byte[] der)throws Exception{
        Problem invalid=new Problem("Пакет не предназначен для Plus2 или подпись неверна.");
        if(pkg.length<1168||pkg.length>MAX_NXO)throw invalid;
        ByteBuffer b=ByteBuffer.wrap(pkg).order(ByteOrder.LITTLE_ENDIAN);
        int n=pkg[68]&255,version=b.getInt(28);
        if(!Arrays.equals(Arrays.copyOf(pkg,24),Arrays.copyOf("NXOTA001M5StickCPlus2".getBytes(StandardCharsets.US_ASCII),24))
            ||b.getInt(24)!=0x8201||b.getInt(32)!=pkg.length-144||version<300||n<68||n>72||pkg[144]!=(byte)0xe9)throw invalid;
        for(int i=69+n;i<144;i++)if(pkg[i]!=0)throw invalid;
        Signature sig=Signature.getInstance("SHA256withECDSA");
        sig.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der)));
        sig.update(pkg,0,68);
        if(!sig.verify(pkg,69,n))throw invalid;
        MessageDigest sha=MessageDigest.getInstance("SHA-256");sha.update(pkg,144,pkg.length-144);
        if(!MessageDigest.isEqual(Arrays.copyOfRange(pkg,36,68),sha.digest()))throw invalid;
        return version;
    }
    static final String BASE="https://github.com/KrLrtv/Nexus-AI/releases/download/";
    static String url(String tag,String file)throws Exception{
        if(!tag.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,62}")||
            !file.matches("NEXUS-(Link-[0-9]+(\\.[0-9]+){1,2}\\.apk|[0-9]{3,8}\\.nxo)"))
            throw new Problem("Неизвестный формат выпуска.");
        return BASE+tag+"/"+file;
    }
    static JSONObject release(String raw)throws Exception{
        JSONObject root=new JSONObject(raw);String tag=root.getString("tag_name");
        if(root.optBoolean("draft")||root.optBoolean("prerelease"))throw new Problem("Предварительный выпуск.");
        JSONArray list=root.getJSONArray("assets");JSONObject result=new JSONObject().put("tag",tag);
        for(int i=0;i<list.length()&&i<80;i++){
            JSONObject row=list.getJSONObject(i);String file=row.optString("name");
            try{
                if(!url(tag,file).equals(row.optString("browser_download_url")))continue;
                int size=row.getInt("size");
                if(size>=1168&&size<=(file.endsWith(".apk")?MAX_APK:MAX_NXO))result.put(file,file);
            }catch(Exception invalid){continue;}
        }
        if(result.length()<2)throw new Problem("В последнем выпуске нет совместимых файлов NEXUS.");
        return result;
    }
}
