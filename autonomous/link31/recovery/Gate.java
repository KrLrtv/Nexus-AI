package app.nexus.recovery;
final class Gate {
 static final String APP="app.nexus.lab",CERT="302ae1859ce92dd3a8a8f6685df43ee4d04f1ba087f14664051db954d9b76e45";
 static String check(String pkg,String signer,String current,long installed,long incoming,boolean recovery){
   if(!APP.equals(pkg))return "Этот файл предназначен для другого приложения.";
   if(!CERT.equals(signer)||!CERT.equals(current))return "Подпись не совпадает с NEXUS Link.";
   if(installed<1)return "Сначала установи NEXUS Link.";
   if(incoming<=installed)return "Нужна более новая версия приложения.";
   if((recovery||incoming==33)&&(incoming!=33||installed!=32))return "Неверная исправительная сборка.";
   return null;
 }
}
