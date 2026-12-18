package app.nexus.mobile;
import java.util.Arrays;
import static app.nexus.mobile.Protocol.Problem;

/** Offline only. No transport, USB or connection can be supplied. */
final class Rehearsal implements Restore.Flash {
 private final byte[] mem=new byte[FlashArchive.SIZE];
 private int next,end;
 private Rehearsal(){}
 public String digest(int a,int n)throws Exception{return Restore.md5(Arrays.copyOfRange(mem,a,a+n));}
 public void begin(int a,int n)throws Exception{
    if(a<0||n<=0||a>mem.length-n||((a|n)&4095)!=0)throw new Problem("Граница сектора.");
    next=a;end=a+n;Arrays.fill(mem,a,end,(byte)-1);
 }
 public void block(byte[] data,int pos)throws Exception{
    if(next+1024>end)throw new Problem("Граница блока.");
    System.arraycopy(data,pos,mem,next,1024);next+=1024;
 }
 private void recover(byte[] original,int start,int stop)throws Exception{
    for(int a=start;a<stop;a+=4096){
       boolean same=true;
       for(int j=a;j<a+4096;j++)if(original[j]!=mem[j]){same=false;break;}
       if(same)continue;
       begin(a,4096);
       for(int j=a;j<a+4096;j+=1024)block(original,j);
    }
 }
 static String run(byte[] saved,Restore.Assets files)throws Exception{
    if(saved.length!=FlashArchive.SIZE)throw new Problem("Неполный образ.");
    Rehearsal sim=new Rehearsal();
    try{
       String map=Restore.hex(FlashArchive.hash(Arrays.copyOfRange(saved,32768,36864)));
       String layout=map.equals("0914c656777a1730e230479ee49898786677b43f88c33692b8851c3dfaa6fed9")?"2.0.1":
            map.equals("5cc205330f32604ebd88ad5a141a7bcbeed73360c41a12563fffbccb7f00ee99")?"A/B 2.1–3.1":"не распознана";
       Restore r=new Restore(sim,files,t->{});
       Arrays.fill(sim.mem,(byte)-1);
       r.install(Restore.Mode.CLEAN);
       if(r.check()!=Restore.Mode.INSTALLED)throw new Problem("Сбой виртуальной установки.");
       sim.mem[0x9000]=7;sim.mem[0x7fffff]=21;
       sim.recover(saved,0x8000,saved.length);sim.recover(saved,0,0x8000);
       if(!Arrays.equals(sim.mem,saved))throw new Problem("Сбой виртуального восстановления.");
       return layout;
    }finally{Arrays.fill(sim.mem,(byte)0);}
 }
}
