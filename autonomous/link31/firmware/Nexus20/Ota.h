#pragma once
#include "Key.h"
#include "Version.h"
#include <esp_ota_ops.h>
#include <mbedtls/pk.h>
#include <mbedtls/sha256.h>
#include <nvs.h>
#if !CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE
#error OTA rollback required
#endif
extern "C" bool verifyRollbackLater(){return true;}
namespace nxota {
static bool trial=false,probed=false;
static esp_timer_handle_t deadline;
static void reject(){
  esp_ota_mark_app_invalid_rollback_and_reboot();
  ESP.restart();
}
static const esp_partition_t* target(){
  auto r=esp_ota_get_running_partition();
  if(!r||ESP.getFlashChipSize()!=8388608||esp_ota_get_boot_partition()!=r)return nullptr;
  auto a=esp_partition_find_first(ESP_PARTITION_TYPE_APP,ESP_PARTITION_SUBTYPE_APP_OTA_0,nullptr);
  auto b=esp_partition_find_first(ESP_PARTITION_TYPE_APP,ESP_PARTITION_SUBTYPE_APP_OTA_1,nullptr);
  auto f=esp_partition_find_first(ESP_PARTITION_TYPE_APP,ESP_PARTITION_SUBTYPE_APP_FACTORY,nullptr);
  auto o=esp_partition_find_first(ESP_PARTITION_TYPE_DATA,ESP_PARTITION_SUBTYPE_DATA_OTA,nullptr);
  if(!a||!b||!o||!f||o->address!=0xe000||o->size!=8192||f->address!=65536||f->size!=0x300000||
     a->address!=0x400000||b->address!=0x5f0000||a->size!=0x1f0000||b->size!=a->size)return nullptr;
  return r==a?b:r==b?a:nullptr;
}
static uint32_t le(const uint8_t* v){uint32_t t;memcpy(&t,v,4);return t;}
static bool valid(const uint8_t* h,uint32_t len){
  static const char board[16]="M5StickCPlus2";
  if(memcmp(h,"NXOTA001",8)||memcmp(h+8,board,16)||le(h+24)!=0x8201||
     le(h+28)<=NX_RELEASE||le(h+32)<1024||le(h+32)>0x1f0000||le(h+32)+144!=len||h[68]<68||h[68]>72)return false;
  for(int i=69+h[68];i<144;i++)if(h[i])return false;
  uint8_t hash[32];mbedtls_pk_context k;mbedtls_pk_init(&k);
  bool ok=!mbedtls_sha256(h,68,hash,0)&&!mbedtls_pk_parse_public_key(&k,otaPub,sizeof otaPub)&&
    !mbedtls_pk_verify(&k,MBEDTLS_MD_SHA256,hash,32,h+69,h[68]);
  mbedtls_pk_free(&k);return ok;
}
static bool power(){return M5.Power.getBatteryLevel()>50;}
static bool receive(WiFiClient &c,uint32_t len){
  auto dst=target();uint8_t h[144],sum[32];static uint8_t buf[2048];
  if(!dst||!power()||c.readBytes(h,sizeof h)!=sizeof h||!valid(h,len))return false;
  uint32_t left=le(h+32),start=millis();
  auto &d=M5.Display;d.fillScreen(0);d.setCursor(3,8);d.setTextSize(1);
  d.printf("Signed build %lu\nA: install\nB: cancel", (unsigned long)le(h+28));
  if(!digitalRead(37)||!digitalRead(39))return false;
  while(digitalRead(37)){if(!digitalRead(39)||millis()-start>20000||!c.connected())return false;delay(10);}
  delay(60);if(digitalRead(37)||!power())return false;
  esp_ota_handle_t handle;
  if(esp_ota_begin(dst,left,&handle)!=ESP_OK)return false;
  mbedtls_sha256_context ctx;mbedtls_sha256_init(&ctx);
  bool ok=!mbedtls_sha256_starts(&ctx,0);
  while(ok&&left){
    size_t n=left>sizeof buf?sizeof buf:left;
    ok=digitalRead(39)&&millis()-start<150000&&c.readBytes(buf,n)==n&&
       !mbedtls_sha256_update(&ctx,buf,n)&&esp_ota_write(handle,buf,n)==ESP_OK;
    left-=n;
  }
  ok=ok&&!mbedtls_sha256_finish(&ctx,sum)&&!memcmp(sum,h+36,32)&&power();
  mbedtls_sha256_free(&ctx);
  if(!ok){esp_ota_abort(handle);return false;}
  if(esp_ota_end(handle)!=ESP_OK)return false;
  if(!digitalRead(39)||!power())return false;
  return esp_ota_set_boot_partition(dst)==ESP_OK;
}
static const char page[] PROGMEM=R"html(<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><style>body{font:18px system-ui;margin:9%;background:#102329;color:#def}button,input{font:inherit;margin:12px 0;max-width:100%}button{border:none;background:#90dfcb;padding:14px;border-radius:22px}</style><h2>NEXUS · OTA</h2><p>Только M5StickC Plus2. Заряди телефон выше 30% и стик выше 50%.</p><input type=file id=f accept=".nxo"><br><button id=b>Проверить обновление</button><p id=s></p><script>b.onclick=async()=>{let file=f.files[0];if(!file||file.size>2031760)return;if(!confirm('Телефон заряжен выше 30% или на зарядке?'))return;b.disabled=true;s.textContent='Сверь номер на стике. A — установить, B — отменить.';try{let r=await fetch('/ota',{method:'POST',body:file});s.textContent=r.ok?'Передано. Проверь запуск и связь.':'Пакет отклонён.'}catch(e){s.textContent='Нет подтверждения. Проверь стик.'}b.disabled=false}</script>)html";
static void serve(WiFiClient &c){
  c.setTimeout(3500);
  char line[256];uint32_t length=0,started=millis();bool post=false;
  for(int i=0;i<42;i++){
    size_t n=c.readBytesUntil('\n',line,255);if(!n||n>=255||line[n-1]!='\r'||millis()-started>10000)return;line[n-1]=0;
    if(!i){post=!strcmp(line,"POST /ota HTTP/1.1");if(!post&&strcmp(line,"GET / HTTP/1.1"))return;}
    else if(!strncasecmp(line,"Content-Length:",15)){
      if(length)return;char* end;length=strtoul(line+15,&end,10);if(*end||length>0x1f0000+144)return;
    }else if(!strncasecmp(line,"Transfer-Encoding:",18))return;
    if(n!=1)continue;
    if(!post){c.print("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\n\r\n");c.print(page);return;}
    bool ok=length>144&&receive(c,length);
    c.print(ok?"HTTP/1.1 200 OK\r\nConnection: close\r\n\r\ntrial":"HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\nrejected");
    if(ok){delay(600);c.stop();ESP.restart();}return;
  }
}
}
static void otaWatch(){
 using namespace nxota;
 esp_ota_img_states_t state;
 trial=esp_ota_get_state_partition(esp_ota_get_running_partition(),&state)==ESP_OK&&state==ESP_OTA_IMG_PENDING_VERIFY;
 if(!trial)return;
 esp_timer_create_args_t a={};a.callback=[](void*){esp_restart();};a.name="trial";
 if(esp_timer_create(&a,&deadline)!=ESP_OK||esp_timer_start_once(deadline,60000000)!=ESP_OK)reject();
}
static void otaProbe(){
 using namespace nxota;
 if(!trial)return;
 Preferences old;
 if(!old.begin("nx20",true))reject();
 bool intact=old.getString("token","").length()==32&&loadSettings(old.getString("hotspot",""));
 old.end();
 if(!intact)reject();
 float gx=0,gy=0,gz=0;
 if(!M5.Imu.getGyro(&gx,&gy,&gz))reject();
 int16_t samples[256];
 bool mic=M5.Mic.begin()&&M5.Mic.record(samples,256,16000);M5.Mic.end();
 probed=mic&&M5.Imu.isEnabled()&&M5.Display.width()>0&&M5.Display.height()>0&&ESP.getFreeHeap()>48000&&psramFound()&&digitalRead(37)&&digitalRead(39);
 if(!probed)reject();
}
static void otaConfirm(){
 using namespace nxota;
 if(!trial)return;
 if(!probed||!readySettings||!WIFI_SSID[0]||WiFi.getMode()!=WIFI_STA||!target()||!digitalRead(37)||!digitalRead(39)||esp_ota_mark_app_valid_cancel_rollback()!=ESP_OK)reject();
 esp_timer_stop(deadline);trial=false;
}
static void otaPortalIfHeld(){
 using namespace nxota;
 if(trial||digitalRead(39)||!target()||!power())return;
 uint32_t t=millis();while(!digitalRead(39)&&millis()-t<3000)delay(20);
 if(digitalRead(39))return;
 WiFi.persistent(false);WiFi.mode(WIFI_AP);
 char key[17];snprintf(key,sizeof key,"%08lx%08lx",(unsigned long)esp_random(),(unsigned long)esp_random());
 if(!WiFi.softAP("NEXUS-OTA",key,1,0,1)){ESP.restart();return;}
 auto &d=M5.Display;d.setBrightness(125);d.fillScreen(0);d.setTextSize(1);d.setCursor(3,6);
 d.printf("NEXUS-OTA %d\n%s\nhttp://192.168.4.1\nB: exit",NX_RELEASE,key);
 WiFiServer server(80);server.begin();
 while(!digitalRead(39)&&millis()-t<10000)delay(10);
 t=millis();
 while(millis()-t<180000&&digitalRead(39)){
   WiFiClient c=server.accept();if(c){serve(c);delay(50);c.stop();}delay(10);
 }
 ESP.restart();
}
