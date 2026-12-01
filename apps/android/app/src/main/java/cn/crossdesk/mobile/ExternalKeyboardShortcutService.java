package cn.crossdesk.mobile;

import android.accessibilityservice.AccessibilityService;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashMap;
import java.util.Map;

/** Routes external keys to the focused remote session before Android handles shortcuts. */
public final class ExternalKeyboardShortcutService extends AccessibilityService
        implements InputManager.InputDeviceListener {
    private record CapturedKey(long downTime, Object generation) {}
    private record RepeatingKey(RemoteKeyState.Key key, CapturedKey press) {}

    // Activity, accessibility and input-device callbacks all run on the main thread.
    private static MainActivity activity;
    private final Map<RemoteKeyState.Key, CapturedKey> captured = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable repeat = this::repeatKey;
    private RepeatingKey repeatingKey;
    private InputManager inputManager;

    static void attach(MainActivity target) {
        activity = target;
    }

    static void detach(MainActivity target) {
        if (activity == target) activity = null;
    }

    @Override protected void onServiceConnected() {
        if (Build.VERSION.SDK_INT < 29) {
            disableSelf();
            return;
        }
        if (inputManager == null) {
            inputManager = getSystemService(InputManager.class);
            inputManager.registerInputDeviceListener(this, null);
        }
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        if (activity == null && captured.isEmpty()) return false;
        int code = KeyMap.windowsCode(event.getKeyCode());
        if (code == 0) return false;

        boolean up = event.getAction() == KeyEvent.ACTION_UP;
        if (!up && event.getAction() != KeyEvent.ACTION_DOWN) return false;
        RemoteKeyState.Key key = RemoteKeyState.Key.from(event);
        CapturedKey previous = captured.get(key);
        if (previous != null && previous.downTime() == event.getDownTime()) {
            if (up) captured.remove(key);
            if (repeatingKey != null && repeatingKey.key().equals(key)) stopRepeat();
            if (activity != null && activity.remoteKeyGeneration() == previous.generation()
                    && (up || activity.canCaptureExternalKey(event, code))) {
                activity.sendRemoteKey(event, code);
            }
            // Android must see both halves of a key press or neither half.
            return true;
        }
        if (up || event.getRepeatCount() != 0) return false;
        captured.remove(key);
        if (activity == null || !isExternalKeyboard(event)
                || !activity.canCaptureExternalKey(event, code)) return false;

        CapturedKey press = new CapturedKey(event.getDownTime(), activity.remoteKeyGeneration());
        captured.put(key, press);
        activity.sendRemoteKey(event, code);
        if (code != KeyMap.CAPS_LOCK && !KeyEvent.isModifierKey(event.getKeyCode())
                && event.getKeyCode() != KeyEvent.KEYCODE_SYSRQ) {
            // Consuming the original key-down prevents Android from synthesizing its repeats.
            stopRepeat();
            repeatingKey = new RepeatingKey(key, press);
            handler.postDelayed(repeat, ViewConfiguration.getKeyRepeatTimeout());
        }
        return true;
    }

    private void repeatKey() {
        RepeatingKey key = repeatingKey;
        if (key != null && activity != null && captured.get(key.key()) == key.press()
                && activity.remoteKeyGeneration() == key.press().generation()
                && activity.repeatExternalKey(key.key())) {
            handler.postDelayed(repeat, ViewConfiguration.getKeyRepeatDelay());
        } else {
            stopRepeat();
        }
    }

    private void stopRepeat() {
        handler.removeCallbacks(repeat);
        repeatingKey = null;
    }

    private static boolean isExternalKeyboard(KeyEvent event) {
        if (Build.VERSION.SDK_INT < 29 || !event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                || (event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0) return false;
        InputDevice device = event.getDevice();
        return device != null && device.isExternal() && !device.isVirtual();
    }

    @Override public void onInputDeviceRemoved(int deviceId) {
        if (repeatingKey != null && repeatingKey.key().deviceId() == deviceId) stopRepeat();
        captured.keySet().removeIf(key -> key.deviceId() == deviceId);
        if (activity != null) activity.releaseExternalKeys(deviceId);
    }

    @Override public void onDestroy() {
        stopRepeat();
        if (inputManager != null) inputManager.unregisterInputDeviceListener(this);
        if (activity != null) {
            Object generation = activity.remoteKeyGeneration();
            if (captured.values().stream().anyMatch(press -> press.generation() == generation)) {
                activity.releaseKeys();
            }
        }
        captured.clear();
        super.onDestroy();
    }

    @Override public void onInputDeviceAdded(int deviceId) {}
    @Override public void onInputDeviceChanged(int deviceId) {}
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
