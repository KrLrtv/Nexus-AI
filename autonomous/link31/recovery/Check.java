package app.nexus.recovery;
public final class Check {
 public static void main(String[] args){
  int checks=0;
  for(String name:new String[]{Gate.APP,"app.nexus.mobile","other"})
   for(String cert:new String[]{Gate.CERT,"wrong"})
    for(String old:new String[]{Gate.CERT,"other"})
     for(long current:new long[]{0,7,8,9,10,11,12,13,14,15,29,32,33,32})
      for(long next:new long[]{7,8,12,13,14,15,29,32,33,32})
       for(boolean repair:new boolean[]{false,true}){
        boolean wanted=name.equals("app.nexus.lab")&&cert.equals(Gate.CERT)&&old.equals(Gate.CERT)&&current>0&&current<next&&((!repair&&next!=33)||next==33&&current==32);
        if((Gate.check(name,cert,old,current,next,repair)==null)!=wanted)throw new AssertionError();
        checks++;
       }
  System.out.println("Gate checks passed: "+checks);
 }
}
