package dev.folio.qa.input;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Inspects and operates accessible nodes while leaving the real screen reader enabled. */
public final class AccessProbe extends Instrumentation {
    private Bundle arguments;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        arguments = args;
        start();
    }

    private static String string(CharSequence value) {
        return value == null ? "" : value.toString();
    }

    private static JSONObject describe(AccessibilityNodeInfo node) throws JSONException {
        return new JSONObject()
                .put("text", string(node.getText()))
                .put("label", string(node.getContentDescription()))
                .put("type", string(node.getClassName()))
                .put("checked", node.isChecked())
                .put("selected", node.isSelected())
                .put("clickable", node.isClickable())
                .put("focused", node.isAccessibilityFocused());
    }

    private static void inspect(AccessibilityNodeInfo node, JSONArray items) throws JSONException {
        if (node.isVisibleToUser() && (node.getText() != null || node.getContentDescription() != null)) {
            items.put(describe(node));
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) inspect(child, items);
        }
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label) {
        if (node.isVisibleToUser() && (label.equals(string(node.getText())) ||
                label.equals(string(node.getContentDescription())))) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo match = find(child, label);
            if (match != null) return match;
        }
        return null;
    }

    @Override public void onStart() {
        UiAutomation ui = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        Bundle result = new Bundle();
        if (root == null) {
            result.putString("error", "No active window");
        } else {
            try {
                result.putString("foreground", string(root.getPackageName()));
                JSONArray items = new JSONArray();
                inspect(root, items);
                result.putString("nodes", items.toString());
                AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                result.putString("focus", focused == null ? "" : describe(focused).toString());
                String target = arguments.getString("label");
                String action = arguments.getString("action");
                if (target != null && action != null) {
                    AccessibilityNodeInfo node = find(root, target);
                    boolean success = false;
                    while (node != null && !success) {
                        if (action.equals("focus") && node.isAccessibilityFocused()) {
                            success = true;
                        } else {
                            success = node.performAction(action.equals("click")
                                    ? AccessibilityNodeInfo.ACTION_CLICK : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
                        }
                        node = node.getParent();
                    }
                    result.putString("success", Boolean.toString(success));
                }
            } catch (JSONException error) {
                result.putString("error", error.getMessage());
            }
        }
        finish(-1, result);
    }
}
