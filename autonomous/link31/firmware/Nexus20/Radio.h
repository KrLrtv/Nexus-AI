#pragma once
#include <BLEDevice.h>
#include <BLEServer.h>
#include <mbedtls/md.h>
#include <esp32-hal-rmt.h>
#include "Profile.h"
#include "Version.h"
namespace radio3 {
static uint8_t sentCount=0;
static const char service[]="d9781200-23c1-4f15-9b05-30504e455855";
static const char hello[]="d9781201-23c1-4f15-9b05-30504e455855";
static const char command[]="d9781202-23c1-4f15-9b05-30504e455855";
static const char result[]="d9781203-23c1-4f15-9b05-30504e455855";
static uint8_t key[32],nonce[12],reply[20],gyro[7];
static portMUX_TYPE mux=portMUX_INITIALIZER_UNLOCKED;
static uint32_t when=0,pending=0,lastIr=0;
static bool issued=false,irReady=false;
static void capture(float x,float y,float z){
  int16_t v[]={int16_t(lroundf(x*10)),int16_t(lroundf(y*10)),int16_t(lroundf(z*10))};
  uint32_t now=millis();
  portENTER_CRITICAL(&mux);
  gyro[0]++;memcpy(gyro+1,v,6);when=now;
  portEXIT_CRITICAL(&mux);
}
static bool mac(uint8_t purpose,const uint8_t* addr,int len,uint8_t* out){
  uint8_t data[21];data[0]=purpose;memcpy(data+1,nonce,12);
  if(len)memcpy(data+13,addr,len);
  return mbedtls_md_hmac(mbedtls_md_info_from_type(MBEDTLS_MD_SHA256),key,32,data,13+len,out)==0;
}
static bool transmit(const uint8_t* b){
  if(!irReady||!digitalRead(39)||!digitalRead(37)||(lastIr&&millis()-lastIr<1300))return false;
  const uint16_t nec[]={32,uint16_t(b[0]==3?4500:9000),4500,560,560,1690,0};
  const uint16_t jvc[]={16,8416,4208,526,526,1578,0};
  const uint16_t* p=b[0]==5?profile:b[0]==4?jvc:nec;
  if(b[0]==5&&(!(profileTag[0]|profileTag[1]|profileTag[2])||memcmp(b+5,profileTag,3)))return false;
  unsigned bits=p[0];if(bits<8||bits>32)return false;
  lastIr=millis();
  rmt_data_t frame[34]={};
  for(unsigned n=0;n<bits+2;n++){
    frame[n].level0=1;frame[n].level1=0;
    frame[n].duration0=n==0?p[1]:p[3];
    frame[n].duration1=n==0?p[2]:p[4];
    if(n&&n<=bits){
      unsigned k=n-1;
      if((b[1+k/8]>>(p[6]?7-k%8:k%8))&1)frame[n].duration1=p[5];
    }
  }
  bool ok=rmtWrite(19,frame,bits+2,200);
  if(ok)sentCount++;
  return ok;
}
struct Handler:BLECharacteristicCallbacks {
  BLECharacteristic *first=nullptr;
  void onRead(BLECharacteristic* c) override{
    if(c!=first){c->setValue(reply,20);return;}
    uint8_t data[20]={},h[32];
    esp_fill_random(nonce,12);memcpy(data,nonce,12);memset(reply,0,20);
    issued=mac(1,nullptr,0,h);pending=millis();
    if(issued)memcpy(data+12,h,8);
    c->setValue(data,20);
  }
  void onWrite(BLECharacteristic* c) override{
    bool valid=issued;issued=false;memset(reply,0,20);
    if(!valid||millis()-pending>5000||c->getLength()!=20)return;
    uint8_t *b=c->getData(),h[32];
    if(!mac(2,b,8,h))return;
    uint8_t mismatch=0;for(int i=0;i<12;i++)mismatch|=h[i]^b[8+i];
    if(mismatch||(b[0]!=5&&(b[5]||b[6]||b[7])))return;
    uint8_t data[8]={};
    if(b[0]==1){
      uint32_t t;
      portENTER_CRITICAL(&mux);memcpy(data+1,gyro,7);t=when;portEXIT_CRITICAL(&mux);
      data[0]=(t&&millis()-t<1200)?1:4;
    }else if(b[0]==7){
      data[0]=7;data[1]=NX_RELEASE&255;data[2]=NX_RELEASE>>8;
      data[3]=sentCount;data[4]=irReady?1:0;memcpy(data+5,profileTag,3);
    }else if(((b[0]==2||b[0]==3)&&uint8_t(b[3]^b[4])==255)||(b[0]==4&&!b[3]&&!b[4])||b[0]==5){
      data[0]=transmit(b)?2:3;
    }else return;
    if(!mac(3,b,8,h))return;
    for(int i=0;i<8;i++)reply[i]=data[i]^h[i];
    if(!mac(4,reply,8,h)){memset(reply,0,20);return;}
    memcpy(reply+8,h,12);
  }
};
static Handler handler;
static void start(){
  JsonDocument cfg;
  if(deserializeJson(cfg,settings.getString("hotspot","")))return;
  String k=cfg["ble"]|"";if(k.length()!=32)return;
  memcpy(key,k.c_str(),32);
  if(!BLEDevice::init("NEXUS Plus2"))return;
  auto s=BLEDevice::createServer();if(!s)return;
  s->advertiseOnDisconnect(true);
  auto svc=s->createService(service);if(!svc)return;
  handler.first=svc->createCharacteristic(hello,BLECharacteristic::PROPERTY_READ);
  auto tx=svc->createCharacteristic(command,BLECharacteristic::PROPERTY_WRITE);
  auto rx=svc->createCharacteristic(result,BLECharacteristic::PROPERTY_READ);
  if(!handler.first||!tx||!rx)return;
  handler.first->setCallbacks(&handler);tx->setCallbacks(&handler);rx->setCallbacks(&handler);
  irReady=rmtInit(19,RMT_TX_MODE,RMT_MEM_NUM_BLOCKS_1,1000000)&&rmtSetEOT(19,0)&&rmtSetCarrier(19,true,false,38000,0.33f);
  svc->start();
  auto adv=BLEDevice::getAdvertising();adv->addServiceUUID(service);adv->setScanResponse(true);
  BLEDevice::startAdvertising();
}
}
