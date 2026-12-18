package app.nexus.lab;

import java.util.*;
import java.nio.*;
import static app.nexus.lab.Protocol.Problem;

/** Five visible examples per representation. All 64 held-out endpoints use separate data. */
final class Motion implements Discovery.Feed {
    static final int COUNT=73;
    final String encoded;
    final boolean window;
    final double[] xyz;
    static String encode(double[] series)throws Problem{
        if(series.length!=COUNT*3)throw new Problem("Неполная запись гироскопа.");
        ByteBuffer data=ByteBuffer.allocate(series.length*2);
        for(double v:series){
            if(!Double.isFinite(v)||Math.abs(v)>2000)throw new Problem("Показания за пределами диапазона.");
            data.putShort((short)Math.round(v*10));
        }
        return Base64.getEncoder().encodeToString(data.array());
    }
    Motion(String encoded,boolean window)throws Exception{
        this.window=window;this.encoded=encoded;
        if(encoded.length()!=584)throw new Problem("Неверная длина записи.");
        ByteBuffer data=ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
        xyz=new double[COUNT*3];
        for(int i=0;i<xyz.length;i++)xyz[i]=data.getShort()/10.;
        if(!encode(xyz).equals(encoded))throw new Problem("Некорректная запись.");
    }
    public String id(){return window?"plus2.motion":"plus2.axes";}
    public String description(){
        return window?"M5StickC Plus2. Три последовательные величины скорости вращения (длина вектора, градусы/с), от старого к новому. Интервал переменный.":
            "M5StickC Plus2. Угловые скорости по осям X,Y,Z в градусах в секунду, не углы. Запись через BLE.";
    }
    static double[] project(double[] series,boolean window,int n){
        if(!window)return Arrays.copyOfRange(series,3*n,3*n+3);
        double[] row=new double[3];
        for(int j=0;j<3;j++){
            int i=3*(n+j);
            row[j]=Math.rint(Math.hypot(Math.hypot(series[i],series[i+1]),series[i+2])*10)/10;
        }
        return row;
    }
    public double[] sample(int n){
        // Discovery uses a random synthetic offset >=50. For recorded data never reuse the examples.
        int index=n<5?n:(window?7:9)+Math.floorMod(n,64);
        return project(xyz,window,index);
    }
    static Discovery.Feed[] feeds(String raw)throws Exception{
        return new Discovery.Feed[]{new Motion(raw,false),new Motion(raw,true)};
    }
}
