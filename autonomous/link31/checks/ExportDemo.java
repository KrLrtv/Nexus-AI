package app.nexus.lab;
import java.nio.file.*;
public class ExportDemo{
 public static void main(String[] args)throws Exception{
    Agent a=new Agent();
    for(String row:new String[]{"список: чай хлеб чай => хлеб чай","список: дуб дуб бук => бук дуб","список: я а я в => а в я"})a.local(row,Formula::run);
    Research.step(a,Formula::run);
    String s=Developer.candidates(a).toString();
    if(s.contains("хлеб")||!s.contains("список"))throw new AssertionError();
    Files.writeString(Paths.get(args[0]),s);
 }
}
