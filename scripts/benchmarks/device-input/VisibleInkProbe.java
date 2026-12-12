package dev.folio.qa.input;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;

/** Upper bound from a hardware key to detectable glyph pixels on an isolated emulator. */
public final class VisibleInkProbe extends Instrumentation {
    private int samples;
    private int warmup;
    private static final String KEYS = "abcdef";

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        samples = Integer.parseInt(args.getString("samples", "35"));
        warmup = Integer.parseInt(args.getString("warmup", "5"));
        start();
    }

    private int[] captureInk(UiAutomation ui, int[] pixels) {
        Bitmap screen = ui.takeScreenshot();
        int left = screen.getWidth() / 25;
        int width = screen.getWidth() - left * 2;
        int top = screen.getHeight() * 13 / 100;
        int height = screen.getHeight() * 56 / 100 - top;
        if (pixels == null) pixels = new int[width * height];
        screen.getPixels(pixels, 0, width, left, top, width, height);
        screen.recycle();
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            int max = Math.max(Color.red(c), Math.max(Color.green(c), Color.blue(c)));
            int min = Math.min(Color.red(c), Math.min(Color.green(c), Color.blue(c)));
            pixels[i] = max < 115 && max - min < 37 ? 1 : 0;
        }
        return pixels;
    }

    @Override public void onStart() {
        UiAutomation ui = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        StringBuilder csv = new StringBuilder();
        int[] before = null;
        int[] after = null;
        for (int i = 0; i < samples + warmup; i++) {
            long capture = SystemClock.uptimeMillis();
            before = captureInk(ui, before);
            long start = SystemClock.uptimeMillis();
            char letter = KEYS.charAt(i % KEYS.length());
            int code = KeyEvent.KEYCODE_A + letter - 'a';
            for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                KeyEvent key = new KeyEvent(start, SystemClock.uptimeMillis(), action, code, 0, 0,
                        -1, 0, 0, InputDevice.SOURCE_KEYBOARD);
                if (!ui.injectInputEvent(key, false)) throw new IllegalStateException("Key injection failed");
            }
            int changed;
            do {
                after = captureInk(ui, after);
                changed = 0;
                for (int j = 0; j < before.length; j++) {
                    if (before[j] != after[j]) changed++;
                }
            } while (changed < 10 && SystemClock.uptimeMillis() - start < 5000);
            csv.append(i).append(',').append(letter).append(',').append(SystemClock.uptimeMillis() - start)
                    .append(',').append(changed).append(',').append(start - capture).append('\n');
            SystemClock.sleep(350);
        }
        Bundle result = new Bundle();
        result.putString("observations", "\n" + csv);
        finish(-1, result);
    }
}
