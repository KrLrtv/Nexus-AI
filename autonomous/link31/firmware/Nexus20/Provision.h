#pragma once
#include <Preferences.h>
#include <esp_system.h>
static Preferences settings;
static char WIFI_SSID[33]={},WIFI_PASSWORD[64]={},DEVICE_TOKEN[33]={};
static bool readySettings=false;
static bool loadSettings(const String &raw){
  JsonDocument cfg;
  if(deserializeJson(cfg,raw)||!cfg["ssid"].is<const char*>()||!cfg["pass"].is<const char*>())return false;
  String s=cfg["ssid"].as<String>(),p=cfg["pass"].as<String>();
  if(!s.length()||s.length()>32||p.length()<8||p.length()>63)return false;
  strlcpy(WIFI_SSID,s.c_str(),sizeof(WIFI_SSID));strlcpy(WIFI_PASSWORD,p.c_str(),sizeof(WIFI_PASSWORD));return true;
}
static void readSettings(){
  static String msg;static bool skip=false;
  for(int n=0;n<512&&Serial.available();n++){
    int c=Serial.read();
    if(c=='\r'||c<0)continue;
    if(c=='\n'){
      if(!skip&&msg=="N2?")Serial.println("N2 READY PLUS2 3.1.0");
      if(!skip&&msg.startsWith("N2SET ")){
        String raw=msg.substring(6);
        if(readySettings&&loadSettings(raw)&&settings.putString("hotspot",raw.c_str())>0){
          Serial.println("N2 SAVED");Serial.flush();delay(300);ESP.restart();
        }else Serial.println("N2 ERROR");
      }
      msg="";skip=false;
    }else if(msg.length()<900)msg+=char(c);else skip=true;
  }
}
static void startSettings(){
  readySettings=settings.begin("nx20",false);
  if(!readySettings){M5.Display.println("NVS error");while(true)delay(100);}
  String token=settings.getString("token","");
  if(token.length()!=32){
    // Use the hardware RNG with the RF subsystem running.
    WiFi.persistent(false);WiFi.mode(WIFI_STA);
    char id[33];snprintf(id,sizeof(id),"%08x%08x%08x%08x",esp_random(),esp_random(),esp_random(),esp_random());
    token=id;
    if(!settings.putString("token",id)){M5.Display.println("Token error");while(true)delay(100);}
  }
  strlcpy(DEVICE_TOKEN,token.c_str(),sizeof(DEVICE_TOKEN));
  if(!loadSettings(settings.getString("hotspot",""))){
    auto &d=M5.Display;d.fillScreen(0);d.setCursor(6,12);d.setTextColor(0x07ff);d.println("NEXUS  3.1");
    d.setTextColor(0xffff);d.setCursor(6,52);d.println("USB SETUP");
    d.drawString("Настрой Wi-Fi",6,80);d.drawString("в NEXUS на телефоне",6,100);
    while(true){readSettings();delay(5);}
  }
}
