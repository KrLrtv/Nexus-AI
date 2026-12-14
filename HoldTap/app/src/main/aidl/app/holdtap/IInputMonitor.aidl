package app.holdtap;
import app.holdtap.IHoldListener;
interface IInputMonitor {
    void start(IHoldListener listener) = 1;
    void stop() = 2;
    void destroy() = 16777114;
}
