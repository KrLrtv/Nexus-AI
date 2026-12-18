package app.nexus.mobile;
import java.util.*;
import java.security.MessageDigest;
import static app.nexus.mobile.Protocol.Problem;

final class Restore{
 interface Flash {
   String digest(int address,int size)throws Exception;
   void begin(int address,int size)throws Exception;
   void block(byte[] src,int off)throws Exception;
 }
 interface Assets { byte[] read(String file)throws Exception; }
 interface Progress {void show(String text);}
 enum Mode{CLEAN,RESUME,INSTALLED}
 final Flash rom;
 final Progress log;
 final int[] addresses={0x10000,0x400000,0x8000,0xe000,0x1000};
 final String[] titles={"Резервная программа","Основная программа","Разметка","Выбор загрузки","Загрузчик"};
 final byte[][] images;
 boolean started;
 static String hex(byte[] digest){
   StringBuilder b=new StringBuilder();for(byte v:digest)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();
 }
 static String md5(byte[] data)throws Exception{return hex(MessageDigest.getInstance("MD5").digest(data));}
 static byte[] image(Assets files,String name,String sha)throws Exception{
    byte[] b=files.read(name+".bin");
    if(!hex(MessageDigest.getInstance("SHA-256").digest(b)).equals(sha))throw new Problem("Повреждён файл "+name+". Запись запрещена.");
    byte[] result=Arrays.copyOf(b,(b.length+4095)/4096*4096);
    Arrays.fill(result,b.length,result.length,(byte)255);return result;
 }
 Restore(Flash f,Assets assets,Progress progress)throws Exception{
   rom=f;log=progress;
   byte[] app=image(assets,"firmware","44fa40a52a8f3aa243e982af5343bfe8f027c4e5388a9b6fb6197fbaa7db4a58");
   images=new byte[][]{app,app,
     image(assets,"layout","5cc205330f32604ebd88ad5a141a7bcbeed73360c41a12563fffbccb7f00ee99"),
     image(assets,"select","f94c5d786a7a8fab06ac5d10e33bf37711a6697636dc037559ea19cc410a17f0"),
     image(assets,"loader","7c17d7b33e0b8fa22be8b283a7e9e3377c62b4f6c9dfb3b63fe452c2fdfe99d4")};
 }
 boolean same(int i)throws Exception{return md5(images[i]).equals(rom.digest(addresses[i],images[i].length));}
 boolean erased(int at,int end)throws Exception{
   while(at<end){
    int n=Math.min(262144,end-at);byte[] ff=new byte[n];Arrays.fill(ff,(byte)255);
    if(!md5(ff).equals(rom.digest(at,n)))return false;
    at+=n;
   }
   return true;
 }
 Problem blocked(){return new Problem("Есть другие данные или неизвестная прошивка. Запись заблокирована. Ничего не стёрто. Можно сохранить копию 8 МБ.");}
 Mode check()throws Exception{
    log.show("Читаю контрольные суммы Flash…");
    int i=0;
    while(i<5&&same(i))i++;
    if(i==5)return Mode.INSTALLED;
    log.show("Проверяю свободные области 8 МБ…");
    if(!erased(0,4096)||!erased(0x9000,0xe000)||!erased(0x10000+images[0].length,0x400000)||!erased(0x400000+images[1].length,0x800000))throw blocked();
    for(int j=i+1;j<5;j++)if(!erased(addresses[j],addresses[j]+images[j].length))throw blocked();
    int lo=0,hi=images[i].length/1024;
    while(lo<hi){
       int mid=(lo+hi+1)/2;
       if(md5(Arrays.copyOf(images[i],mid*1024)).equals(rom.digest(addresses[i],mid*1024)))lo=mid;
       else hi=mid-1;
    }
    if(!erased(addresses[i]+lo*1024,addresses[i]+images[i].length))throw blocked();
    return i==0&&lo==0?Mode.CLEAN:Mode.RESUME;
 }
 void install(Mode confirm)throws Exception{
   if((confirm!=Mode.CLEAN&&confirm!=Mode.RESUME)||check()!=confirm)throw new Problem("Нужна новая проверка и подтверждение.");
   for(int i=0;i<5;i++){
     if(same(i))continue;
     int addr=addresses[i];byte[] src=images[i];
     started=true;log.show(titles[i]+" · подготовка");
     rom.begin(addr,src.length);
     for(int off=0;off<src.length;off+=1024){
       rom.block(src,off);
       if(off%16384==0||off+1024==src.length)log.show((i+1)+"/5 · "+titles[i]+" · "+((off+1024)*100/src.length)+"%");
     }
     if(!same(i))throw new Problem("Не совпала контрольная сумма. Остановлено на этапе "+titles[i]);
   }
   if(check()!=Mode.INSTALLED)throw new Problem("Не пройдена итоговая проверка.");
 }
}
