package app.nexus.mobile;
import static app.nexus.mobile.Protocol.Problem;
import java.util.ArrayList;
import java.util.List;

public final class ProbeCheck {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        List<Integer> speeds=new ArrayList<>();
        int normal=UsbProbe.check(rate->{speeds.add(rate);return rate;});
        ok(normal==115200&&speeds.size()==1);
        speeds.clear();
        int fallback=UsbProbe.check(rate->{
            speeds.add(rate);
            if(rate==115200)throw new UsbProbe.Timeout(19,-1);
            return rate;
        });
        ok(fallback==57600&&speeds.equals(List.of(115200,57600)));
        speeds.clear();
        try{
            UsbProbe.check(rate->{speeds.add(rate);throw new UsbProbe.Timeout(10,-1);});
            throw new AssertionError();
        }catch(UsbProbe.Timeout failure){
            ok(speeds.size()==2&&failure.getMessage().contains("USB 0A"));
        }
        speeds.clear();
        try{
            UsbProbe.check(rate->{speeds.add(rate);throw new Problem("protected");});
            throw new AssertionError();
        }catch(Problem failure){ok(speeds.size()==1&&failure.getMessage().equals("protected"));}
        ok(UsbProbe.report(new UsbProbe.Timeout(3,19),true,115200).getMessage().contains("блок 20"));
        ok(UsbProbe.report(new UsbProbe.Timeout(19,-1),false,57600).getMessage().contains("не начиналась"));
        System.out.println("PASS normal, fallback, double timeout, blocked, page and state messages");
    }
}