package app.nexus.lab;
public class SceneCheck {
 public static void main(String[] args)throws Exception{
 for(int i=1;i<=202;i++){
 Agent a=new Agent();
 for(int k=0;k<2;k++){
 if(a.scenes.length()!=0)throw new Error();
 a.local(i>101?"Включи ТВ":"Выключи ТВ",null);
 a=new Agent(a.save());
 a.local("Лампа "+((i-1)%101)+"%",null);
 }
 a=new Agent(a.save());
 if(a.scenes.length()!=1||!a.contains(a.scenes,i))throw new Error();
 a.rig.power=i<=101;a.rig.ble=false;a.play(i);
 if(a.rig.power!=(i<=101))throw new Error();
 a.rig.ble=true;a.local("Сцена "+i,null);
 if(a.rig.power!=(i>101)||(a.rig.lamp?a.rig.brightness:0)!=(i-1)%101)throw new Error();
 }
 System.out.println("202 scene combinations OK");
 }
}
