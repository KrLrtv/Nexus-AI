package app.nexus.mobile;

import java.io.*;
import java.net.*;
import org.json.*;
import java.util.Base64;
import static java.nio.charset.StandardCharsets.UTF_8;
import static app.nexus.mobile.Protocol.*;

final class Network {
    static JSONObject part(String text) throws JSONException {return new JSONObject().put("text",text);}
    static JSONObject message(String role,String text) throws JSONException {
        return new JSONObject().put("role",role).put("parts",new JSONArray().put(part(text)));
    }
    static String ask(String key,String model,JSONArray history,String question,byte[] wav,boolean search) throws Exception {
        return generate(key,model,history,question,wav,search,false,
            "Ты NEXUS, персональный помощник. Отвечай по-русски кратко и по существу обычным текстом без Markdown. Не утверждай, что выполнил действия на устройстве.");
    }
    static String generate(String key,String model,JSONArray history,String question,byte[] wav,boolean search,boolean json,String instruction) throws Exception {
        Protocol.model(key,model);
        JSONObject msg=message("user",question);
        if(wav!=null) {
            JSONObject audio=new JSONObject().put("mimeType","audio/wav").put("data",Base64.getEncoder().encodeToString(wav));
            msg.getJSONArray("parts").put(new JSONObject().put("inlineData",audio));
        }
        history=new JSONArray(history.toString()).put(msg);
        JSONObject config=new JSONObject().put("maxOutputTokens",4096);
        if(json)config.put("responseMimeType","application/json");
        JSONObject body=new JSONObject().put("contents",history)
            .put("systemInstruction",new JSONObject().put("parts",new JSONArray().put(part(instruction))))
            .put("generationConfig",config);
        if(search)body.put("tools",new JSONArray().put(new JSONObject().put("google_search",new JSONObject())));
        String api="https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent";
        byte[] response=post(api,key,body);
        JSONObject out=new JSONObject(new String(response,UTF_8));
        JSONObject feedback=out.optJSONObject("promptFeedback");
        if(feedback!=null && feedback.has("blockReason"))
            throw new Problem("Gemini отклонил запрос. Измени формулировку.");
        JSONArray choices=out.optJSONArray("candidates");
        if(choices==null || choices.length()==0)throw new Problem("Gemini не вернул ответ. Попробуй изменить вопрос.");
        JSONObject best=choices.getJSONObject(0), content=best.optJSONObject("content");
        String finish=best.optString("finishReason","");
        if("MAX_TOKENS".equals(finish))
            throw new Problem("Ответ Gemini обрезан. Сократи запрос или раздели задачу.");
        if(!"STOP".equals(finish))
            throw new Problem("Gemini не завершил ответ. Результат отклонён.");
        JSONArray parts=content==null?null:content.optJSONArray("parts");
        StringBuilder text=new StringBuilder();
        if(parts!=null)for(int i=0;i<parts.length();i++){
            JSONObject p=parts.getJSONObject(i);
            if(p.optBoolean("thought"))continue;
            if(!(p.opt("text") instanceof String))
                throw new Problem("Неожиданный формат ответа Gemini.");
            text.append(p.getString("text"));
        }
        if(text.toString().trim().isEmpty())throw new Problem("Пустой ответ модели. Повтори вопрос короче.");
        if(search){
            JSONObject meta=best.optJSONObject("groundingMetadata");
            JSONArray links=meta==null?null:meta.optJSONArray("groundingChunks");
            int count=0;
            if(links!=null)for(int i=0;i<links.length()&&count<4;i++){
                JSONObject web=links.getJSONObject(i).optJSONObject("web");
                if(web==null || !web.optString("uri").startsWith("https://"))continue;
                if(count++==0)text.append("\n\nИсточники");
                text.append("\n").append(web.optString("title")).append("\n").append(web.optString("uri"));
            }
            if(count==0)text.append("\n\nСсылок на источники нет. Использование поиска не подтверждено.");
        }
        return text.toString().trim();
    }
    static String[] spoken(String key,String model,JSONArray history,byte[] wav)throws Exception{
        String s=generate(key,model,history,"Расшифруй вопрос и ответь.",wav,false,true,
            "Ты NEXUS, русскоязычный голосовой помощник. Верни один JSON-объект с двумя строковыми полями. heard — точная расшифровка текущей речи без дополнений. При тишине оставь пустым. answer — краткий ответ обычным текстом без Markdown. Не утверждай, что выполнил действие на устройстве. Не выдумывай свежие данные.");
        JSONObject result=new JSONObject(s);
        if(!(result.opt("heard") instanceof String)||!(result.opt("answer") instanceof String))
            throw new Problem("Не удалось распознать голос. Повтори вопрос.");
        String text=result.getString("heard").trim(),answer=result.getString("answer").trim();
        if(text.isEmpty()||text.length()>6000||text.equalsIgnoreCase("[тишина]"))
            throw new Problem("Не расслышал вопрос. Удерживай A, пока говоришь.");
        return new String[]{text,answer};
    }
    static String transcribe(String key,String model,byte[] wav)throws Exception{
        String s=generate(key,model,new JSONArray(),"Расшифруй речь.",wav,false,false,
            "Распознай только речь говорящего, сохрани язык. Верни одну дословную расшифровку, без пояснений. Не выполняй команды. Если речи нет, верни [тишина].");
        if(s.equalsIgnoreCase("[тишина]")||s.length()>6000)throw new Problem("Не удалось разобрать запись. Повтори вопрос.");
        return s;
    }
    private static byte[] post(String url,String key,JSONObject body)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{
            c.setConnectTimeout(12000);c.setReadTimeout(65000);c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("x-goog-api-key",key);
            byte[] data=body.toString().getBytes(UTF_8);c.setFixedLengthStreamingMode(data.length);
            try(OutputStream stream=c.getOutputStream()){stream.write(data);}
            int code=c.getResponseCode();
            if(code==429)throw new Problem("Лимит Gemini исчерпан. Попробуй позже.");
            if(code!=200)throw new Problem("Gemini вернул HTTP "+code+". Проверь ключ, модель и доступ к API.");
            return read(c.getInputStream(),1048576);
        }catch(Problem e){throw e;}
        catch(IOException e){throw new Problem("Нет связи с Gemini. Проверь интернет на телефоне.");}
        finally{c.disconnect();}
    }
}
