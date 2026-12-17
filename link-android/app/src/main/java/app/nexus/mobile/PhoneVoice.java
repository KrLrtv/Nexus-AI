package app.nexus.mobile;

import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import static app.nexus.mobile.Protocol.*;

final class PhoneVoice {
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile TextToSpeech tts;
    private volatile boolean initialized;
    private final Object audioLock=new Object();
    private volatile CountDownLatch init=new CountDownLatch(1);
    volatile boolean foreground;
    volatile String lastTtsError="";
    PhoneVoice(Context context){app=context.getApplicationContext();}
    boolean localAvailable(){
        try{return Build.VERSION.SDK_INT>=33&&SpeechRecognizer.isOnDeviceRecognitionAvailable(app);}
        catch(Exception e){return false;}
    }
    boolean permission(){return app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private final class Recognition implements RecognitionListener {
        final CountDownLatch done=new CountDownLatch(1);
        volatile String text="";
        volatile SpeechRecognizer engine;
        volatile boolean expired;
        @Override public void onResults(Bundle b){
            ArrayList<String> values=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if(values!=null&&!values.isEmpty())text=values.get(0);done.countDown();
        }
        @Override public void onError(int code){done.countDown();}
        @Override public void onEvent(int type,Bundle data){}
        @Override public void onReadyForSpeech(Bundle p){}
        @Override public void onBeginningOfSpeech(){}
        @Override public void onEndOfSpeech(){}
        @Override public void onRmsChanged(float n){}
        @Override public void onPartialResults(Bundle data){}
        @Override public void onBufferReceived(byte[] bytes){}
    }
    String local(byte[] samples)throws Exception{
        if(!foreground||!localAvailable()||!permission())throw new Problem("Для локального распознавания открой NEXUS, проверь разрешение микрофона и русский речевой пакет Android.");
        Recognition r=new Recognition();
        ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
        Thread pump=new Thread(()->{
            try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){out.write(samples);}
            catch(Exception ignored){}
        },"NEXUS-voice-input");
        try{
            ui.post(()->{
                try{
                    if(r.expired||!foreground){r.done.countDown();return;}
                    r.engine=SpeechRecognizer.createOnDeviceSpeechRecognizer(app);
                    r.engine.setRecognitionListener(r);
                    Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU")
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,pipe[0])
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,16000);
                    r.engine.startListening(i);pump.start();
                }catch(Exception e){r.done.countDown();}
            });
            if(!r.done.await(40,TimeUnit.SECONDS)||r.text.trim().isEmpty())
                throw new Problem("Android не распознал запись со стика. Проверь русский пакет или выбери Gemini в настройках.");
            return r.text.trim();
        }finally{
            r.expired=true;ui.post(()->{if(r.engine!=null)r.engine.destroy();});
            try{pipe[0].close();}catch(Exception ignored){}
            try{pipe[1].close();}catch(Exception ignored){}
        }
    }
    private void initialize(){
        if(tts!=null)return;
        ui.post(()->{
            if(tts!=null)return;
            try{tts=new TextToSpeech(app,status->ui.post(()->{
                try{
                    if(status==TextToSpeech.SUCCESS&&tts!=null){
                        Locale ru=Locale.forLanguageTag("ru-RU");
                        if(tts.setLanguage(ru)>=0){
                            Voice voice=tts.getVoice();
                            if(voice==null||voice.isNetworkConnectionRequired()){
                                Set<Voice> voices=tts.getVoices();
                                if(voices!=null)for(Voice v:voices)if(v.getLocale().getLanguage().equals("ru")&&!v.isNetworkConnectionRequired()){
                                    tts.setVoice(v);break;
                                }
                            }
                            Voice selected=tts.getVoice();
                            initialized=selected!=null&&!selected.isNetworkConnectionRequired()&&selected.getLocale().getLanguage().equals("ru");
                        }
                    }
                }catch(Exception ignored){}finally{init.countDown();}
            }));}catch(Exception e){init.countDown();}
        });
    }
    byte[] speak(String text){
        synchronized(audioLock){
            File file=null;
            try{
                initialize();
                if(!init.await(4,TimeUnit.SECONDS)||!initialized)throw new IOException();
                file=File.createTempFile("voice-",".wav",app.getCacheDir());
                ByteArrayOutputStream data=new ByteArrayOutputStream();CountDownLatch ready=new CountDownLatch(1);
                int[] fmt=new int[3];String id=UUID.randomUUID().toString();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    @Override public void onStart(String s){}
                    @Override public void onBeginSynthesis(String s,int hz,int format,int channels){if(id.equals(s)){fmt[0]=hz;fmt[1]=format;fmt[2]=channels;}}
                    @Override public void onAudioAvailable(String s,byte[] buf){
                        if(id.equals(s)&&data.size()+buf.length<=3000000)data.write(buf,0,buf.length);
                    }
                    @Override public void onDone(String s){if(id.equals(s))ready.countDown();}
                    @Override public void onError(String s){if(id.equals(s)){fmt[0]=0;ready.countDown();}}
                });
                String shortText=text.split("https?://",2)[0].trim();
                if(shortText.length()>210)shortText=shortText.substring(0,210);
                if(tts.synthesizeToFile(shortText,new Bundle(),file,id)!=TextToSpeech.SUCCESS||
                   !ready.await(8,TimeUnit.SECONDS)||fmt[1]!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException();
                byte[] result=AudioFormat20.buzzer(data.toByteArray(),fmt[0],fmt[2]);lastTtsError="";return result;
            }catch(Exception e){
                if(tts!=null)try{tts.stop();}catch(Exception ignored){}
                lastTtsError="Нет доступной озвучки. Установи русский автономный голос Android.";return null;
            }finally{if(file!=null)file.delete();}
        }
    }
}
