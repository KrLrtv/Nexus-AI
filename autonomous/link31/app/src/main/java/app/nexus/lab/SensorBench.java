package app.nexus.lab;

import java.util.Random;

// A deterministic simulated rotation fixture. Only the bench knows the wiring.
final class SensorBench implements Instruments.Port {
 private static final int[][] ORDER={{0,1,2},{0,2,1},{1,0,2},{1,2,0},{2,0,1},{2,1,0}};
 private final int[] index,bias=new int[3],gain=new int[3];
 private final long serial;
 SensorBench(long seed){
    serial=seed;
    Random rng=new Random(seed*0x9E3779B97F4A7C15L);
    index=ORDER[rng.nextInt(6)];
    for(int i=0;i<3;i++){
       bias[i]=rng.nextInt(501)-250;
       gain[i]=(rng.nextBoolean()?1:-1)*(2048+rng.nextInt(12000));
    }
 }
 public long id(){return serial;}
 public int version(){return 1;}
 public Instruments.Frame sample(int seq,double[] pose){
    double[] raw=new double[3];
    for(int i=0;i<3;i++){
       // Quantisation and alternating +/- one count of sensor noise at 50 Hz.
       raw[index[i]]=bias[i]+Math.rint(gain[i]*pose[i])+((i+seq)%2==0?1:-1);
    }
    return new Instruments.Frame(serial,20L*seq,raw);
 }
}
