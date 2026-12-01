package cn.crossdesk.mobile;

import android.view.KeyEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

final class RemoteKeyState {
    record Key(int deviceId, int keyCode, int scanCode) {
        static Key from(KeyEvent event) {
            return new Key(event.getDeviceId(), event.getKeyCode(), event.getScanCode());
        }
    }

    private final Map<Key, Integer> pressed = new HashMap<>();
    private final BiConsumer<Integer, Boolean> sender;
    private Object generation = new Object();

    RemoteKeyState(BiConsumer<Integer, Boolean> sender) {
        this.sender = sender;
    }

    Object generation() {
        return generation;
    }

    boolean isPressed(int code) {
        return pressed.containsValue(code);
    }

    boolean repeat(Key key) {
        Integer code = pressed.get(key);
        if (code == null || code == KeyMap.CAPS_LOCK) return false;
        sender.accept(code, true);
        return true;
    }

    void send(Key key, int code, boolean down, int repeatCount) {
        if (down) {
            if (repeatCount > 0) {
                repeat(key);
            } else if (!pressed.containsKey(key)) {
                boolean first = !isPressed(code);
                pressed.put(key, code);
                if (first) sender.accept(code, true);
            }
        } else {
            Integer released = pressed.remove(key);
            if (released != null && !isPressed(released)) sender.accept(released, false);
        }
    }

    void releaseDevice(int deviceId) {
        Set<Integer> released = new HashSet<>();
        Iterator<Map.Entry<Key, Integer>> keys = pressed.entrySet().iterator();
        while (keys.hasNext()) {
            Map.Entry<Key, Integer> entry = keys.next();
            if (entry.getKey().deviceId() == deviceId) {
                released.add(entry.getValue());
                keys.remove();
            }
        }
        for (int code : released) {
            if (!isPressed(code)) sender.accept(code, false);
        }
    }

    void releaseAll() {
        for (int code : new HashSet<>(pressed.values())) sender.accept(code, false);
        pressed.clear();
        generation = new Object();
    }
}
