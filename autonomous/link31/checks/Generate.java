package app.nexus.lab;
import java.nio.file.*;
import org.json.*;
public final class Generate {
 public static void main(String[] args)throws Exception{
    if(args.length!=2)throw new IllegalArgumentException("Expected target and proposal");
    Path plan=Path.of(args[1]);
    if(Files.size(plan)>8192)throw new IllegalArgumentException("Size");
    Files.writeString(Path.of(args[0]),ReleasePlan.apply(new JSONObject(Files.readString(plan))));
 }
}
