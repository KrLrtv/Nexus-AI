package app.holdtap;

import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import app.holdtap.core.DeviceDetector;
import app.holdtap.core.InputState;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs in Shizuku's shell/root UserService, not in the app process. */
public final class InputMonitor extends IInputMonitor.Stub {
    private Session session;
    public InputMonitor() {}
    @Override public synchronized void start(IHoldListener listener) {
        stop();
        if (listener==null) return;
        session=new Session(listener); session.start();
    }
    @Override public synchronized void stop() {
        if (session!=null) { session.close(); session=null; }
    }
    @Override public void destroy() { stop(); System.exit(0); }

    private static final class Session {
        final IHoldListener listener;
        final InputState state=new InputState();
        final AtomicBoolean closed=new AtomicBoolean(false);
        final ScheduledExecutorService clock=Executors.newSingleThreadScheduledExecutor();
        final IBinder.DeathRecipient death=this::close;
        volatile Process process;
        volatile boolean ready;
        private int[] published=new int[0];
        Session(IHoldListener listener) { this.listener=listener; }
        void start() {
            try { listener.asBinder().linkToDeath(death,0); }
            catch (RemoteException e) { close(); return; }
            clock.schedule(() -> { if (!ready) fail("Сенсор не ответил за 5 секунд"); },5,TimeUnit.SECONDS);
            clock.scheduleAtFixedRate(() -> {
                if (closed.get() || !ready) return;
                Process p=process;
                if (p==null || !p.isAlive()) { fail("Чтение сенсора остановилось"); return; }
                emit();
            },80,80,TimeUnit.MILLISECONDS);
            Thread worker=new Thread(this::read,"holdtap-input"); worker.setDaemon(true); worker.start();
        }
        private Process spawn(String... command) throws Exception {
            Process p=new ProcessBuilder(command).redirectErrorStream(true).start();
            synchronized (this) {
                if (closed.get()) { p.destroy(); throw new IllegalStateException("Остановлено"); }
                process=p;
            }
            return p;
        }
        private void read() {
            try {
                Process scan=spawn("/system/bin/getevent","-lp");
                StringBuilder dump=new StringBuilder();
                try (BufferedReader r=reader(scan)) {
                    String line;
                    while ((line=r.readLine())!=null) {
                        if (dump.length()>262144) throw new IllegalStateException("Слишком большой список сенсоров");
                        dump.append(line).append('\n');
                    }
                }
                if (closed.get()) return;
                if (scan.waitFor()!=0) throw new IllegalStateException("getevent недоступен для Shizuku");
                DeviceDetector.Device d=DeviceDetector.select(dump.toString());
                Process p=spawn("/system/bin/getevent","-lq",d.path);
                listener.onReady(d.name+" • "+d.path);
                ready=true;
                try (BufferedReader r=reader(p)) {
                    String line;
                    while (!closed.get() && (line=r.readLine())!=null) {
                        if (line.toLowerCase(java.util.Locale.ROOT).contains("permission denied"))
                            throw new IllegalStateException("Прошивка запрещает Shizuku читать сенсор");
                        if (state.accept(line)) {
                            synchronized(this) { published=state.snapshot(); }
                            emit();
                        }
                    }
                }
                if (!closed.get()) fail("Поток сенсора закрылся");
            } catch (Exception e) {
                if (!closed.get()) fail(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
            } finally { close(); }
        }
        private BufferedReader reader(Process p) {
            return new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8));
        }
        // Serialize IPC from heartbeat + reader. Never publish a half-assembled input frame.
        private synchronized void emit() {
            if (closed.get() || !ready) return;
            try { listener.onState(SystemClock.uptimeMillis(),published.clone()); }
            catch (RemoteException e) { close(); }
        }
        private void fail(String message) {
            if (closed.get()) return;
            try { listener.onError(message); } catch (RemoteException ignored) {}
            close();
        }
        void close() {
            if (!closed.compareAndSet(false,true)) return;
            ready=false;
            clock.shutdownNow();
            Process p;
            synchronized (this) { p=process; process=null; }
            if (p!=null) p.destroy();
            try { listener.asBinder().unlinkToDeath(death,0); } catch (RuntimeException ignored) {}
        }
    }
}
