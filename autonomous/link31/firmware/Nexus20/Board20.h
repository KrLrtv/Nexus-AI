#pragma once
#include "Drawing.h"
#include <Wire.h>
#include <driver/i2s_pdm.h>
#include <esp_sleep.h>
#include <esp_timer.h>
#include <vector>
#include <algorithm>
#include <atomic>
#ifndef BLACK
#define BLACK 0
#define WHITE 0xffff
#endif
#define TFT_BLACK 0
#define TFT_CYAN 0x07ff
#define TFT_YELLOW 0xffe0
namespace fonts { static const int Font0=0,efontJA_14=1; }
class Panel20:public Screen {
  struct Saved {uint16_t fg,bg;int16_t x,y;} saved{};
  static uint32_t next(const uint8_t*& t){
    unsigned c=*t++;
    if(c<128)return c;
    int n=c<192?0:c<224?1:c<240?2:3;
    c=n?c&(0x3f>>n):'?';
    while(n--&&(*t&0xc0)==0x80)c=(c<<6)|(*t++&63);
    return c;
  }
public:
  void setFont(const int*){Adafruit_GFX::setFont(nullptr);}
  void pushState(){saved={textcolor,textbgcolor,cursor_x,cursor_y};}
  void popState(){setTextColor(saved.fg,saved.bg);setCursor(saved.x,saved.y);}
  void setBrightness(int n){analogWrite(27,n);}
  int textWidth(const char* txt){
    auto t=reinterpret_cast<const uint8_t*>(txt);int w=0;while(*t){next(t);w+=6;}return w;
  }
  void drawString(const String& txt,int x,int y){
    auto t=reinterpret_cast<const uint8_t*>(txt.c_str());
    while(*t&&x<135){
      unsigned c=next(t);
      if((c>=1040&&c<=1103)||c==1025||c==1105){
        int idx=(c==1025||c==1105)?32:(c-1040)%32;
        for(int r=0;r<7;r++)for(int j=0;j<5;j++)if(ruFont[idx][r]&(16>>j))drawPixel(x+j,y+r,textcolor);
      }else{
        if(c==8212||c==8211||c==8722)c='-';
        if(c==215||c==183)c='*';
        if(c==171||c==187)c='"';
        if(c==8730){drawLine(x,y+4,x+2,y+6,textcolor);drawLine(x+2,y+6,x+4,y,textcolor);}
        else if(c==176)drawCircle(x+2,y+2,1,textcolor);
        else drawChar(x,y,c<128?c:'?',textcolor,textbgcolor,1);
      }
      x+=6;
    }
  }
};
struct Input20 {
  int pin=0;bool pressed=false,prior=false,lock=false,hold=false;uint32_t t=0,last=0;
  void begin(int p){pin=p;pinMode(p,INPUT);pressed=prior=!digitalRead(pin);lock=pressed;}
  void tick(){
    uint32_t now=millis();prior=pressed;hold=false;bool down=!digitalRead(pin);
    if(down!=pressed&&now-last>=18){pressed=down;last=t=now;lock=false;}
    if(pressed&&!lock&&now-t>2300){lock=true;hold=true;}
  }
  bool isPressed(){return pressed;}
  bool wasPressed(){return pressed&&!prior;}
  bool wasReleased(){return !pressed&&prior;}
  bool wasHold(){return hold;}
};
struct Sensor20 {
  bool ok=false;
  bool reg(uint8_t k,uint8_t v){
    Wire.beginTransmission(0x68);Wire.write(k);Wire.write(v);return Wire.endTransmission()==0;
  }
  void begin(){Wire.begin(21,22,400000);ok=reg(0x6b,1);delay(15);ok=ok&&reg(0x1b,0x18)&&reg(0x1a,3);}
  bool isEnabled(){return ok;}
  void update(){}
  bool getGyro(float* a,float* b,float* c){
    if(!ok)return false;
    Wire.beginTransmission(0x68);Wire.write(0x43);
    if(Wire.endTransmission(false)!=0||Wire.requestFrom(uint8_t(0x68),size_t(6))!=6)return false;
    for(float *v:{a,b,c}){uint16_t z=Wire.read()<<8;z|=Wire.read();*v=int16_t(z)/16.4f;}return true;
  }
};
struct Mic20 {
  i2s_chan_handle_t rx=nullptr;
  int32_t dc[2]={};int chosen=-1;uint64_t energy[2]={};
  void end(){if(rx){i2s_channel_disable(rx);i2s_del_channel(rx);rx=nullptr;}}
  bool begin(){
    end();dc[0]=dc[1]=0;energy[0]=energy[1]=0;chosen=-1;
    i2s_chan_config_t ch=I2S_CHANNEL_DEFAULT_CONFIG(I2S_NUM_0,I2S_ROLE_MASTER);
    i2s_pdm_rx_config_t pdm={};pdm.clk_cfg=I2S_PDM_RX_CLK_DEFAULT_CONFIG(16000);
    pdm.slot_cfg=I2S_PDM_RX_SLOT_DEFAULT_CONFIG(I2S_DATA_BIT_WIDTH_16BIT,I2S_SLOT_MODE_STEREO);
    pdm.gpio_cfg.clk=GPIO_NUM_0;pdm.gpio_cfg.din=GPIO_NUM_34;
    if(i2s_new_channel(&ch,nullptr,&rx)!=ESP_OK||i2s_channel_init_pdm_rx_mode(rx,&pdm)!=ESP_OK||i2s_channel_enable(rx)!=ESP_OK){end();return false;}
    return true;
  }
  bool record(int16_t* dst,size_t count,uint32_t rate){
    if(!rx||rate!=16000)return false;
    static int16_t block[512];
    while(count){
      size_t got=0,n=std::min(count,size_t(256));
      if(i2s_channel_read(rx,block,n*4,&got,120)!=ESP_OK||!got||got%4)return false;
      for(size_t j=0;j<got/2;j+=2){
        int v[2];for(int c=0;c<2;c++){
          int raw=block[j+c];dc[c]+=(raw*256-dc[c])/64;v[c]=raw-dc[c]/256;
          energy[c]+=int64_t(v[c])*v[c];
        }
        chosen=energy[1]>energy[0]?1:0;*dst++=int16_t(constrain(v[chosen]*4,-32767,32767));count--;
      }
    }
    return true;
  }
  bool isRecording(){return false;} // record() performs a synchronous read.
};
struct Buzzer20 {
  bool enabled=false;const uint8_t* samples=nullptr;size_t length=0;uint64_t start=0;int volume=190;
  esp_timer_handle_t timer=nullptr;
  std::atomic<bool> playing{false};
  bool begin(){if(!enabled)enabled=ledcAttachChannel(2,31250,8,2);return enabled;}
  void setVolume(int v){volume=v;}
  void stop(){
    playing=false;
    if(timer){esp_timer_stop_blocking(timer,portMAX_DELAY);esp_timer_delete(timer);timer=nullptr;}
    samples=nullptr;if(enabled)ledcWrite(2,0);
  }
  void end(){stop();if(enabled){ledcDetach(2);enabled=false;pinMode(2,OUTPUT);digitalWrite(2,LOW);}}
  static void tick(void* arg){
    auto &s=*static_cast<Buzzer20*>(arg);
    if(!s.playing)return;
    size_t i=(esp_timer_get_time()-s.start)/125;
    if(i>=s.length){s.playing=false;ledcWrite(2,0);return;}
    ledcWrite(2,128+((int(s.samples[i])-128)*s.volume)/255);
  }
  bool playRaw(const uint8_t* data,size_t n,int rate,bool,int,int,bool){
    if(!enabled||rate!=8000||!data||n==0)return false;
    stop();
    esp_timer_create_args_t opts={};opts.arg=this;opts.callback=tick;
    opts.name="pcm";opts.skip_unhandled_events=true;
    if(esp_timer_create(&opts,&timer)!=ESP_OK)return false;
    samples=data;length=n;start=esp_timer_get_time();playing=true;
    if(esp_timer_start_periodic(timer,125)!=ESP_OK){stop();return false;}
    return true;
  }
  bool isPlaying(){return playing;}
};
struct Battery20{
  int getBatteryLevel(){int mv=analogReadMilliVolts(38)*2;if(mv<2700||mv>4600)return -1;return constrain((mv-3300)/9,0,100);}
  void powerOff(){analogWrite(27,0);digitalWrite(4,LOW);}
  void deepSleep(){esp_sleep_enable_ext0_wakeup(GPIO_NUM_35,0);while(!digitalRead(35))delay(10);esp_deep_sleep_start();}
};
struct Board20 {
  Panel20 Display;Input20 keys[3];Sensor20 Imu;Mic20 Mic;Buzzer20 Speaker;Battery20 Power;
  int config(){return 0;}
  void begin(int){
    pinMode(4,OUTPUT);digitalWrite(4,HIGH);
    Display.begin();keys[0].begin(37);keys[1].begin(39);keys[2].begin(35);Imu.begin();
  }
  Input20& getButton(int i){return keys[i==4?2:i];}
  void update(){for(auto& k:keys)k.tick();}
};
static Board20 M5;

