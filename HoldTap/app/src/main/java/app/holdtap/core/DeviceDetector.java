package app.holdtap.core;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DeviceDetector {
    public static final class Device {
        public final String path, name;
        Device(String path, String name) { this.path=path; this.name=name; }
    }
    /** Fail closed instead of guessing when a phone exposes several touchscreens. */
    public static Device select(String dump) {
        Pattern starts = Pattern.compile("(?m)^add device\\s+\\d+:\\s*(/dev/input/event\\d+)\\s*$");
        Matcher m = starts.matcher(dump);
        List<Integer> positions = new ArrayList<>();
        List<Integer> bodies = new ArrayList<>();
        List<String> paths = new ArrayList<>();
        while (m.find()) { positions.add(m.start()); bodies.add(m.end()); paths.add(m.group(1)); }
        List<Device> found = new ArrayList<>();
        for (int i=0;i<paths.size();i++) {
            String s=dump.substring(bodies.get(i),i+1<positions.size()?positions.get(i+1):dump.length());
            if (s.contains("INPUT_PROP_DIRECT") && s.contains("ABS_MT_SLOT")
                    && s.contains("ABS_MT_TRACKING_ID") && s.contains("ABS_MT_POSITION_X")
                    && s.contains("ABS_MT_POSITION_Y")) {
                Matcher name=Pattern.compile("name:\\s*\"([^\"]+)\"").matcher(s);
                found.add(new Device(paths.get(i),name.find()?name.group(1):paths.get(i)));
            }
        }
        if (found.isEmpty()) throw new IllegalStateException(
            "Нет доступного сенсора MT-B. Проверьте Shizuku; прошивка может запрещать чтение /dev/input.");
        if (found.size()>1) throw new IllegalStateException(
            "Найдено несколько сенсорных экранов. Эта версия не выбирает между ними автоматически.");
        return found.get(0);
    }
    private DeviceDetector() {}
}
