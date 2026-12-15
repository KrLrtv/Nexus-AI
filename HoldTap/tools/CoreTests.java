import app.holdtap.core.*;
import java.util.Arrays;

public final class CoreTests {
    private static int checks;
    private static void check(boolean b,String label) {
        checks++; if (!b) throw new AssertionError("FAILED: "+label);
        System.out.println("PASS "+label);
    }
    private static void throwsError(Runnable r,String label) {
        boolean thrown=false; try { r.run(); } catch (IllegalStateException e) { thrown=true; }
        check(thrown,label);
    }
    private static final String SCREEN="add device 1: /dev/input/event3\n"
        +"  name: \"sec_touchscreen\"\n  events:\n"
        +"    ABS (0003): ABS_MT_SLOT : value 0, min 0, max 9\n"
        +"                ABS_MT_TRACKING_ID : value 0\n"
        +"                ABS_MT_POSITION_X : value 0\n"
        +"                ABS_MT_POSITION_Y : value 0\n"
        +"  input props:\n    INPUT_PROP_DIRECT\n";
    public static void main(String[] args) {
        InputState s=new InputState();
        check(s.snapshot().length==0,"initially no physical contacts");
        check(!s.accept("EV_ABS ABS_MT_TRACKING_ID 0000001f"),"no emission before SYN_REPORT");
        check(s.accept("EV_SYN SYN_REPORT 00000000"),"full frame detected");
        check(Arrays.equals(s.snapshot(),new int[]{31}),"first physical finger");
        s.accept("[78826.38] EV_ABS ABS_MT_SLOT 00000001");
        s.accept("[78826.39] EV_ABS ABS_MT_TRACKING_ID 00000020");
        check(Arrays.equals(s.snapshot(),new int[]{31,32}),"two-finger protocol-B sample");
        s.accept("EV_ABS ABS_MT_SLOT 00000000"); s.accept("EV_ABS ABS_MT_TRACKING_ID ffffffff");
        check(Arrays.equals(s.snapshot(),new int[]{32}),"slot zero released");
        s.accept("EV_ABS ABS_MT_SLOT 00000001"); s.accept("EV_ABS ABS_MT_TRACKING_ID ffffffff");
        check(s.snapshot().length==0,"all fingers released");
        check(!s.accept("EV_KEY KEY_VOLUMEUP 00000001"),"hardware keys ignored");
        check(!s.accept("some diagnostic text"),"non-events ignored");
        throwsError(() -> s.accept("EV_SYN SYN_DROPPED 00000000"),"dropped stream fails closed");
        throwsError(() -> s.accept("EV_ABS ABS_MT_SLOT 00000040"),"unsupported slot fails closed");
        throwsError(() -> s.accept("EV_ABS ABS_MT_SLOT ffffffff"),"negative slot fails closed");
        throwsError(() -> s.accept("EV_ABS ABS_MT_TRACKING_ID fffffffe"),"invalid negative ID rejected");
        DeviceDetector.Device d=DeviceDetector.select(SCREEN);
        check(d.path.equals("/dev/input/event3"),"correct touchscreen device path");
        check(d.name.equals("sec_touchscreen"),"correct touchscreen device name");
        String keyboard="add device 2: /dev/input/event8\n name: \"keyboard\"\n KEY (0001): KEY_A\n";
        check(DeviceDetector.select(keyboard+SCREEN).path.equals(d.path),"keyboard excluded");
        throwsError(() -> DeviceDetector.select(keyboard),"no touchscreen rejected");
        throwsError(() -> DeviceDetector.select(SCREEN.replace("INPUT_PROP_DIRECT","INPUT_PROP_POINTER")),"touchpad excluded");
        throwsError(() -> DeviceDetector.select(SCREEN.replace("ABS_MT_SLOT","ABS_X")),"unsupported protocol-A rejected");
        throwsError(() -> DeviceDetector.select(SCREEN+SCREEN.replace("event3","event4")),"ambiguous dual-screen rejected");
        HoldGate g=new HoldGate();
        check(!g.running(),"gate starts stopped");
        g.request(1000); check(g.state()==HoldGate.State.BLOCKED,"cannot start before sensor confirms all-up");
        g.frame(1000,1000,new int[0]); check(g.state()==HoldGate.State.IDLE,"empty frame arms gate");
        g.frame(1010,1010,new int[]{7}); check(!g.running(),"touch elsewhere cannot start clicks");
        g.request(1020); check(g.state()==HoldGate.State.WAITING,"overlay press requests verification");
        g.frame(1030,1030,new int[]{7}); check(g.running(),"physical finger verifies hold");
        g.frame(1050,1050,new int[0]); check(!g.running(),"physical release stops");
        g.frame(1070,1070,new int[]{8}); check(!g.running(),"new physical finger does not restart automatically");
        g.request(1080); g.frame(1090,1090,new int[]{8});
        g.frame(1100,1100,new int[]{8,9}); check(!g.running(),"second finger stops");
        g.frame(1110,1110,new int[]{8}); check(!g.running(),"removing second finger does not resume");
        g.frame(1120,1120,new int[0]); g.request(1130); g.frame(1140,1140,new int[]{10});
        g.frame(1150,1150,new int[]{11}); check(!g.running(),"replacement tracking ID stops");
        g.frame(1160,1160,new int[0]); g.request(1170); g.touchUp();
        g.frame(1180,1180,new int[]{12}); check(!g.running(),"quick release before verification never starts");
        g.frame(2000,2000,new int[0]); g.request(2010); g.frame(2020,2020,new int[]{13});
        g.tick(2421,20000); check(!g.running(),"lost heartbeat stops within 400ms threshold");
        g.frame(3000,3000,new int[0]); g.request(3010); g.frame(3020,3020,new int[]{14});
        g.frame(7900,7900,new int[]{14}); g.tick(8020,5000);
        check(!g.running(),"hold duration cap stops");
        g.request(8030); g.frame(8040,8040,new int[]{14}); check(!g.running(),"duration cap requires full release");
        g.frame(9000,9000,new int[0]); g.request(9010); g.frame(9020,9020,new int[]{15});
        g.frame(9030,9010,new int[0]); check(g.running(),"out-of-order old frame cannot mutate current hold");
        g.frame(9500,9040,new int[]{15}); check(!g.running(),"delayed IPC stops");
        g.frame(10000,10000,new int[0]); g.request(10010); g.frame(10020,10020,new int[]{16});
        g.frame(10030,10100,new int[]{16}); check(!g.running(),"invalid future heartbeat stops");
        g.frame(11000,11000,new int[0]); g.request(11010); g.frame(11300,11300,new int[0]); g.tick(11361,20000);
        check(!g.running() && g.state()==HoldGate.State.BLOCKED,"unverified touch times out");
        g.frame(12000,12000,new int[0]); g.request(12401);
        check(g.state()==HoldGate.State.BLOCKED,"cannot arm with stale monitor");
        g.frame(13000,13000,new int[0]); g.request(13010); g.frame(13020,13020,new int[]{17});
        g.block("screen off"); g.frame(13030,13030,new int[]{17});
        check(!g.running(),"manual interruption cannot resume while finger stays down");
        g.frame(13040,13040,new int[0]); check(g.state()==HoldGate.State.IDLE,"release rearms after interruption");
        TapQuota q=new TapQuota();
        for (int mode : new int[]{0,2,3}) {
            q.begin(mode);
            check(q.canSend(),"mode "+mode+" starts eligible");
            q.completed(); check(q.count()==1,"mode "+mode+" counts first completed tap");
            q.completed(); check(mode==0||mode==3 ? q.canSend():!q.canSend(),"mode "+mode+" after two taps");
            q.completed(); check(mode==0 ? q.canSend():!q.canSend(),"mode "+mode+" after three taps");
            q.completed(); check(mode==0||q.count()==mode,"mode "+mode+" never exceeds its quota");
        }
        q.begin(3); q.completed(); q.begin(2);
        check(q.count()==0 && q.canSend(),"new physical hold resets the quota");
        try {q.begin(8); throw new AssertionError("Invalid mode accepted");}
        catch(IllegalArgumentException expected){check(true,"invalid mode rejected");}
        System.out.println("\n"+checks+" checks passed.");
    }
}
