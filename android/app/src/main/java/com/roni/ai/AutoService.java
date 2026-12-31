package com.roni.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.Consumer;
import java.util.function.Predicate;

// Taps and types in other apps, only when the user asks. Money apps are never touched.
public class AutoService extends AccessibilityService {
    static AutoService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }

    private boolean blocked() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return true;
        String app = String.valueOf(root.getPackageName()).toLowerCase();
        return app.matches(".*(bkash|nagad|bank|rocket|upay|wallet|pay).*");
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n, Predicate<AccessibilityNodeInfo> want) {
        if (n == null) return null;
        if (n.isVisibleToUser() && want.test(n)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo found = find(n.getChild(i), want);
            if (found != null) return found;
        }
        return null;
    }

    private static String label(AccessibilityNodeInfo n) {
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        return t == null ? "" : t.toString().trim().toLowerCase();
    }

    private static boolean click(AccessibilityNodeInfo n) {
        while (n != null && !n.isClickable()) n = n.getParent();
        return n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static boolean type(AccessibilityNodeInfo n, String text) {
        if (n.isPassword()) return false;
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    // Retries a step for about 7 seconds while Messenger is on screen.
    private void step(Predicate<AccessibilityNodeInfo> want, Predicate<AccessibilityNodeInfo> act,
                      int tries, Consumer<Boolean> done) {
        handler.postDelayed(() -> {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            AccessibilityNodeInfo n = root != null && "com.facebook.orca".contentEquals(root.getPackageName())
                    ? find(root, want) : null;
            if (n != null && act.test(n)) done.accept(true);
            else if (tries > 0) step(want, act, tries - 1, done);
            else done.accept(false);
        }, 700);
    }

    // Writes the message but does not send it.
    void compose(String name, String text, Consumer<String> result) {
        String who = name.trim().toLowerCase();
        step(n -> label(n).contains("search"), AutoService::click, 10, a -> {
            if (!a) { result.accept("সার্চ ঘর পাইনি"); return; }
            step(AccessibilityNodeInfo::isEditable, n -> type(n, name), 10, b -> {
                if (!b) { result.accept("নাম লিখতে পারিনি"); return; }
                step(n -> !n.isEditable() && label(n).startsWith(who), AutoService::click, 10, c -> {
                    if (!c) { result.accept("এই নামে কাউকে পাইনি"); return; }
                    step(n -> n.isEditable() && !label(n).equals(who), n -> type(n, text), 10,
                            d -> result.accept(d ? "ready" : "মেসেজ লিখতে পারিনি"));
                });
            });
        });
    }

    void send(Consumer<String> result) {
        step(n -> label(n).equals("send") || label(n).equals("পাঠান"), AutoService::click, 5,
                ok -> result.accept(ok ? "sent" : "Send বাটন পাইনি"));
    }

    // Agent mode: the numbered things on screen, kept so a confirmed step hits the same one.
    private final java.util.List<AccessibilityNodeInfo> seen = new java.util.ArrayList<>();
    private final java.util.List<String> names = new java.util.ArrayList<>();
    private String seenApp = "";

    org.json.JSONObject screen() {
        seen.clear();
        names.clear();
        org.json.JSONObject out = new org.json.JSONObject();
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return out.put("error", "স্ক্রিন পড়তে পারিনি।");
            seenApp = String.valueOf(root.getPackageName());
            out.put("app", seenApp);
            org.json.JSONArray items = new org.json.JSONArray();
            out.put("items", items);
            if (seenApp.equals(getPackageName())) return out;
            if (blocked() || !collect(root, items))
                return new org.json.JSONObject().put("error", "এখানে টাকা, পাসওয়ার্ড বা OTP-র ব্যাপার আছে। এটা তুমি নিজে করো।");
        } catch (org.json.JSONException ignored) { }
        return out;
    }

    private boolean collect(AccessibilityNodeInfo n, org.json.JSONArray items) throws org.json.JSONException {
        if (n == null) return true;
        if (n.isVisibleToUser()) {
            if (n.isPassword() || label(n).matches("(?s).*(\\botp\\b|\\bcvv\\b|card number|enter pin|পিন দিন).*")) return false;
            String name = label(n);
            if ((!name.isEmpty() || n.isEditable()) && seen.size() < 120) {
                String shown = name.length() > 60 ? name.substring(0, 60) : name;
                items.put(new org.json.JSONObject().put("i", seen.size()).put("label", shown).put("input", n.isEditable()));
                seen.add(n);
                names.add(name);
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) if (!collect(n.getChild(i), items)) return false;
        return true;
    }

    String act(String kind, int i, String text) {
        if (!kind.equals("tap") && !kind.equals("type")) return command(kind, "") ? "ok" : "করা গেল না";
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (blocked() || i < 0 || i >= seen.size() || !seenApp.contentEquals(root.getPackageName())) return "স্ক্রিন বদলে গেছে";
        AccessibilityNodeInfo n = seen.get(i);
        if (!n.refresh() || !n.isVisibleToUser() || !label(n).equals(names.get(i))) return "স্ক্রিন বদলে গেছে";
        return (kind.equals("tap") ? click(n) : n.isEditable() && type(n, text)) ? "ok" : "করা গেল না";
    }

    boolean command(String action, String target) {
        if (action.equals("home")) return performGlobalAction(GLOBAL_ACTION_HOME);
        if (action.equals("back")) return performGlobalAction(GLOBAL_ACTION_BACK);
        if (blocked()) return false;
        if (action.equals("tap")) {
            String wanted = target.trim().toLowerCase();
            AccessibilityNodeInfo n = find(getRootInActiveWindow(), x -> label(x).contains(wanted));
            return n != null && click(n);
        }
        float w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        boolean down = action.equals("scroll_down");
        Path p = new Path();
        p.moveTo(w / 2, h * (down ? .75f : .3f));
        p.lineTo(w / 2, h * (down ? .3f : .75f));
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build(), null, null);
    }
}
