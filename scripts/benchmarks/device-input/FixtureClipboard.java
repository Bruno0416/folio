package dev.folio.qa.input;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;

public final class FixtureClipboard extends Activity {
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || isFinishing()) return;
        int length = getIntent().getIntExtra("length", 1000);
        if (length < 64 || length > 500000) throw new IllegalArgumentException("Fixture size");
        String paragraph = "## Weekend\nPlan the walking route and check the weather.\n- [ ] Pack a jacket.\n";
        String marker = "\n- [ ] Final stop marker\n";
        StringBuilder source = new StringBuilder(length + paragraph.length());
        while (source.length() < length) source.append(paragraph);
        source.setLength(length - marker.length());
        source.append(marker);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Synthetic benchmark fixture", source.toString()));
        finish();
    }
}
