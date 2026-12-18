package app.nexus.lab;
import java.security.*;
import org.json.*;
final class Archive{
    String digest(String s)throws Exception{
        byte[] sig=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
        return java.util.Base64.getEncoder().encodeToString(sig);
    }
    JSONObject encode(Lab.Report r)throws Exception{
        return new JSONObject().put("type",r.type).put("src",r.src).put("first",r.first).put("attempts",r.attempts).put("seed",r.seed);
    }
    Lab.Report decode(JSONObject o)throws Exception{
        Lab.Report r=new Lab.Report();r.src=o.getString("src");r.type=o.getInt("type");r.seed=o.getLong("seed");
        r.first=o.getInt("first");r.attempts=o.getInt("attempts");return r;
    }

    JSONObject open(String data,String hash)throws Exception{
        if(data.length()>16000||!digest(data).equals(hash))throw new IllegalArgumentException();
        JSONObject o=new JSONObject(data);
        if(o.getJSONArray("records").length()!=4)throw new IllegalArgumentException();
        return o;
    }
}
