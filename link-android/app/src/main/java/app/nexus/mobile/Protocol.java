package app.nexus.mobile;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Protocol {
    static final String DEFAULT_MODEL = "gemini-3.1-flash-lite";
    static final class Problem extends IOException {
        Problem(String message) { super(message); }
    }
    static boolean privateIP(String ip) {
        if (!ip.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) return false;
        int[] v = new int[4]; int n = 0;
        for (String part:ip.split("\\.")) {
            if (part.length()>1 && part.charAt(0)=='0') return false;
            v[n] = Integer.parseInt(part);
            if (v[n++]>255) return false;
        }
        return v[0]==10 || (v[0]==192 && v[1]==168) || (v[0]==172 && v[1]>=16 && v[1]<=31);
    }
    static void model(String key, String model) throws Problem {
        if (!model.matches("[a-zA-Z0-9._-]{2,100}") || !key.matches("[a-zA-Z0-9._-]{16,512}"))
            throw new Problem("Проверь ключ Gemini и название модели.");
    }
    static byte[] read(InputStream src,int limit) throws IOException {
        try(InputStream s=src; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf = new byte[4096]; int n;
            while((n=s.read(buf))!=-1) {
                if(out.size()+n>limit)throw new Problem("Слишком большой ответ.");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    static byte[] wav(byte[] pcm) throws Problem {
        if(pcm.length<6400 || pcm.length>3840000 || pcm.length%2!=0) throw new Problem("Неполная запись со стика.");
        ByteBuffer b=ByteBuffer.allocate(44+pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(UTF_8)).putInt(pcm.length+36).put("WAVEfmt ".getBytes(UTF_8)).putInt(16);
        b.putShort((short)1).putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16);
        return b.put("data".getBytes(UTF_8)).putInt(pcm.length).put(pcm).array();
    }
    static String card(String value) {
        String text = value.replaceAll("[\\r\\n\\t ]+"," ").replace("**","").trim();
        if(text.length()>1500) text=text.substring(0,1497)+"...";
        return text;
    }
}
