package app.nexus.lab;

import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class Integration30 {
    static int checks;
    interface Task {void run()throws Exception;}
    static void ok(boolean b){if(!b)throw new AssertionError("case "+checks);checks++;}
    static void no(Task t)throws Exception{
        try{t.run();throw new AssertionError("accepted "+checks);}catch(Exception expected){checks++;}
    }
    static byte[] hex(String s){return HexFormat.of().parseHex(s);}
    static void radio()throws Exception{
        String key="0123456789abcdef0123456789abcdef";
        byte[] nonce=hex("000102030405060708090a0b0ab8a4931d71f59c");
        byte[] response=hex("440bd52232ba226952e14d1bc1325558ea8398d8");
        RadioWire link=new RadioWire(key,nonce);
        ok(Arrays.equals(link.send(RadioWire.readGyro()),hex("010000000000000006b28a7751f98990ed41326c")));
        no(()->link.send(RadioWire.readGyro()));
        ok(Arrays.equals(RadioWire.sample(link.receive(response)),new double[]{-32,41.1,0.5}));
        no(()->link.receive(response));
        no(()->new RadioWire("d"+key.substring(1),nonce));
        for(int i=0;i<20;i++){
            byte[] altered=nonce.clone();altered[i]^=1;no(()->new RadioWire(key,altered));
            RadioWire other=new RadioWire(key,nonce);other.send(RadioWire.readGyro());
            byte[] bad=response.clone();bad[i]^=1;no(()->other.receive(bad));
        }
        RadioWire ir=new RadioWire(key,nonce);
        ok(Arrays.equals(ir.send(RadioWire.infrared("NEC 00FF 02")),hex("0200ff02fd000000467ea4d258dc858f98dee287")));
        ok(ir.receive(hex("7a543dc8373f626a8240c844316f64cb35f482a6"))[0]==2);
        no(()->RadioWire.infrared("NEC 00FF 02 repeat"));
        no(()->RadioWire.infrared("RAW ffff ff"));
        ok(Arrays.equals(RadioWire.infrared("SAMSUNG 0707 02"),hex("03070702fd000000")));
    }
    static void motion()throws Exception{
        double[] x=new double[3*Motion.COUNT];
        for(int i=0;i<x.length;i++)x[i]=Math.round(1000*Math.sin(i*.107))/10.;
        String source=Motion.encode(x);
        for(String feed:new String[]{"plus2.axes","plus2.motion"}){
            Agent a=new Agent();
            DiscoveryCheck.Model cloud=new DiscoveryCheck.Model("repair",feed);
            Discovery.run(a,Motion.feeds(source),cloud,Formula::run,123);
            ok(a.skills.length()==1&&cloud.calls==4);
            a=new Agent(a.save());
            JSONObject s=a.skills.getJSONObject(0);
            Discovery.validate(a,s,Formula::run);ok(s.getInt("passed")==96);
            ok(a.local("Опыт Кривизна",Formula::run).contains("замера"));
            ok(a.local("Опыт Кривизна 4 2 3",Formula::run).endsWith(" 3"));
            char[] pass="123456789-test".toCharArray();
            Agent b=Snapshot.unpack(Snapshot.pack(a,pass),pass,Formula::run);
            ok(b.skills.length()==1);
            JSONObject proof=s.getJSONObject("discovery");Agent restored=a;
            proof.put("motion",Motion.encode(new double[x.length]));
            no(()->Discovery.validate(restored,s,Formula::run));
            proof.getJSONObject("plan").put("output","ir.power");
            no(()->Discovery.schema(proof.getJSONObject("plan"),Motion.feeds(source)));
        }
        x[0]=Double.NaN;no(()->Motion.encode(x));
        no(()->Motion.feeds(source.substring(1)));
        ok(Formula.run("local function norm(x,y,z) return math.hypot(math.hypot(x,y),z) end\nlocal a = norm(x,y,z)\nreturn math.floor(a)+math.ceil(math.sin(0))",new double[]{3,4,0})[0]==5);
        for(String expr:new String[]{"a(x,y,z)","os.execute(x)","io.open(x)","t","x/0"})
            no(()->Formula.run("local function a(x,y,z) return "+expr+" end\nreturn a(x,y,z)",new double[]{1,2,3}));
    }
    static void updates(Path assets)throws Exception{
        byte[] der=Files.readAllBytes(assets.resolve("verify.der")),pkg=Files.readAllBytes(assets.resolve("signed.nxo"));
        ok(Packages.firmware(pkg,der)>=310);
        ok(Arrays.equals(Arrays.copyOfRange(pkg,144,pkg.length),Files.readAllBytes(assets.resolve("firmware.bin"))));
        for(int i:new int[]{0,15,24,28,32,36,68,70,143,144,3072,pkg.length-1}){
            pkg[i]^=1;no(()->Packages.firmware(pkg,der));pkg[i]^=1;
        }
        String cert=Packages.SIGNER,name="app.nexus.lab";
        Packages.apk(name,cert,cert,30,32);
        no(()->Packages.apk(name,cert,cert,30,30));
        no(()->Packages.apk(name,cert,cert,30,29));
        no(()->Packages.apk(name,"foreign",cert,30,32));
        no(()->Packages.apk("other",cert,cert,30,32));
        no(()->Packages.url("v3","../NEXUS-300.nxo"));
        String file="NEXUS-Link-3.1.apk";
        JSONObject asset=new JSONObject().put("name",file).put("size",23000).put("browser_download_url",Packages.url("v3.1",file));
        JSONObject release=new JSONObject().put("tag_name","v3.1").put("assets",new JSONArray().put(asset));
        ok(Packages.release(release.toString()).has(file));
        asset.put("browser_download_url","https://example.org/"+file);
        no(()->Packages.release(release.toString()));
    }
    static byte[] parse(String msg)throws Exception{
        return Sources.body(new ByteArrayInputStream(msg.getBytes(StandardCharsets.US_ASCII)),128,Long.MAX_VALUE);
    }
    static void docs()throws Exception{
        for(String ip:new String[]{"127.0.0.1","169.254.169.254","10.0.0.3","192.168.4.1","172.16.0.1","100.65.0.1","::1","fc00::1","0.1.2.3"})
            ok(!Sources.external(InetAddress.getByName(ip)));
        ok(!Sources.allowed(Sources.BOARD+"?redirect=localhost"));
        ok(Sources.allowed(Sources.SENSOR));
        ok(parse("HTTP/1.1 200 OK\r\nContent-Length: 3\r\n\r\nabc").length==3);
        ok(parse("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n0\r\n\r\n").length==3);
        no(()->parse("HTTP/1.1 302 Moved\r\nLocation: http://localhost\r\n\r\n"));
        no(()->parse("HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nabc"));
        no(()->parse("HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nabc"));
        ok(!Sources.excerpt("<script>bad</script>Gyro IMU",false).contains("bad"));
    }
    public static void main(String[] args)throws Exception{
        radio();motion();docs();updates(Path.of(args[0]));
        System.out.println("PASS "+checks+" NEXUS 3 BLE, IR, recorded signals, developer, docs and updates");
    }
}
