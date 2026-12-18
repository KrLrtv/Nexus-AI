package app.nexus.lab;
import java.nio.file.*;
import org.json.*;
public final class PlanCompiler {
 public static void main(String[] args)throws Exception{
    Path input=Path.of(args[0]),out=Path.of(args[1]);
    if(Files.size(input)>8192)throw new IllegalArgumentException();
    JSONObject job=new JSONObject(Files.readString(input));
    Upgrade.validate(job);
    Files.createDirectories(out);
    Files.writeString(out.resolve("Builtins.java"),Developer.source(job.getJSONArray("rules")));
    JSONArray timings=job.getJSONArray("pulse");
    if(timings.length()>0){
        Files.writeString(out.resolve("Profile.h"),Upgrade.header(timings));
        Files.writeString(out.resolve("Pulse.java"),"package app.nexus.lab;\nfinal class Pulse {static final String SPEC=\""+timings.toString()+"\";}\n");
    }
    Files.writeString(out.resolve("digest.txt"),Upgrade.digest(job));
 }
}
