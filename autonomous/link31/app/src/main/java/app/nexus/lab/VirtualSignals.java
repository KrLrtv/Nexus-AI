package app.nexus.lab;

import java.util.Random;
import java.util.HashSet;

// Reference labels belong to the simulator. The learner receives only numerical examples.
final class VirtualSignals {
 static final String[] titles={"Перекос","Всплеск","Смена опоры"};
 final int channel,limit;
 final long seed;
 VirtualSignals(long seed,int channel){
    this.seed=seed;this.channel=channel;
    limit=3+new Random(seed+7919L*channel).nextInt(10);
 }
 int reading(int x,int y,int z){
    if(channel==0)return Math.abs(x-y)>limit?1:0;
    if(channel==1)return Math.max(Math.abs(x),Math.abs(z))>limit?1:0;
    return Math.abs(y-z)>limit?1:0;
 }
 private final Forge.Set[] sets=new Forge.Set[3];
 private final HashSet<String> seen=new HashSet<>();
 Forge.Set sample(int stage){
    if(sets[0]==null){sets[1]=generate(1);sets[0]=generate(0);sets[2]=generate(2);}
    return sets[stage];
 }
 private Forge.Set generate(int stage){
    int n=stage==0?24:stage==1?32:96;
    double[] data=new double[n*3],expected=new double[n];
    Random r=new Random(seed^(stage+1)*0x4fbe43e5bL^(channel+1)*3701L);
    for(int i=0;i<n;i++){
       int x=r.nextInt(31)-15,y=r.nextInt(31)-15,z=r.nextInt(31)-15;
       if(stage==1&&i<8){
          int d=(limit+i%2)*(i%4<2?1:-1);
          if(channel==0)x=y+d;
          if(channel==1){x=i<4?d:0;z=i<4?0:d;}
          if(channel==2)z=y+d;
       }
       if(stage==2&&i%2==0){x=r.nextInt(13)-6;y=r.nextInt(13)-6;z=r.nextInt(13)-6;}
       if(!seen.add(x+"/"+y+"/"+z)){i--;continue;}
       data[3*i]=x;data[3*i+1]=y;data[3*i+2]=z;expected[i]=reading(x,y,z);
    }
    return new Forge.Set(titles[channel],data,expected);
 }
}
