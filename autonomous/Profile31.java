package app.nexus.lab;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.nio.file.*;

/** Generates matching firmware / phone constants from integers only. */
public final class Profile31 {
    static String tag(int[] p)throws Exception{
        int[] min={8,1600,800,250,250,550,0},max={32,9600,5000,800,900,2300,1};
        if(p.length!=7)throw new IllegalArgumentException("Need 7 integers");
        for(int i=0;i<7;i++)if(p[i]<min[i]||p[i]>max[i])throw new IllegalArgumentException("Range");
        if(p[0]%8!=0||p[5]-p[4]<250||p[1]+p[2]+(p[3]+p[5])*p[0]+p[3]+p[4]>105000)
            throw new IllegalArgumentException("Unsafe frame");
        byte[] raw=MessageDigest.getInstance("SHA-256").digest(Arrays.toString(p).getBytes(StandardCharsets.US_ASCII));
        String tag=String.format(Locale.ROOT,"%02x%02x%02x",raw[0],raw[1],raw[2]);
        if(tag.equals("000000"))throw new IllegalArgumentException("Disabled profile");
        return tag;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=8)throw new IllegalArgumentException("Output directory + 7 integers");
        int[] p=Arrays.stream(args,1,8).mapToInt(Integer::parseInt).toArray();
        String h=tag(p),values=Arrays.toString(p);
        String header="#pragma once\nstatic constexpr uint16_t profile[]="+values.replace('[','{').replace(']','}')+
            ";\nstatic constexpr uint8_t profileTag[]={0x"+h.substring(0,2)+",0x"+h.substring(2,4)+",0x"+h.substring(4)+"};\n";
        String phone="package app.nexus.lab;\nfinal class Pulse {static final String SPEC=\""+values.replace(" ","")+"\";}\n";
        Path out=Files.createDirectory(Path.of(args[0]));
        Files.writeString(out.resolve("Profile.h"),header,StandardOpenOption.CREATE_NEW);
        Files.writeString(out.resolve("Pulse.java"),phone,StandardOpenOption.CREATE_NEW);
    }
}