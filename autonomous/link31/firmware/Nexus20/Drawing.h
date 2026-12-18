#pragma once
#include <SPI.h>
#include <Adafruit_GFX.h>
class Screen : public Adafruit_GFX {
  static constexpr int CS=5, DC=14, RST=12, BL=27;
  SPISettings settings{27000000,MSBFIRST,SPI_MODE0};
  void open(){SPI.beginTransaction(settings);digitalWrite(CS,LOW);}
  void close(){digitalWrite(CS,HIGH);SPI.endTransaction();}
  void cmd(uint8_t c){digitalWrite(DC,LOW);SPI.transfer(c);digitalWrite(DC,HIGH);}
  void send(uint8_t c,const uint8_t* d=nullptr,int n=0){open();cmd(c);for(int i=0;i<n;i++)SPI.transfer(d[i]);close();}
  void window(int x,int y,int w,int h){
    // ST7789 240x320 controller, centered 135x240 panel, portrait.
    uint16_t x1=x+52,x2=x1+w-1,y1=y+40,y2=y1+h-1;
    cmd(0x2a);SPI.transfer16(x1);SPI.transfer16(x2);cmd(0x2b);SPI.transfer16(y1);SPI.transfer16(y2);cmd(0x2c);
  }
public:
  Screen():Adafruit_GFX(135,240){}
  void begin(){pinMode(4,OUTPUT);digitalWrite(4,HIGH);for(int p:{CS,DC,RST,BL})pinMode(p,OUTPUT);
    digitalWrite(BL,LOW);digitalWrite(CS,HIGH);digitalWrite(RST,HIGH);delay(5);digitalWrite(RST,LOW);delay(20);digitalWrite(RST,HIGH);delay(120);
    SPI.begin(13,-1,15,CS);send(0x01);delay(150);send(0x11);delay(120);uint8_t fmt=0x55,mad=0x00;send(0x3a,&fmt,1);send(0x36,&mad,1);send(0x21);send(0x13);send(0x29);delay(20);fillScreen(0);digitalWrite(BL,HIGH);
  }
  void drawPixel(int16_t x,int16_t y,uint16_t c)override{fillRect(x,y,1,1,c);}
  void fillRect(int16_t x,int16_t y,int16_t w,int16_t h,uint16_t c)override{
    int x0=max(0,int(x)),y0=max(0,int(y)),x1=min(135,int(x)+w),y1=min(240,int(y)+h);if(x1<=x0||y1<=y0)return;
    open();window(x0,y0,x1-x0,y1-y0);for(int i=0;i<(x1-x0)*(y1-y0);++i)SPI.transfer16(c);close();
  }
  void drawFastHLine(int16_t x,int16_t y,int16_t w,uint16_t c) override{fillRect(x,y,w,1,c);}
  void drawFastVLine(int16_t x,int16_t y,int16_t h,uint16_t c) override{fillRect(x,y,1,h,c);}
};
static const uint8_t ruFont[][7]={
 {14,17,17,31,17,17,17},{31,16,16,30,17,17,30},{30,17,17,30,17,17,30},{31,16,16,16,16,16,16},
 {6,10,10,10,10,31,17},{31,16,16,30,16,16,31},{21,21,21,14,21,21,21},{14,17,1,6,1,17,14},
 {17,17,19,21,25,17,17},{10,4,17,19,21,25,17},{17,18,20,24,20,18,17},{7,9,9,9,9,9,17},
 {17,27,21,21,17,17,17},{17,17,17,31,17,17,17},{14,17,17,17,17,17,14},{31,17,17,17,17,17,17},
 {30,17,17,30,16,16,16},{14,17,16,16,16,17,14},{31,4,4,4,4,4,4},{17,17,17,15,1,17,14},
 {4,14,21,21,14,4,4},{17,17,10,4,10,17,17},{18,18,18,18,18,31,1},{17,17,17,15,1,1,1},
 {21,21,21,21,21,21,31},{21,21,21,21,21,31,1},{24,8,8,14,9,9,14},{17,17,17,29,21,21,29},
 {16,16,16,30,17,17,30},{14,17,1,7,1,17,14},{18,21,21,29,21,21,18},{15,17,17,15,5,9,17},
 {10,31,16,30,16,16,31}
};
