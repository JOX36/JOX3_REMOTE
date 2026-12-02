package com.jox3.remote.helper;

import android.os.SystemClock;
import android.util.Base64;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/**
 * Servidor de teclas. No se abre como app: el celular lo arranca por ADB con
 *   CLASSPATH=<ruta del APK> app_process /system/bin com.jox3.remote.helper.KeyServer
 * y queda vivo leyendo órdenes por la entrada estándar, una por línea:
 *   k CODIGO   pulsar y soltar una tecla
 *   d CODIGO   mantener presionada      u CODIGO   soltar
 *   t BASE64   escribir texto (UTF-8 en base64)
 *   q          salir
 * Así cada tecla llega al instante (el comando "input keyevent" tarda casi un segundo
 * en un TV box de 2 GB porque arranca un programa nuevo cada vez).
 */
public final class KeyServer {

    private static Object inputManager;
    private static Method injectMethod;

    public static void main(String[] args) {
        try {
            setup();
        } catch (Throwable t) {
            System.out.println("ERROR " + t);
            System.out.flush();
            System.exit(1);
            return;
        }
        System.out.println("READY");
        System.out.flush();

        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                try {
                    char cmd = line.charAt(0);
                    String arg = line.length() > 2 ? line.substring(2).trim() : "";
                    switch (cmd) {
                        case 'k': {
                            int code = Integer.parseInt(arg);
                            key(KeyEvent.ACTION_DOWN, code, 0);
                            key(KeyEvent.ACTION_UP, code, 0);
                            break;
                        }
                        case 'd': key(KeyEvent.ACTION_DOWN, Integer.parseInt(arg), 0); break;
                        case 'r': key(KeyEvent.ACTION_DOWN, Integer.parseInt(arg), 1); break;
                        case 'u': key(KeyEvent.ACTION_UP, Integer.parseInt(arg), 0); break;
                        case 't': text(new String(Base64.decode(arg, Base64.DEFAULT), StandardCharsets.UTF_8)); break;
                        case 'q': System.exit(0); return;
                        default: break;
                    }
                    System.out.println("OK");
                    System.out.flush();
                } catch (Throwable t) {
                    System.out.println("ERROR " + t);
                    System.out.flush();
                }
            }
        } catch (Throwable ignore) {
        }
        System.exit(0);
    }

    private static void setup() throws Exception {
        Class<?> cls;
        Object instance;
        try {
            // Android 14 en adelante.
            cls = Class.forName("android.hardware.input.InputManagerGlobal");
            instance = cls.getDeclaredMethod("getInstance").invoke(null);
        } catch (Throwable notFound) {
            cls = Class.forName("android.hardware.input.InputManager");
            Method gi = cls.getDeclaredMethod("getInstance");
            gi.setAccessible(true);
            instance = gi.invoke(null);
        }
        Method m = cls.getMethod("injectInputEvent", InputEvent.class, int.class);
        m.setAccessible(true);
        inputManager = instance;
        injectMethod = m;
    }

    private static boolean inject(InputEvent e) throws Exception {
        Object r = injectMethod.invoke(inputManager, e, 0 /* asíncrono */);
        return r instanceof Boolean && (Boolean) r;
    }

    private static void key(int action, int code, int repeat) throws Exception {
        long now = SystemClock.uptimeMillis();
        KeyEvent ev = new KeyEvent(now, now, action, code, repeat, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
        inject(ev);
    }

    private static void text(String s) throws Exception {
        KeyCharacterMap map = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD);
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            KeyEvent[] events = map.getEvents(ch.toCharArray());
            if (events != null) {
                for (KeyEvent e : events) {
                    long now = SystemClock.uptimeMillis();
                    inject(KeyEvent.changeTimeRepeat(e, now, 0));
                }
            } else {
                // Letras como ñ o tildes: se mandan como "caracteres" para que el campo de texto las acepte.
                @SuppressWarnings("deprecation")
                KeyEvent multi = new KeyEvent(SystemClock.uptimeMillis(), ch,
                        KeyCharacterMap.VIRTUAL_KEYBOARD, 0);
                inject(multi);
            }
        }
    }
}
