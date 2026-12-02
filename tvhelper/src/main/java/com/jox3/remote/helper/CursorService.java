package com.jox3.remote.helper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Puntero en pantalla manejado desde el celular.
 * El celular se conecta por ADB a 127.0.0.1:7788 (adb "tcp:7788") y manda líneas:
 *   m DX DY   mover el puntero (píxeles, relativo)
 *   c         clic donde está el puntero
 *   l         clic largo
 *   s DY      desplazar (como la rueda del mouse)
 *   h         esconder el puntero
 */
public class CursorService extends AccessibilityService {

    static final int PORT = 7788;
    private static final long HIDE_AFTER_MS = 6000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private CursorView view;
    private WindowManager.LayoutParams lp;
    private boolean shown;
    private float x, y;
    private int w, h;
    private float pendingScroll;
    private ServerSocket server;
    private volatile boolean running;

    private final Runnable hide = this::hideCursor;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        Point size = new Point();
        wm.getDefaultDisplay().getRealSize(size);
        w = size.x;
        h = size.y;
        x = w / 2f;
        y = h / 2f;

        view = new CursorView(this, Math.max(28, h / 30));
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;

        running = true;
        Thread t = new Thread(this::serve, "jox3-cursor");
        t.setDaemon(true);
        t.start();
    }

    private void serve() {
        while (running) {
            try {
                server = new ServerSocket(PORT, 2, InetAddress.getByName("127.0.0.1"));
                while (running) {
                    try (Socket s = server.accept();
                         BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
                        s.setTcpNoDelay(true);
                        String line;
                        while ((line = in.readLine()) != null) handle(line.trim());
                    } catch (Exception ignore) {
                    }
                }
            } catch (Exception e) {
                try { Thread.sleep(1000); } catch (InterruptedException ignore) { return; }
            } finally {
                try { if (server != null) server.close(); } catch (Exception ignore) { }
            }
        }
    }

    private void handle(String line) {
        if (line.isEmpty()) return;
        String[] p = line.split(" ");
        try {
            switch (p[0]) {
                case "m": {
                    float dx = Float.parseFloat(p[1]), dy = Float.parseFloat(p[2]);
                    main.post(() -> move(dx, dy));
                    break;
                }
                case "c": main.post(() -> tap(60)); break;
                case "l": main.post(() -> tap(800)); break;
                case "s": {
                    float dy = Float.parseFloat(p[1]);
                    main.post(() -> scroll(dy));
                    break;
                }
                case "h": main.post(this::hideCursor); break;
                default: break;
            }
        } catch (Exception ignore) {
        }
    }

    private void move(float dx, float dy) {
        x = Math.max(0, Math.min(w - 1, x + dx));
        y = Math.max(0, Math.min(h - 1, y + dy));
        showCursor();
    }

    private void showCursor() {
        lp.x = Math.round(x);
        lp.y = Math.round(y);
        try {
            if (!shown) {
                wm.addView(view, lp);
                shown = true;
            } else {
                wm.updateViewLayout(view, lp);
            }
        } catch (Exception ignore) {
        }
        main.removeCallbacks(hide);
        main.postDelayed(hide, HIDE_AFTER_MS);
    }

    private void hideCursor() {
        main.removeCallbacks(hide);
        if (shown) {
            try { wm.removeView(view); } catch (Exception ignore) { }
            shown = false;
        }
    }

    private void tap(long durationMs) {
        showCursor();
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs))
                .build();
        dispatchGesture(g, null, null);
    }

    /** Desplaza arrastrando "con el dedo" desde el puntero; se agrupa para que sea suave. */
    private void scroll(float dy) {
        showCursor();
        pendingScroll += dy;
        if (Math.abs(pendingScroll) < 24) return;
        float dist = Math.max(-h / 2f, Math.min(h / 2f, pendingScroll * 3f));
        pendingScroll = 0;
        float startY = Math.max(10, Math.min(h - 10, y));
        float endY = Math.max(1, Math.min(h - 1, startY + dist));
        Path path = new Path();
        path.moveTo(x, startY);
        path.lineTo(x, endY);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 180))
                .build();
        dispatchGesture(g, null, null);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignore) { }
        hideCursor();
        super.onDestroy();
    }

    /** Flecha blanca con borde negro, la punta en la esquina superior izquierda. */
    static final class CursorView extends View {
        private final int size;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();

        CursorView(Context c, int size) {
            super(c);
            this.size = size;
            fill.setColor(0xFFFFFFFF);
            stroke.setColor(0xFF000000);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(2f, size / 14f));
            stroke.setStrokeJoin(Paint.Join.ROUND);
            float s = size;
            float o = stroke.getStrokeWidth();
            arrow.moveTo(o, o);
            arrow.lineTo(o, s * 0.85f);
            arrow.lineTo(s * 0.25f, s * 0.64f);
            arrow.lineTo(s * 0.42f, s * 0.98f);
            arrow.lineTo(s * 0.56f, s * 0.92f);
            arrow.lineTo(s * 0.40f, s * 0.58f);
            arrow.lineTo(s * 0.70f, s * 0.58f);
            arrow.close();
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(size, size + 2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawPath(arrow, fill);
            canvas.drawPath(arrow, stroke);
        }
    }
}
