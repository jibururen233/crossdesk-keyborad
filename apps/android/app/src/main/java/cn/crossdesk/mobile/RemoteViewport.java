package cn.crossdesk.mobile;

/** Fits the remote frame and keeps the touch-only menu target outside it. */
final class RemoteViewport {
    record Box(int left, int top, int width, int height) {
        int right() { return left + width; }
        int bottom() { return top + height; }
        long area() { return (long) width * height; }
    }

    private static final Box EMPTY = new Box(0, 0, 0, 0);
    private Box video = EMPTY;
    private Box menu = EMPTY;

    void fit(int width, int height, int frameWidth, int frameHeight, int menuSize, int menuMargin) {
        if (width <= 0 || height <= 0 || frameWidth <= 0 || frameHeight <= 0) {
            video = menu = EMPTY;
            return;
        }

        video = fitVideo(width, height, frameWidth, frameHeight);
        menu = EMPTY;
        int diameter = Math.min(menuSize, Math.min(width, height) - 1);
        if (diameter <= 0) return;
        int margin = Math.min(menuMargin, (Math.min(width, height) - diameter - 1) / 2);
        int required = diameter + 2 * margin;

        if (width - video.right() < required && height - video.bottom() < required) {
            // Leave the smallest usable strip on the edge that costs less picture area.
            Box right = fitVideo(width - required, height, frameWidth, frameHeight);
            Box bottom = fitVideo(width, height - required, frameWidth, frameHeight);
            video = right.area() >= bottom.area() ? right : bottom;
        }
        if (width - video.right() >= required) {
            int left = video.right() + (width - video.right() - diameter) / 2;
            menu = new Box(left, height - diameter - margin, diameter, diameter);
        } else {
            int top = video.bottom() + (height - video.bottom() - diameter) / 2;
            menu = new Box(width - diameter - margin, top, diameter, diameter);
        }
    }

    private static Box fitVideo(int width, int height, int frameWidth, int frameHeight) {
        int fittedWidth = width;
        int fittedHeight = height;
        if ((long) width * frameHeight <= (long) height * frameWidth) {
            fittedHeight = Math.max(1, (int) ((long) width * frameHeight / frameWidth));
        } else {
            fittedWidth = Math.max(1, (int) ((long) height * frameWidth / frameHeight));
        }
        return new Box((width - fittedWidth) / 2, (height - fittedHeight) / 2, fittedWidth, fittedHeight);
    }

    Box videoBounds() { return video; }
    Box menuBounds() { return menu; }
    int left() { return video.left(); }
    int top() { return video.top(); }
    int width() { return video.width(); }
    int height() { return video.height(); }

    boolean contains(float x, float y) {
        return x >= video.left() && x < video.right() && y >= video.top() && y < video.bottom();
    }

    float normalizedX(float x) { return (x - video.left()) / video.width(); }
    float normalizedY(float y) { return (y - video.top()) / video.height(); }
}
