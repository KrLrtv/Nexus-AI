package app.holdtap.core;

/** Pure-Java safety state machine; every call is confined to the Android main thread. */
public final class HoldGate {
    public enum State { IDLE, WAITING, HOLDING, BLOCKED }
    private State state = State.BLOCKED;
    private long lastFrame = -1, requestedAt, startedAt;
    private int activeId = -1;
    private String reason = "Отпустите все пальцы";
    public State state() { return state; }
    public boolean running() { return state == State.HOLDING; }
    public String reason() { return reason; }
    public void request(long now) {
        if (state != State.IDLE) return;
        if (lastFrame < 0 || now-lastFrame > 400) { block("Нет свежих данных сенсора"); return; }
        state=State.WAITING; requestedAt=now; reason="Проверка удержания";
    }
    public void frame(long now, long sentAt, int[] ids) {
        if (ids == null || ids.length>64 || sentAt>now+50 || now-sentAt>400) {
            block("Задержка данных сенсора"); return;
        }
        if (sentAt<lastFrame) return; // stale IPC callback cannot resurrect a hold
        lastFrame=sentAt;
        if (ids.length==0) {
            if (state==State.HOLDING || state==State.BLOCKED) resetIdle();
            return;
        }
        if (ids.length!=1) { block("Для удержания используйте один палец"); return; }
        if (state==State.WAITING) {
            if (now-requestedAt>350) { block("Касание не подтверждено"); return; }
            activeId=ids[0]; startedAt=now; state=State.HOLDING; reason="Клики";
        } else if (state==State.HOLDING && ids[0]!=activeId) {
            block("Сменилось касание. Отпустите палец");
        }
    }
    public void tick(long now, long maximumHoldMs) {
        if (lastFrame<0 || now-lastFrame>400) { block("Связь с сенсором потеряна"); return; }
        if (state==State.WAITING && now-requestedAt>350) block("Касание не подтверждено");
        if (state==State.HOLDING && now-startedAt>=maximumHoldMs)
            block("Лимит удержания. Отпустите палец");
    }
    public void touchUp() {
        if (state==State.WAITING || state==State.HOLDING) block("Отпустите палец");
    }
    public void block(String why) { state=State.BLOCKED; activeId=-1; reason=why; }
    private void resetIdle() { state=State.IDLE; activeId=-1; reason="Удерживайте круг"; }
}
