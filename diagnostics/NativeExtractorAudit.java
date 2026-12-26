package io.github.mio.autopickupisland;

import android.app.assist.AssistStructure;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewStructure;
import android.view.autofill.AutofillId;
import java.lang.reflect.*;
import java.util.*;

/** Synthetic ViewNode differential audit; runs unmodified OEM i6.b.h and k6.f.
 * No app sampling, service/notification registration, network, or installed-state writes.
 */
public final class NativeExtractorAudit {
    private static int assertions, parityCases, nextId;
    private static Object reader;
    private static Class<?> contextType;
    private static Method walk;
    private static final Class<AssistStructure.ViewNode> NODE = AssistStructure.ViewNode.class;
    private static void check(boolean pass, String label) {
        if (!pass) throw new AssertionError(label);
        assertions++;
    }
    private static Object construct(Class<?> type, Class<?>[] signature, Object... values) throws Exception {
        var c = type.getDeclaredConstructor(signature); c.setAccessible(true); return c.newInstance(values);
    }
    private static void field(Object instance, String key, Object value) throws Exception {
        var f = instance.getClass().getDeclaredField(key); f.setAccessible(true); f.set(instance, value);
    }
    private static AssistStructure.ViewNode node(String text, String description, String type,
            int width, int height, int visibility, boolean metadata, boolean oemVisible) throws Exception {
        var n = (AssistStructure.ViewNode) construct(NODE, new Class<?>[0]);
        var structure = (AssistStructure) construct(AssistStructure.class, new Class<?>[0]);
        Class<?> builderType = Class.forName("android.app.assist.AssistStructure$ViewNodeBuilder");
        ViewStructure builder = (ViewStructure) construct(builderType,
                new Class<?>[]{AssistStructure.class, NODE, boolean.class}, structure, n, false);
        builder.setClassName(type); builder.setText(text); builder.setContentDescription(description);
        builder.setDimens(0, 0, 0, 0, width, height); builder.setVisibility(visibility); builder.setAlpha(1f);
        builder.setAutofillId((AutofillId) construct(AutofillId.class, new Class<?>[]{int.class}, ++nextId));
        builder.getExtras().putString("extraClassName", type);
        builder.getExtras().putParcelable("getBoundsOnScreen", new Rect(0, 0, width, height));
        if (metadata) builder.getExtras().putBoolean("isVisibleToUserIgnoreRoot", oemVisible);
        return n;
    }
    private static AssistStructure.ViewNode text(String text) throws Exception {
        return node(text, "", "android.widget.TextView", 100, 40, View.VISIBLE, true, true);
    }
    private static AssistStructure.ViewNode parent(AssistStructure.ViewNode... children) throws Exception {
        var p = node("", "", "android.widget.FrameLayout", 100, 100, View.VISIBLE, true, true);
        field(p, "mChildren", children); return p;
    }
    private static String original(List<AssistStructure.ViewNode> roots, boolean ignore) throws Exception {
        Object ctx = contextType.getConstructor().newInstance();
        ArrayList<String> lines = new ArrayList<>();
        for (var root : roots) {
            walk.invoke(reader, root, ctx, ignore);
            for (Object selected : (List<?>) contextType.getMethod("f").invoke(ctx)) {
                var n = (AssistStructure.ViewNode) selected.getClass().getMethod("j").invoke(selected);
                // i6.b.c -> j6.a.a -> g6.f.B filters only empty getText values.
                if (n.getText() != null && n.getText().length() != 0) lines.add(n.getText().toString());
            }
        }
        return String.join("\n", lines);
    }
    private static void parity(List<AssistStructure.ViewNode> roots, boolean ignore) throws Exception {
        String expected = original(roots, ignore);
        var actual = ColorOsNativeExtractor.extractRoots(roots, ignore);
        check(actual.status().equals(expected.isEmpty() ? "EMPTY" : "OK"), "parity status " + actual.status());
        check(actual.text().equals(expected), "OEM node selection/order mismatch case " + parityCases);
        parityCases++;
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Original ExSystem APK and framework JAR required");
        if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
        ClassLoader loader = (ClassLoader) construct(Class.forName("dalvik.system.DelegateLastClassLoader"),
                new Class<?>[]{String.class, ClassLoader.class}, args[0] + ":" + args[1], ClassLoader.getSystemClassLoader());
        contextType = loader.loadClass("i6.j");
        reader = loader.loadClass("i6.b").getConstructor().newInstance();
        walk = reader.getClass().getDeclaredMethod("h", NODE, contextType, boolean.class); walk.setAccessible(true);
        for (String type : List.of("android.widget.TextView", "android.view.View", "android.widget.FrameLayout",
                "android.widget.LinearLayout", "android.widget.RelativeLayout", "android.view.ViewGroup", "ReactTextView"))
            for (String value : List.of("A0270", "", " ", "取餐码\nA0270"))
                for (String description : List.of("", "description-only-999"))
                for (boolean visible : new boolean[]{false, true})
                    for (boolean ignore : new boolean[]{false, true})
                        for (int width : new int[]{0, 100})
                        for (int height : new int[]{0, 40})
                            parity(List.of(node(value, description, type, width, height,
                                    visible ? View.VISIBLE : View.INVISIBLE, true, visible)), ignore);
        var hidden = node("old-order", "", "ReactTextView", 100, 40, View.INVISIBLE, true, false);
        var child = text("A0270"); field(hidden, "mChildren", new AssistStructure.ViewNode[]{child});
        parity(List.of(hidden), false); parity(List.of(hidden), true);
        var first = parent(text("取餐码"), text("0521"), text("取餐码"), text("0521"));
        parity(List.of(first, parent(text("popup"))), false);
        check(ColorOsNativeExtractor.extractRoots(List.of(first), false).text().equals("取餐码\n0521\n取餐码\n0521"), "no global distinct");
        var invisible = node("0521", "", "ReactTextView", 100, 40, View.INVISIBLE, false, false);
        check(ColorOsNativeExtractor.extractRoots(List.of(invisible), false).text().isEmpty(), "OS4 conservative hidden fallback");
        check(ColorOsNativeExtractor.extractRoots(List.of(invisible), true).text().equals("0521"), "XML ignoreVis reaches native text");
        check(ColorOsNativeExtractor.extractRoots(List.of(invisible), true).fallbackVisibility() == 0, "ignoreVis does not need OEM visibility metadata");
        var description = node("", "取餐码 999", "ReactTextView", 100, 40, View.VISIBLE, true, true);
        check(ColorOsNativeExtractor.extractRoots(List.of(description), true).text().isEmpty(), "no contentDescription replacement");
        var secret = parent(text("secret-child")); field(secret, "mInputType", 0x81);
        check(ColorOsNativeExtractor.extractRoots(List.of(secret), true).text().isEmpty(), "password subtree is excluded even ignoreVis");
        var blocked = parent(text("blocked-child"));
        Field assistFlag = NODE.getDeclaredField("FLAGS_ASSIST_BLOCKED"); assistFlag.setAccessible(true);
        field(blocked, "mFlags", assistFlag.getInt(null));
        check(ColorOsNativeExtractor.extractRoots(List.of(blocked), true).text().isEmpty(), "assist-blocked subtree excluded");
        var cycle = parent(); field(cycle, "mChildren", new AssistStructure.ViewNode[]{cycle});
        check(ColorOsNativeExtractor.extractRoots(List.of(cycle), true).status().equals("NODE_LIMIT"), "cycle bounded without recursion");
        check(ColorOsNativeExtractor.extractRoots(List.of(text("x".repeat(Constants.MAX_CONTENT_LENGTH + 1))), true)
                .status().equals("TEXT_LIMIT"), "oversized text fails closed, no partial code");
        var invalid = parent(); field(invalid, "mChildren", new AssistStructure.ViewNode[]{null});
        check(ColorOsNativeExtractor.extractRoots(List.of(invalid), true).status().equals("INVALID_CHILD"), "null child safe");
        var tooMany = parent(); field(tooMany, "mChildren", new AssistStructure.ViewNode[501]);
        check(ColorOsNativeExtractor.extractRoots(List.of(tooMany), true).status().equals("CHILD_LIMIT"), "child bound fails closed");
        check(ColorOsNativeExtractor.extractRoots(Collections.nCopies(9, first), true).text().isEmpty(), "window bound");
        check(ColorOsNativeExtractor.extract(null, null, true).status().equals("ACTIVITY_MISMATCH"), "missing structure safe");
        System.out.println("PASS " + assertions + " native-extractor assertions; raw OEM selector comparisons="
                + parityCases + "; OS4 visibility fallback not full OEM live-View parity; no live capture");
    }
}
