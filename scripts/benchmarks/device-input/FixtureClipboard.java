package dev.folio.qa.input;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.util.Base64;
import java.nio.charset.StandardCharsets;

public final class FixtureClipboard extends Activity {
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || isFinishing()) return;
        int length = getIntent().getIntExtra("length", 1000);
        if (length < 64 || length > 500000) throw new IllegalArgumentException("Fixture size");
        String paragraph = "## Weekend\nPlan the walking route and check the weather.\n- [ ] Pack a jacket.\n";
        String marker = "\n- [ ] Final stop marker\n";
        StringBuilder source = new StringBuilder(length + paragraph.length());
        String encoded = getIntent().getStringExtra("fixture64");
        if (encoded == null) {
            while (source.length() < length) source.append(paragraph);
            source.setLength(length - marker.length());
        } else {
            if (encoded.length() > 8192) throw new IllegalArgumentException("Fixture unit too long");
            String unit = new String(Base64.decode(encoded, Base64.DEFAULT), StandardCharsets.UTF_8);
            if (unit.isEmpty()) throw new IllegalArgumentException("Empty fixture unit");
            int remaining = length - marker.length();
            while (source.length() + unit.length() <= remaining) source.append(unit);
            while (source.length() < remaining) source.append(' ');
        }
        source.append(marker);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Synthetic benchmark fixture", source.toString()));
        finish();
    }
}
