package cn.crossdesk.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public final class RemoteKeyStateTest {
    private final List<String> events = new ArrayList<>();
    private final RemoteKeyState keys = new RemoteKeyState(
            (code, down) -> events.add(code + (down ? " down" : " up")));

    @Test public void unplugOneKeyboardKeepsModifierHeldBySecondKeyboard() {
        RemoteKeyState.Key first = new RemoteKeyState.Key(2, 57, 1);
        RemoteKeyState.Key second = new RemoteKeyState.Key(3, 58, 2);
        keys.send(first, 18, true, 0);
        keys.send(second, 18, true, 0);
        keys.releaseDevice(2);
        assertTrue(keys.isPressed(18));
        keys.send(second, 18, false, 0);
        assertEquals(List.of("18 down", "18 up"), events);
    }

    @Test public void focusLossReleasesKeysAndInvalidatesRepeats() {
        RemoteKeyState.Key tab = new RemoteKeyState.Key(2, 61, 1);
        Object generation = keys.generation();
        keys.send(tab, 9, true, 0);
        assertTrue(keys.repeat(tab));
        keys.releaseAll();
        assertNotSame(generation, keys.generation());
        assertFalse(keys.repeat(tab));
        keys.send(tab, 9, false, 0);
        assertEquals(List.of("9 down", "9 down", "9 up"), events);
    }

    @Test public void repeatWithoutInitialPressDoesNotHoldRemoteKey() {
        RemoteKeyState.Key tab = new RemoteKeyState.Key(2, 61, 1);
        keys.send(tab, 9, true, 1);
        keys.send(tab, 9, false, 0);
        assertTrue(events.isEmpty());
    }

    @Test public void capsLockIsSentOncePerPressEvenIfTheKeyboardRepeats() {
        RemoteKeyState.Key caps = new RemoteKeyState.Key(2, KeyEvent.KEYCODE_CAPS_LOCK, 58);
        int code = KeyMap.windowsCode(caps.keyCode());
        keys.send(caps, code, true, 0);
        keys.send(caps, code, true, 1);
        assertFalse(keys.repeat(caps));
        keys.send(caps, code, false, 0);
        keys.send(caps, code, true, 0);
        keys.send(caps, code, false, 0);
        assertEquals(List.of("20 down", "20 up", "20 down", "20 up"), events);
    }

    @Test public void shiftAndLetterAreSentInOrder() {
        RemoteKeyState.Key shift = new RemoteKeyState.Key(2, KeyEvent.KEYCODE_SHIFT_LEFT, 42);
        RemoteKeyState.Key letter = new RemoteKeyState.Key(2, KeyEvent.KEYCODE_A, 30);
        int shiftCode = KeyMap.windowsCode(shift.keyCode());
        int letterCode = KeyMap.windowsCode(letter.keyCode());
        keys.send(shift, shiftCode, true, 0);
        keys.send(letter, letterCode, true, 0);
        keys.send(letter, letterCode, false, 0);
        keys.send(shift, shiftCode, false, 0);
        assertEquals(List.of("16 down", "65 down", "65 up", "16 up"), events);
    }
}
