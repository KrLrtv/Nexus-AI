package app.nexus.mobile;

import java.io.*;
import static app.nexus.mobile.Protocol.*;

/** Convert mono/stereo signed little-endian PCM16 to the Plus2 unsigned 8 kHz buzzer format. */
final class AudioFormat20 {
    static byte[] buzzer(byte[] source,int rate,int channels)throws IOException{
        if(rate<8000||rate>96000||(channels!=1&&channels!=2)||source.length<channels*128)
            throw new Problem("Неподходящий формат голоса.");
        int frames=source.length/(2*channels),length=(int)Math.min(120000L,frames*8000L/rate);
        byte[] out=new byte[length];
        for(int i=0;i<length;i++){
            int a=(int)(i*(long)rate/8000),b=(int)((i+1L)*rate/8000);
            long sum=0;
            for(int j=a*channels;j<b*channels;j++)sum+=(source[2*j]&255)|(source[2*j+1]<<8);
            int sample=(int)(sum/((b-a)*channels));
            out[i]=(byte)(128+(sample>>8));
        }
        return out;
    }
}
