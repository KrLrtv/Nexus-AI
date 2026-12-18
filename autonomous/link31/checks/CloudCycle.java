package app.nexus.lab;

import java.net.*;
import org.json.*;
import static app.nexus.lab.NetworkCheck.*;

/** Exercise the real request and response path, replacing only the HTTPS connection. */
public final class CloudCycle {
    static String policy,input;
    static class Endpoint extends Fake {
        Endpoint(URL u){super(u);}
        @Override public int getResponseCode(){
            int result=super.getResponseCode();
            try{
                JSONObject body=new JSONObject(data.toString("UTF-8"));
                ok(url.getPath().equals("/v1beta/models/"+Protocol.DEFAULT_MODEL+":generateContent"));
                ok(body.getJSONObject("generationConfig").getString("responseMimeType").equals("application/json"));
                ok(body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text").equals(policy));
                JSONArray messages=body.getJSONArray("contents");
                ok(messages.length()==1&&messages.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text").equals(input));
                return result;
            }catch(Exception e){throw new AssertionError(e);}
        }
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(name->name.equals("https")?new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return new Endpoint(u);}
        }:null);
        for(String failure:new String[]{"plan","review","write","repair","limit","none"}){
            Agent a=new Agent();
            a.remember("PRIVATE");
            DiscoveryCheck.Model model=new DiscoveryCheck.Model("repair","imu.window");
            int start=requests;
            try{
                Discovery.run(a,Discovery.feeds(a),(role,instruction,payload)->{
                    policy=instruction;
                    input=payload;
                    response=model.request(role,policy,input);
                    finish=role.equals(failure)?"MAX_TOKENS":"STOP";
                    status=failure.equals("limit")&&role.equals("write")?429:200;
                    return Network.generate(KEY,Protocol.DEFAULT_MODEL,new JSONArray(),input,null,false,true,policy);
                },Formula::run,123);
                ok(failure.equals("none")&&model.calls==4&&a.skills.length()==1);
                ok(a.skills.getJSONObject(0).getInt("passed")==96);
                ok(new Agent(a.save()).local("Опыт Кривизна 4 2 3",Formula::run).endsWith(" 3"));
            }catch(Protocol.Problem e){
                ok(!failure.equals("none")&&a.skills.length()==0);
                ok(e.getMessage().contains(failure.equals("limit")?"Лимит":"обрезан"));
                ok(new Agent(a.save()).skills.length()==0);
            }
            ok(requests-start==model.calls);
        }
        ok(requests==17);
        System.out.println("OK Gemini learning cycle: 6 scenarios, "+requests+" simulated exchanges, "+checks+" checks");
    }
}
