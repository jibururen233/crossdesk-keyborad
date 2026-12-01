package cn.crossdesk.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public final class RemoteMouseWheelTest {
    private record Event(float x, float y, int flag, int ticks) {}

    private final List<Event> events = new ArrayList<>();
    private final RemoteMouseInput mouse = new RemoteMouseInput(
            (x, y, flag, ticks) -> events.add(new Event(x, y, flag, ticks)));
    private final RemoteViewport viewport = new RemoteViewport();

    @Test public void hoverAndScrollTargetThePointerAndKeepTheLayoutFixed() {
        viewport.fit(1000, 800, 1000, 800, 48, 4);
        float px = 600, py = 551;
        float x = viewport.normalizedX(px), y = viewport.normalizedY(py);
        RemoteViewport.Box image = viewport.videoBounds(), menu = viewport.menuBounds();

        assertTrue(mouse.moveAt(viewport, px, py));
        assertTrue(mouse.scrollAt(viewport, 2, px, py, 1, -3));
        assertEquals(List.of(new Event(x, y, 0, 0), new Event(x, y, 0, 0), new Event(x, y, 8, 1),
                new Event(x, y, 7, -3)), events);
        assertEquals(image, viewport.videoBounds());
        assertEquals(menu, viewport.menuBounds());
    }

    @Test public void fractionalWheelStepsAccumulateIndependentlyForEachAxis() {
        viewport.fit(800, 600, 800, 600, 0, 0);
        mouse.scrollAt(viewport, 2, 400, 300, .25f, -.5f);
        assertTrue(events.isEmpty());
        mouse.scrollAt(viewport, 2, 400, 300, .75f, -.5f);
        assertEquals(List.of(new Event(.5f, .5f, 0, 0), new Event(.5f, .5f, 8, 1),
                new Event(.5f, .5f, 7, -1)), events);
    }

    @Test public void letterboxDoesNotScrollAndAnotherMouseDoesNotInheritPartialSteps() {
        viewport.fit(800, 800, 800, 600, 48, 4);
        assertFalse(mouse.scrollAt(viewport, 2, 400, 50, 0, 1));
        mouse.scrollAt(viewport, 2, 400, 400, 0, .5f);
        mouse.scrollAt(viewport, 3, 400, 400, 0, .5f);
        assertTrue(events.isEmpty());
    }

    @Test public void wheelOverTheMenuTargetDoesNotAffectTheRemoteComputer() {
        viewport.fit(1920, 1080, 1920, 1080, 48, 4);
        RemoteViewport.Box menu = viewport.menuBounds();
        assertFalse(mouse.scrollAt(viewport, 2, menu.left() + 5, menu.top() + 5, 0, 3));
        assertTrue(events.isEmpty());
    }
}
