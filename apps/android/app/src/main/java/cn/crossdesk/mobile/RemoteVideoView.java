package cn.crossdesk.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.GestureDetector;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.PointerIcon;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import java.util.function.Consumer;

@android.annotation.SuppressLint("ViewConstructor") // Constructed only with a live session, never from XML.
final class RemoteVideoView extends FrameLayout implements SurfaceHolder.Callback {
    private final SurfaceView video;
    private final Cursor cursor;
    private final NativeSession session;
    final RemoteMouseInput mouseInput;
    Runnable remoteFocusChanged;
    private Consumer<RemoteViewport.Box> menuBoundsChanged;
    private final GestureDetector gestures;
    private final RemoteViewport viewport = new RemoteViewport();
    private boolean pictureInPicture;
    private int frameWidth = 16, frameHeight = 9;
    private float x = .5f, y = .5f, scrollY;
    private boolean dragging, twoFinger, relative;
    private float lastX,lastY;
    private long touchRevision;
    private boolean suppressPointerGesture;
    void setRelative(boolean value) { releaseMouse(); relative=value; }
    void setPictureInPicture(boolean value) {
        if(pictureInPicture==value)return;
        releaseMouse();pictureInPicture=value;cursor.setVisibility(value?GONE:VISIBLE);fit();
    }
    Rect pictureInPictureBounds() {
        Rect bounds=new Rect();video.getGlobalVisibleRect(bounds);return bounds;
    }
    void releaseMouse() { mouseInput.releaseAll(); dragging=false; suppressPointerGesture=true; }
    private boolean suppressPointerGesture() {
        return suppressPointerGesture || mouseInput.hasVirtualButton() || touchRevision != mouseInput.revision();
    }
    RemoteVideoView(Context context, NativeSession session) {
        super(context); this.session = session;
        mouseInput = new RemoteMouseInput(this::sendMouse);
        mouseInput.relativeMotion = this::moveRelative;
        setBackgroundColor(Color.BLACK);
        video = new SurfaceView(context); video.getHolder().addCallback(this);
        addView(video, new LayoutParams(1, 1, android.view.Gravity.CENTER));
        cursor = new Cursor(context);
        // Keep input in container coordinates so transforms never move its hit area.
        addView(cursor, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return point(e); }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (!twoFinger && !suppressPointerGesture() && point(e)) cursor.performClick(); return true;
            }
            @Override public void onLongPress(MotionEvent e) { if (!twoFinger && !dragging && !suppressPointerGesture() && point(e)) click(3, 4); }
            @Override public boolean onScroll(MotionEvent first, MotionEvent current, float dx, float dy) {
                if (twoFinger) return true;
                if (!usesRelativeMotion(current) && !dragging && !suppressPointerGesture()) {
                    if (!point(first)) return true;
                    mouseInput.gestureLeft(true); dragging = true;
                }
                point(current); return true;
            }
        });
        // Let the remote desktop detect double-clicks; the default listener consumes the second tap.
        gestures.setOnDoubleTapListener(null);
        cursor.setOnGenericMotionListener((v, event) -> {
            if (isScrollEvent(event)) return forwardScroll(event);
            return !pictureInPicture && mouseInput.moveAt(viewport, event.getX(), event.getY());
        });
        setContentDescription(context.getString(R.string.fixed_remote_view_description));
    }
    void videoSize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        frameWidth = width; frameHeight = height; fit();
    }
    void setMenuBoundsListener(Consumer<RemoteViewport.Box> changed) {
        menuBoundsChanged = changed;
        changed.accept(viewport.menuBounds());
    }
    static Rect previewCrop(int width,int height){
        int w=width,h=height;
        if((long)width*RemotePreviewStore.HEIGHT>(long)height*RemotePreviewStore.WIDTH)w=Math.max(1,height*RemotePreviewStore.WIDTH/RemotePreviewStore.HEIGHT);
        else h=Math.max(1,width*RemotePreviewStore.HEIGHT/RemotePreviewStore.WIDTH);
        return new Rect((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);
    }
    void capturePreview(java.util.function.Consumer<Bitmap> completion){
        // Copy only the decoded-video Surface, excluding cursor, controls, keyboard and black margins.
        if(!isAttachedToWindow()||!video.getHolder().getSurface().isValid()){completion.accept(null);return;}
        Bitmap image=Bitmap.createBitmap(RemotePreviewStore.WIDTH,RemotePreviewStore.HEIGHT,Bitmap.Config.ARGB_8888);
        try{
            PixelCopy.request(video.getHolder().getSurface(),previewCrop(frameWidth,frameHeight),image,result->{
                if(result==PixelCopy.SUCCESS)completion.accept(image);else{image.recycle();completion.accept(null);}
            },new Handler(Looper.getMainLooper()));
        }catch(IllegalArgumentException error){image.recycle();completion.accept(null);}
    }
    private void fit() {
        if (getWidth() == 0 || getHeight() == 0) return;
        RemoteViewport.Box previousVideo = viewport.videoBounds(), previousMenu = viewport.menuBounds();
        float density = getResources().getDisplayMetrics().density;
        viewport.fit(getWidth(), getHeight(), frameWidth, frameHeight,
                pictureInPicture ? 0 : Math.round(48 * density), Math.round(4 * density));
        RemoteViewport.Box bounds = viewport.videoBounds();
        if (!bounds.equals(previousVideo)) {
            LayoutParams layout = new LayoutParams(bounds.width(), bounds.height(),
                    android.view.Gravity.TOP | android.view.Gravity.LEFT);
            layout.leftMargin = bounds.left();
            layout.topMargin = bounds.top();
            video.setLayoutParams(layout);
        }
        if (menuBoundsChanged != null && !previousMenu.equals(viewport.menuBounds())) {
            menuBoundsChanged.accept(viewport.menuBounds());
        }
        mouseInput.viewportWidth = bounds.width();
        mouseInput.viewportHeight = bounds.height();
        cursor.invalidate();
    }
    private void sendMouse(float x, float y, int flag, int wheel) {
        this.x = x; this.y = y;
        if((flag==1||flag==3||flag==5)&&remoteFocusChanged!=null)remoteFocusChanged.run();
        session.pointer(x,y,flag,wheel);
        cursor.invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { post(this::fit); }
    private void moveRelative(float dx, float dy) {
        if (pictureInPicture || viewport.width() <= 0 || viewport.height() <= 0) return;
        if (!Float.isFinite(dx) || !Float.isFinite(dy) || (dx == 0 && dy == 0)) return;
        float nextX = Math.max(0, Math.min(1, x + dx / viewport.width()));
        float nextY = Math.max(0, Math.min(1, y + dy / viewport.height()));
        mouseInput.move(nextX, nextY);
    }
    private boolean usesRelativeMotion(MotionEvent event) {
        return relative && !isHardwareMouse(event);
    }
    static boolean isHardwareMouse(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)
                || event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
                || event.isFromSource(InputDevice.SOURCE_TOUCHPAD)
                || event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return true;
        InputDevice device = event.getDevice();
        return device != null && hasMouseSource(device);
    }
    private static boolean hasMouseSource(InputDevice device) {
        return device.supportsSource(InputDevice.SOURCE_MOUSE)
                || device.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE)
                || device.supportsSource(InputDevice.SOURCE_TOUCHPAD);
    }
    private static boolean isScrollEvent(MotionEvent event) {
        return event.getActionMasked() == MotionEvent.ACTION_SCROLL
                || Build.VERSION.SDK_INT >= 34
                && event.getClassification() == MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE;
    }
    private boolean forwardScroll(MotionEvent event) {
        if (pictureInPicture) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL);
            float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (horizontal == 0 && vertical == 0) vertical = event.getAxisValue(MotionEvent.AXIS_SCROLL);
            if (horizontal == 0 && vertical == 0) return false;
            boolean hasPointerPosition = event.isFromSource(InputDevice.SOURCE_CLASS_POINTER);
            float px = hasPointerPosition ? event.getX() : viewport.left() + x * viewport.width();
            float py = hasPointerPosition ? event.getY() : viewport.top() + y * viewport.height();
            if (!viewport.contains(px, py)) return false;
            return mouseInput.scrollAt(viewport, event.getDeviceId(), px, py, horizontal, vertical);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float horizontal = gestureDistance(event, MotionEvent.AXIS_GESTURE_SCROLL_X_DISTANCE);
            float vertical = gestureDistance(event, MotionEvent.AXIS_GESTURE_SCROLL_Y_DISTANCE);
            ViewConfiguration config = ViewConfiguration.get(getContext());
            mouseInput.scrollAt(viewport, event.getDeviceId(), viewport.left() + x * viewport.width(),
                    viewport.top() + y * viewport.height(),
                    horizontal / Math.max(1, config.getScaledHorizontalScrollFactor()),
                    -vertical / Math.max(1, config.getScaledVerticalScrollFactor()));
        }
        return true;
    }
    private static float gestureDistance(MotionEvent event, int axis) {
        float distance = event.getAxisValue(axis);
        for (int i = 0; i < event.getHistorySize(); i++) distance += event.getHistoricalAxisValue(axis, i);
        return distance;
    }
    private boolean point(MotionEvent e) {
        float px=e.getX(),py=e.getY();
        if (isHardwareMouse(e)) return mouseInput.moveAt(viewport, px, py);
        boolean touchpad = relative;
        if (!touchpad && !viewport.contains(px,py)) return false;
        if(touchpad){
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
                moveRelative(px-lastX,py-lastY);
                lastX=px;lastY=py;
                return true;
            }
        }else{
            x=viewport.normalizedX(px);
            y=viewport.normalizedY(py);
        }
        lastX=px;lastY=py;
        mouseInput.move(x,y); cursor.invalidate();
        return true;
    }
    private void click(int down, int up) { mouseInput.click(down,up); }
    private boolean touch(MotionEvent e) {
        int action = e.getActionMasked();
        if (isScrollEvent(e)) return forwardScroll(e);
        if (isHardwareMouse(e) && (e.getPointerCount() > 1 || Build.VERSION.SDK_INT >= 34
                && e.getClassification() == MotionEvent.CLASSIFICATION_PINCH)) {
            if (dragging) { mouseInput.gestureLeft(false); dragging = false; }
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            if (!viewport.contains(e.getX(), e.getY())) return false;
            twoFinger = false;
            touchRevision = mouseInput.revision();
            suppressPointerGesture = mouseInput.hasVirtualButton();
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (dragging) { mouseInput.gestureLeft(false); dragging = false; }
            twoFinger = true;
            MotionEvent cancel = MotionEvent.obtain(e); cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel); cancel.recycle();
        }
        if (twoFinger && e.getPointerCount() >= 2 && (action == MotionEvent.ACTION_MOVE ||
                action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP)) {
            updateTwoFingers(e);
        } else if (!twoFinger) {
            if ((e.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0 && action == MotionEvent.ACTION_DOWN) {
                if (point(e)) click(3,4); return true;
            }
            gestures.onTouchEvent(e);
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) mouseInput.gestureLeft(false);
            dragging = false;
        }
        return true;
    }
    private void updateTwoFingers(MotionEvent event) {
        int action = event.getActionMasked();
        int lifted = action == MotionEvent.ACTION_POINTER_UP ? event.getActionIndex() : -1;
        int count = event.getPointerCount() - (lifted >= 0 ? 1 : 0);
        float focusX = 0, focusY = 0;
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (i == lifted) continue;
            focusX += event.getX(i);
            focusY += event.getY(i);
        }
        focusX /= count;
        focusY /= count;
        if (action != MotionEvent.ACTION_MOVE) {
            scrollY = focusY;
        } else if (!mouseInput.hasVirtualButton() && viewport.contains(focusX, focusY)) {
            float delta = focusY - scrollY;
            if (Math.abs(delta) > 16 * getResources().getDisplayMetrics().density) {
                mouseInput.scroll(delta > 0 ? 1 : -1);
                scrollY = focusY;
            }
        }
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    @Override public void surfaceCreated(SurfaceHolder holder) { session.surface(holder.getSurface()); }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) { }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { releaseMouse(); session.surface(null); }
    @Override protected void onDetachedFromWindow() {
        releaseMouse();
        super.onDetachedFromWindow();
    }
    private final class Cursor extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        private final float arrowWidth = 12, arrowHeight = 15;
        Cursor(Context context) {
            super(context); setClickable(true); setContentDescription(L10n.tr("远程桌面触控区域"));
            // Match the iOS RemoteCursorArrowShape in density-independent units.
            arrow.moveTo(arrowWidth*.08f,arrowHeight*.04f);
            arrow.lineTo(arrowWidth*.08f,arrowHeight*.78f);
            arrow.lineTo(arrowWidth*.34f,arrowHeight*.60f);
            arrow.lineTo(arrowWidth*.55f,arrowHeight*.94f);
            arrow.lineTo(arrowWidth*.73f,arrowHeight*.84f);
            arrow.lineTo(arrowWidth*.52f,arrowHeight*.51f);
            arrow.lineTo(arrowWidth*.88f,arrowHeight*.49f);
            arrow.close();
        }
        // GestureDetector calls performClick only after resolving tap vs drag/long press.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent event) { return touch(event); }
        @Override public PointerIcon onResolvePointerIcon(MotionEvent event, int index) {
            if (!pictureInPicture && hasWindowFocus() && event.isFromSource(InputDevice.SOURCE_MOUSE)
                    && viewport.contains(event.getX(index), event.getY(index))) {
                return PointerIcon.getSystemIcon(getContext(), PointerIcon.TYPE_NULL);
            }
            return super.onResolvePointerIcon(event, index);
        }
        @Override public boolean performClick() { super.performClick(); click(1, 2); return true; }
        @Override protected void onDraw(Canvas canvas) {
            RemoteViewport.Box bounds = viewport.videoBounds();
            int saved=canvas.save();
            canvas.clipRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom());
            canvas.translate(viewport.left()+x*viewport.width(),viewport.top()+y*viewport.height());
            float density=getResources().getDisplayMetrics().density;canvas.scale(density,density);
            // Anchor the arrow tip to the same normalized coordinate sent to the desktop.
            canvas.translate(-arrowWidth*.08f,-arrowHeight*.04f);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.75f);paint.setColor(Color.BLACK);canvas.drawPath(arrow,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);canvas.drawPath(arrow,paint);
            canvas.restoreToCount(saved);
        }
    }
}
