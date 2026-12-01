package cn.crossdesk.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class RemoteViewportTest {
    private final RemoteViewport viewport = new RemoteViewport();

    @Test public void portraitFitsTheWholeDesktopAndUsesTheBottomBlackBar() {
        viewport.fit(1080, 1920, 1920, 1080, 48, 4);
        assertEquals(new RemoteViewport.Box(0, 656, 1080, 607), viewport.videoBounds());
        assertTrue(viewport.menuBounds().top() >= viewport.videoBounds().bottom());
        assertFalse(viewport.contains(540, 200));
        assertTrue(viewport.contains(0, 656));
        assertFalse(viewport.contains(1080, 1263));
        assertEquals(.5f, viewport.normalizedX(540), .0001f);
        assertEquals(.5f, viewport.normalizedY(959.5f), .0001f);
    }

    @Test public void wideLandscapeUsesTheRightBlackBarWithoutDownscaling() {
        viewport.fit(2400, 1080, 1920, 1080, 48, 4);
        assertEquals(new RemoteViewport.Box(240, 0, 1920, 1080), viewport.videoBounds());
        assertEquals(new RemoteViewport.Box(2256, 1028, 48, 48), viewport.menuBounds());
    }

    @Test public void aNarrowLetterboxCanReuseBothMarginsWithoutDownscaling() {
        viewport.fit(1990, 1080, 1920, 1080, 48, 4);
        assertEquals(new RemoteViewport.Box(7, 0, 1920, 1080), viewport.videoBounds());
        assertTrue(viewport.menuBounds().left() >= viewport.videoBounds().right());
    }

    @Test public void exactLandscapeAspectReservesTheEdgeThatCostsLessVideoArea() {
        viewport.fit(1920, 1080, 1920, 1080, 48, 4);
        assertEquals(new RemoteViewport.Box(0, 16, 1864, 1048), viewport.videoBounds());
        assertEquals(new RemoteViewport.Box(1868, 1028, 48, 48), viewport.menuBounds());
    }

    @Test public void exactPortraitAspectReservesTheBottomEdge() {
        viewport.fit(1080, 1920, 1080, 1920, 48, 4);
        assertEquals(new RemoteViewport.Box(16, 0, 1048, 1864), viewport.videoBounds());
        assertEquals(new RemoteViewport.Box(1028, 1868, 48, 48), viewport.menuBounds());
    }

    @Test public void pictureInPictureCanFillTheMatchingBoundsWithoutAMenuTarget() {
        viewport.fit(320, 180, 1920, 1080, 0, 0);
        assertEquals(new RemoteViewport.Box(0, 0, 320, 180), viewport.videoBounds());
        assertEquals(0, viewport.menuBounds().width());
    }

    @Test public void tinyWindowsKeepBothTargetsInBoundsAndDisjoint() {
        for (int width = 2; width < 20; width++) {
            for (int height = 2; height < 20; height++) {
                viewport.fit(width, height, 1920, 1080, 48, 4);
                RemoteViewport.Box video = viewport.videoBounds(), menu = viewport.menuBounds();
                assertTrue(menu.width() > 0 && video.width() > 0 && video.height() > 0);
                assertTrue(menu.left() >= video.right() || menu.top() >= video.bottom());
                assertTrue(video.right() <= width && menu.right() <= width);
                assertTrue(video.bottom() <= height && menu.bottom() <= height);
            }
        }
    }
}
