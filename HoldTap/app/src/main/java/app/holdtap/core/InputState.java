package app.holdtap.core;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Linux multitouch protocol B. No coordinates or keyboard events are retained. */
public final class InputState {
    private static final Pattern EVENT = Pattern.compile(
        "\\b(EV_ABS|EV_SYN)\\s+(\\w+)\\s+([0-9a-fA-F]+)\\s*$");
    private final int[] ids = new int[64];
    private int slot;
    public InputState() { Arrays.fill(ids, -1); }
    /** @return true only when a complete kernel input frame has arrived. */
    public synchronized boolean accept(String line) {
        Matcher m = EVENT.matcher(line);
        if (!m.find()) return false;
        String code = m.group(2);
        int value;
        try { value = (int)Long.parseLong(m.group(3), 16); }
        catch (NumberFormatException e) { throw new IllegalStateException("Некорректное событие сенсора"); }
        if ("SYN_DROPPED".equals(code))
            throw new IllegalStateException("Сенсор потерял события. Скрыть и заново показать кнопку.");
        if ("ABS_MT_SLOT".equals(code)) {
            if (value < 0 || value >= ids.length)
                throw new IllegalStateException("Неподдерживаемый слот сенсора: " + value);
            slot = value;
        } else if ("ABS_MT_TRACKING_ID".equals(code)) {
            if (value < -1) throw new IllegalStateException("Некорректный ID касания");
            ids[slot] = value;
        }
        return "SYN_REPORT".equals(code);
    }
    public synchronized int[] snapshot() {
        int n = 0;
        for (int id : ids) if (id >= 0) n++;
        int[] out = new int[n]; int j = 0;
        for (int id : ids) if (id >= 0) out[j++] = id;
        return out;
    }
}
