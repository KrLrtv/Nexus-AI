package app.nexus.lab;

import org.json.*;
import java.net.*;
import java.io.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static app.nexus.lab.Protocol.*;

public class NetworkCheck {
    static int checks,status=200,requests;
    static String response,finish="STOP";
    static JSONObject override;
    static boolean search,voice;
    static final String KEY="local-testing-key-only";
    static void ok(boolean v){checks++;if(!v)throw new AssertionError("request "+requests+", check "+checks);}
    static class Fake extends HttpURLConnection {
        final ByteArrayOutputStream data=new ByteArrayOutputStream();
        Fake(URL u){super(u);}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public OutputStream getOutputStream(){return data;}
        public int getResponseCode(){
            try{
                requests++;
                ok(url.getHost().equals("generativelanguage.googleapis.com")&&url.getProtocol().equals("https"));
                ok(!getInstanceFollowRedirects());ok("POST".equals(getRequestMethod()));
                ok(getRequestProperty("x-goog-api-key").equals(KEY));
                String raw=new String(data.toByteArray(),UTF_8);
                ok(!raw.contains(KEY)&&!raw.contains("X-Device-Token")&&!raw.contains("remembered"));
                JSONObject body=new JSONObject(raw);JSONArray messages=body.getJSONArray("contents");
                JSONArray parts=messages.getJSONObject(messages.length()-1).getJSONArray("parts");
                ok(body.has("tools")==search);ok(parts.length()==(voice?2:1));
                if(search)ok(body.getJSONArray("tools").getJSONObject(0).has("google_search"));
                if(voice)ok(parts.getJSONObject(1).getJSONObject("inlineData").getString("mimeType").equals("audio/wav"));
                return status;
            }catch(Exception e){throw new AssertionError(e);}
        }
        public InputStream getInputStream(){
            try{
                if(override!=null)return new ByteArrayInputStream(override.toString().getBytes(UTF_8));
                JSONObject best=new JSONObject().put("finishReason",finish).put("content",Network.message("model",response));
                if(search)best.put("groundingMetadata",new JSONObject().put("groundingChunks",new JSONArray().put(new JSONObject()
                    .put("web",new JSONObject().put("title","Источник").put("uri","https://example.org/a")))));
                return new ByteArrayInputStream(new JSONObject().put("candidates",new JSONArray().put(best)).toString().getBytes(UTF_8));
            }catch(Exception e){throw new AssertionError(e);}
        }
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(name->name.equals("https")?new URLStreamHandler(){
            @Override protected URLConnection openConnection(URL u){return new Fake(u);}
        }:null);
        JSONArray history=new JSONArray().put(Network.message("user","Привет")).put(Network.message("model","Привет!"));
        voice=true;response="{\"heard\":\"Сколько будет два плюс два?\",\"answer\":\"Четыре.\"}";
        String[] answer=Network.spoken(KEY,DEFAULT_MODEL,history,wav(new byte[6400]));
        ok(answer[0].startsWith("Сколько"));ok(answer[1].equals("Четыре."));ok(requests==1);ok(history.length()==2);
        response="{\"heard\":\"\",\"answer\":\"Нет звука\"}";
        try{Network.spoken(KEY,DEFAULT_MODEL,history,wav(new byte[6400]));throw new AssertionError();}catch(Problem e){ok(true);}
        response="Что нового?";ok(Network.transcribe(KEY,DEFAULT_MODEL,wav(new byte[6400])).equals(response));
        search=true;voice=false;response="Результат";
        String result=Network.ask(KEY,DEFAULT_MODEL,history,"Новости",null,true);
        ok(result.contains("https://example.org/a"));ok(history.length()==2);
        search=false;status=429;
        try{Network.ask(KEY,DEFAULT_MODEL,history,"Новости",null,false);throw new AssertionError();}catch(Problem e){ok(e.getMessage().contains("Лимит"));}
        status=200;
        response="{\"code\":\"valid-looking\"}";
        for(String reason:new String[]{"MAX_TOKENS","SAFETY","RECITATION","OTHER",null}){
            finish=reason;
            reject(history,"MAX_TOKENS".equals(reason)?"обрезан":"не завершил");
        }
        override=new JSONObject().put("promptFeedback",new JSONObject().put("blockReason","SAFETY"));
        reject(history,"отклонил");
        JSONArray parts=new JSONArray().put(Network.part("скрыто").put("thought",true))
            .put(Network.part("при")).put(Network.part("вет"));
        JSONObject candidate=new JSONObject().put("finishReason","STOP").put("content",new JSONObject().put("parts",parts));
        override=new JSONObject().put("candidates",new JSONArray().put(candidate));
        ok("привет".equals(Network.ask(KEY,DEFAULT_MODEL,history,"Тест",null,false)));
        parts.put(new JSONObject().put("functionCall",new JSONObject()));
        reject(history,"формат");
        ok(history.length()==2);
        System.out.println("OK "+checks+" simulated Gemini checks");
    }
    static void reject(JSONArray history,String expected)throws Exception{
        int before=requests;
        try{
            Network.generate(KEY,DEFAULT_MODEL,history,"Тест",null,false,true,"JSON");
            throw new AssertionError("accepted incomplete response");
        }catch(Problem e){ok(e.getMessage().contains(expected));}
        ok(requests==before+1);
    }
}

