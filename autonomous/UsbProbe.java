package app.nexus.mobile;

import java.util.Locale;
import static app.nexus.mobile.Protocol.Problem;

/** No write capability here. An installer may call inspect again before writing,
 * but only with the same speed and a new authorization for that board. */
final class UsbProbe {
    static final int NORMAL=115200, SLOW=57600;

    interface Reader<T> {
        T inspect(int speed) throws Exception;
    }

    static <T> T check(Reader<T> reader) throws Exception {
        try {
            return reader.inspect(NORMAL);
        } catch (Timeout first) {
            // Re-open with a fresh ROM sync. Never replay a command in a stale session.
            return reader.inspect(SLOW);
        }
    }

    static final class Timeout extends java.io.IOException {
        Timeout(int operation,int progress){
            super(String.format(Locale.ROOT,"USB %02X · %s · нет полного ответа%s.",
                operation,stage(operation),progress<0?"":" · блок "+(progress+1)));
        }
    }
    static String stage(int op){
        switch(op){
            case 8: return "вход в загрузчик";
            case 10: return "чтение регистра ESP32";
            case 13: return "подключение Flash";
            case 11: return "настройка Flash";
            case 19: return "сверка памяти";
            case 2: return "подготовка записи";
            case 3: return "передача прошивки";
            case 5: case 7: case 6: return "подготовка копирования";
            case 82: return "чтение копии";
            default: return "обмен с ESP32";
        }
    }
    static Problem report(Exception e,boolean started,int speed){
        String details=(e instanceof Timeout||e instanceof Problem)?e.getMessage():"Ошибка обмена по USB.";
        return new Problem(details+" "+speed+" бод. "+(started?
            "Запись могла начаться. Автоповтор отключён. Выполни проверку USB.":
            "В этой операции запись не начиналась. Проверь кабель данных и OTG."));
    }
}
