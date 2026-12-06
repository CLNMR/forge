package forge.automation;

import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JRootPane;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A small local HTTP server that lets external tools drive the desktop UI:
 * list windows, dump the component tree, click components by text or position,
 * send keys, switch screens and save window screenshots.
 * <p>
 * Enabled only when the system property {@code forge.automation.port} (or the
 * environment variable {@code FORGE_AUTOMATION_PORT}) is set. Binds to localhost only.
 * Every command is answered as plain text. See {@code tools/forgectl} for a client.
 */
public final class AutomationServer {
    private static HttpServer server;

    private AutomationServer() { }

    public static void startIfConfigured() {
        String port = System.getProperty("forge.automation.port");
        if (port == null || port.isEmpty()) {
            port = System.getenv("FORGE_AUTOMATION_PORT");
        }
        if (port == null || port.isEmpty()) {
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), Integer.parseInt(port)), 0);
            server.createContext("/", AutomationServer::handle);
            server.setExecutor(Executors.newSingleThreadExecutor(r -> {
                final Thread t = new Thread(r, "forge-automation");
                t.setDaemon(true);
                return t;
            }));
            server.start();
            System.out.println("Forge automation server listening on 127.0.0.1:" + port);
        } catch (final IOException | NumberFormatException e) {
            System.err.println("Could not start automation server: " + e);
        }
    }

    // ------------------------------------------------------------------ plumbing

    private static void handle(final HttpExchange ex) throws IOException {
        String body;
        int status = 200;
        try {
            final Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
            final String cmd = ex.getRequestURI().getPath().replaceFirst("^/", "");
            body = dispatch(cmd, q);
        } catch (final Throwable t) {
            status = 500;
            body = "ERROR " + t;
            final StringBuilder sb = new StringBuilder(body);
            Throwable c = t;
            while (c != null) {
                for (final StackTraceElement el : c.getStackTrace()) {
                    if (el.getClassName().startsWith("forge")) {
                        sb.append("\n  at ").append(el);
                    }
                }
                c = c.getCause();
                if (c != null) {
                    sb.append("\ncaused by ").append(c);
                }
            }
            body = sb.toString();
        }
        final byte[] bytes = (body + "\n").getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(final String raw) {
        final Map<String, String> m = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return m;
        }
        for (final String part : raw.split("&")) {
            final int i = part.indexOf('=');
            final String k = URLDecoder.decode(i < 0 ? part : part.substring(0, i), StandardCharsets.UTF_8);
            final String v = i < 0 ? "" : URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8);
            m.put(k, v);
        }
        return m;
    }

    private static <T> T onEdt(final Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return c.call();
        }
        final AtomicReference<T> result = new AtomicReference<>();
        final AtomicReference<Exception> error = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(c.call());
            } catch (final Exception e) {
                error.set(e);
            }
        });
        if (error.get() != null) {
            throw error.get();
        }
        return result.get();
    }

    /**
     * Runs an action on the EDT without blocking the server: an action may open a modal dialog,
     * which keeps the EDT inside the action until the dialog closes. Waits up to timeoutMs for
     * a result, then reports that the action is still running (most likely showing a modal).
     */
    private static String onEdtAsync(final Callable<String> c, final int timeoutMs) throws Exception {
        final java.util.concurrent.CompletableFuture<String> f = new java.util.concurrent.CompletableFuture<>();
        SwingUtilities.invokeLater(() -> {
            try {
                f.complete(c.call());
            } catch (final Throwable t) {
                f.completeExceptionally(t);
            }
        });
        try {
            return f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (final java.util.concurrent.TimeoutException e) {
            return "action still running after " + timeoutMs + "ms (probably opened a modal dialog)";
        } catch (final java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
        }
    }

    /** Waits until queued UI work has drained: a few EDT round trips separated by short sleeps. */
    private static void settle(final int ms) throws Exception {
        for (int i = 0; i < 3; i++) {
            onEdtAsync(() -> "", 1500);
            Thread.sleep(Math.max(10, ms / 3));
        }
    }

    private static String dispatch(final String cmd, final Map<String, String> q) throws Exception {
        switch (cmd) {
            case "":
            case "help":
                return help();
            case "ping":
                return "pong";
            case "windows":
                return onEdt(AutomationServer::listWindows);
            case "tree":
                return onEdt(() -> tree(window(q), intArg(q, "depth", 60), "1".equals(q.getOrDefault("all", "0"))));
            case "find":
                return onEdt(() -> describeAll(findByText(q)));
            case "cards":
                return onEdt(() -> listCards(q));
            case "screenshot":
                return screenshot(q);
            case "click":
                return click(q);
            case "clickat":
                return clickAt(q);
            case "hover":
                return hover(q);
            case "scroll":
                return scroll(q);
            case "key":
                return key(q);
            case "type":
                return type(q);
            case "home":
                return home(q);
            case "screen":
                return screen(q);
            case "size":
                return size(q);
            case "settle":
                settle(intArg(q, "ms", 300));
                return "ok";
            case "close":
                return closeWindow(q);
            case "invoke":
                return invoke(q);
            case "select":
                return select(q);
            case "items":
                return onEdt(() -> items(q));
            default:
                return "unknown command '" + cmd + "'\n" + help();
        }
    }

    private static String help() {
        return String.join("\n",
                "Commands (GET /<cmd>?<args>):",
                "  ping",
                "  windows                         list showing windows (index used by window=N)",
                "  tree [window=N] [depth=N] [all=1]  component tree (all=1 includes hidden)",
                "  find text=T [match=contains|exact|regex] [window=N]",
                "  cards [name=part]   (name, zone, centre x, centre y of each card on screen)",
                "  screenshot out=/abs/file.png|.bmp|.jpg [window=N] [scale=1.0] [wait=300]",
                "  click text=T [match=..] [index=K] [window=N] [count=1] [button=1|3]",
                "  clickat x=X y=Y [window=N] [count=1] [button=1|3]   (window coordinates)",
                "  hover x=X y=Y [window=N]",
                "  scroll x=X y=Y amount=N [window=N]",
                "  key code=ENTER|ESCAPE|A.. [mods=shift,ctrl,meta,alt]",
                "  type text=T",
                "  home doc=HOME_CONSTRUCTED      open a Home screen submenu (EDocID name; list with doc=?)",
                "  screen name=WORKSHOP_SCREEN    switch to an FScreen constant (list with name=?)",
                "  size w=W h=H                    resize the main window",
                "  close [window=N]                close a dialog window",
                "  invoke class=C method=M         call a static no-arg method (or SINGLETON_INSTANCE method)",
                "  select text=T [match=contains] [double=1]  select the first list/table/combo row whose text matches",
                "  items [max=50]                  list rows of showing lists, tables and combo boxes",
                "  settle [ms=300]                 wait for the UI to go idle");
    }

    private static int intArg(final Map<String, String> q, final String k, final int d) {
        final String v = q.get(k);
        return v == null || v.isEmpty() ? d : Integer.parseInt(v);
    }

    // ------------------------------------------------------------------ windows & tree

    private static List<Window> showingWindows() {
        final List<Window> list = new ArrayList<>();
        for (final Window w : Window.getWindows()) {
            if (w.isShowing() && w.getWidth() > 1 && w.getHeight() > 1) {
                list.add(w);
            }
        }
        // main frame first, then others in creation order (dialogs on top come last)
        list.sort((a, b) -> Boolean.compare(!(a instanceof Frame), !(b instanceof Frame)));
        return list;
    }

    /** window=N picks by index; default is the top-most dialog if any is showing, else the main frame. */
    private static Window window(final Map<String, String> q) {
        final List<Window> ws = showingWindows();
        if (ws.isEmpty()) {
            throw new IllegalStateException("no showing windows");
        }
        final String w = q.get("window");
        if (w != null && !w.isEmpty()) {
            return ws.get(Integer.parseInt(w));
        }
        for (int i = ws.size() - 1; i >= 0; i--) {
            if (!(ws.get(i) instanceof Frame) && ws.get(i).isFocused()) {
                return ws.get(i);
            }
        }
        for (int i = ws.size() - 1; i >= 0; i--) {
            if (!(ws.get(i) instanceof Frame) && ws.get(i) instanceof RootPaneContainer) {
                return ws.get(i);
            }
        }
        return ws.get(0);
    }

    private static String listWindows() {
        final StringBuilder sb = new StringBuilder();
        final List<Window> ws = showingWindows();
        for (int i = 0; i < ws.size(); i++) {
            final Window w = ws.get(i);
            sb.append(i).append(": ").append(w.getClass().getName())
                    .append(" title='").append(title(w)).append("' ")
                    .append(rect(w.getBounds()))
                    .append(w.isFocused() ? " focused" : "")
                    .append('\n');
        }
        return sb.toString();
    }

    private static String title(final Window w) {
        if (w instanceof Frame) {
            return ((Frame) w).getTitle();
        }
        if (w instanceof java.awt.Dialog) {
            return ((java.awt.Dialog) w).getTitle();
        }
        return "";
    }

    private static String rect(final Rectangle r) {
        return "[" + r.x + "," + r.y + " " + r.width + "x" + r.height + "]";
    }

    private static String text(final Component c) {
        String t = null;
        if (c instanceof JLabel) {
            t = ((JLabel) c).getText();
        } else if (c instanceof AbstractButton) {
            t = ((AbstractButton) c).getText();
        } else if (c instanceof JTextComponent) {
            t = ((JTextComponent) c).getText();
        } else if (c instanceof JComboBox) {
            final Object sel = ((JComboBox<?>) c).getSelectedItem();
            t = sel == null ? null : String.valueOf(sel);
        }
        if (t == null || t.isEmpty()) {
            if (c instanceof JComponent) {
                final String tip = ((JComponent) c).getToolTipText();
                if (tip != null && !tip.isEmpty()) {
                    return "tip:" + tip;
                }
            }
            return null;
        }
        return t.replaceAll("<[^>]*>", "").replace('\n', ' ').trim();
    }

    private static String tree(final Window w, final int maxDepth, final boolean all) {
        final StringBuilder sb = new StringBuilder();
        sb.append(w.getClass().getSimpleName()).append(' ').append(rect(w.getBounds())).append('\n');
        if (w instanceof RootPaneContainer) {
            walk(((RootPaneContainer) w).getRootPane(), w, 1, maxDepth, all, sb);
        }
        return sb.toString();
    }

    private static void walk(final Component c, final Window w, final int depth, final int maxDepth, final boolean all, final StringBuilder sb) {
        if (!all && !c.isShowing()) {
            return;
        }
        if (depth > maxDepth) {
            return;
        }
        final String t = text(c);
        final String cls = c.getClass().getName().replaceFirst("^forge\\.", "");
        sb.append("  ".repeat(depth)).append(cls.isEmpty() ? c.getClass().getName() : cls);
        if (c.getName() != null) {
            sb.append(" #").append(c.getName());
        }
        if (t != null) {
            sb.append(" \"").append(t.length() > 80 ? t.substring(0, 80) + "…" : t).append('"');
        }
        sb.append(' ').append(rect(boundsInWindow(c, w)));
        if (!c.isEnabled()) {
            sb.append(" disabled");
        }
        if (!c.isShowing()) {
            sb.append(" hidden");
        }
        sb.append('\n');
        if (c instanceof Container) {
            for (final Component child : ((Container) c).getComponents()) {
                walk(child, w, depth + 1, maxDepth, all, sb);
            }
        }
    }

    private static Rectangle boundsInWindow(final Component c, final Window w) {
        final Container root = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : w;
        if (!c.isShowing()) {
            return c.getBounds();
        }
        final Point p = SwingUtilities.convertPoint(c.getParent() == null ? c : c.getParent(), c.getX(), c.getY(), root);
        if (c.getParent() == null) {
            return new Rectangle(0, 0, c.getWidth(), c.getHeight());
        }
        return new Rectangle(p.x, p.y, c.getWidth(), c.getHeight());
    }

    // ------------------------------------------------------------------ finding

    private static List<Component> findByText(final Map<String, String> q) {
        final String wanted = q.getOrDefault("text", "");
        final String mode = q.getOrDefault("match", "exact");
        final List<Component> found = new ArrayList<>();
        final String cls = q.get("class");
        final List<Window> wins = q.containsKey("window") ? List.of(window(q)) : reverse(showingWindows());
        for (final Window w : wins) {
            if (w instanceof RootPaneContainer) {
                collect(((RootPaneContainer) w).getRootPane(), wanted, mode, cls, found);
            }
        }
        return found;
    }

    private static List<Window> reverse(final List<Window> l) {
        final List<Window> r = new ArrayList<>(l);
        java.util.Collections.reverse(r);
        return r;
    }

    private static void collect(final Component c, final String wanted, final String mode, final String cls, final List<Component> out) {
        if (!c.isShowing()) {
            return;
        }
        final String t = text(c);
        if (cls != null && wanted.isEmpty() && c.getClass().getSimpleName().contains(cls)) {
            out.add(c); // class alone is enough, e.g. image buttons without text
        } else if (t != null && (cls == null || c.getClass().getSimpleName().contains(cls))) {
            final boolean ok;
            switch (mode) {
                case "contains":
                    ok = t.toLowerCase().contains(wanted.toLowerCase());
                    break;
                case "regex":
                    ok = t.matches(wanted);
                    break;
                default:
                    ok = t.equalsIgnoreCase(wanted) || t.equalsIgnoreCase("tip:" + wanted);
            }
            if (ok) {
                out.add(c);
            }
        }
        if (c instanceof Container) {
            for (final Component child : ((Container) c).getComponents()) {
                collect(child, wanted, mode, cls, out);
            }
        }
    }

    private static String describeAll(final List<Component> cs) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cs.size(); i++) {
            sb.append(i).append(": ").append(describe(cs.get(i))).append('\n');
        }
        return sb.length() == 0 ? "no match" : sb.toString();
    }

    private static String describe(final Component c) {
        final Window w = SwingUtilities.getWindowAncestor(c);
        return c.getClass().getName() + " \"" + text(c) + "\" " + (w == null ? "" : rect(boundsInWindow(c, w)));
    }

    // ------------------------------------------------------------------ actions

    private static String click(final Map<String, String> q) throws Exception {
        final int index = intArg(q, "index", 0);
        final int count = intArg(q, "count", 1);
        final int button = intArg(q, "button", 1);
        final String result = onEdtAsync(() -> {
            final List<Component> cs = findByText(q);
            if (cs.size() <= index) {
                return "no match for '" + q.get("text") + "' (" + cs.size() + " found)";
            }
            final Component c = cs.get(index);
            if (c instanceof AbstractButton && count == 1 && button == 1 && !"1".equals(q.get("mouse"))) {
                ((AbstractButton) c).doClick(0);
            } else {
                mouseClick(c, new Point(c.getWidth() / 2, c.getHeight() / 2), count, button);
            }
            return "clicked " + describe(c);
        }, 2000);
        settle(intArg(q, "wait", 400));
        return result;
    }

    private static String clickAt(final Map<String, String> q) throws Exception {
        final int count = intArg(q, "count", 1);
        final int button = intArg(q, "button", 1);
        final String result = onEdtAsync(() -> {
            final Window w = window(q);
            final JRootPane root = ((RootPaneContainer) w).getRootPane();
            final Point p = new Point(intArg(q, "x", 0), intArg(q, "y", 0));
            final Component c = deepestAt(root, p);
            if (c == null) {
                return "nothing at " + p;
            }
            mouseClick(c, SwingUtilities.convertPoint(root, p, c), count, button);
            return "clicked " + describe(c);
        }, 2000);
        settle(intArg(q, "wait", 400));
        return result;
    }

    private static Component deepestAt(final JRootPane root, final Point p) {
        // like Swing's LightweightDispatcher: the deepest showing component under the point that
        // listens for mouse events wins; transparent overlays without listeners are skipped
        final Component c = deepestListening(root.getLayeredPane(), p.x, p.y);
        return c != null ? c : SwingUtilities.getDeepestComponentAt(root.getLayeredPane(), p.x, p.y);
    }

    private static Component deepestListening(final Component c, final int x, final int y) {
        if (!c.isShowing() || !c.contains(x, y)) {
            return null;
        }
        if (c instanceof Container) {
            for (final Component child : ((Container) c).getComponents()) { // index 0 is top-most
                final Component hit = deepestListening(child, x - child.getX(), y - child.getY());
                if (hit != null) {
                    return hit;
                }
            }
        }
        return c.getMouseListeners().length > 0 ? c : null;
    }

    private static Component mouseTarget(Component c) {
        // events go to the first component with mouse listeners, like AWT does
        if (c != null && c.getMouseListeners().length > 0) {
            return c;
        }
        while (c != null && c.getMouseListeners().length == 0 && c.getParent() != null && !(c instanceof Window)) {
            c = c.getParent();
        }
        return c;
    }

    private static void mouseClick(final Component c0, final Point p0, final int count, final int button) {
        final Component c = mouseTarget(c0);
        final Point p = SwingUtilities.convertPoint(c0, p0, c);
        final long now = System.currentTimeMillis();
        final int btn = button == 3 ? MouseEvent.BUTTON3 : MouseEvent.BUTTON1;
        final int mask = button == 3 ? InputEvent.BUTTON3_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_ENTERED, now, 0, p.x, p.y, 0, false));
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_MOVED, now, 0, p.x, p.y, 0, false));
        for (int i = 1; i <= count; i++) {
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, now, mask, p.x, p.y, i, button == 3, btn));
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, now, 0, p.x, p.y, i, false, btn));
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_CLICKED, now, 0, p.x, p.y, i, false, btn));
        }
        // leave the pointer "outside" again so hover styling does not stick in screenshots
        if (c.isShowing()) {
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_EXITED, now, 0, -1, -1, 0, false));
        }
    }

    private static java.lang.ref.WeakReference<Component> lastHovered;
    private static volatile long lastHoverAt;

    /** True for a few seconds after a scripted hover, while the app may sit in the background. */
    public static boolean isDrivingHover() {
        return System.currentTimeMillis() - lastHoverAt < 8000;
    }

    /** Card panels on screen: name, zone, and the centre of the card (as drawn, also when tapped) in window coordinates. */
    private static String listCards(final Map<String, String> q) {
        final Window w = window(q);
        final StringBuilder sb = new StringBuilder();
        final String want = q.getOrDefault("name", "").toLowerCase(java.util.Locale.ROOT);
        final List<forge.view.arcane.CardPanel> panels = new ArrayList<>();
        collectCards(w, panels);
        for (final forge.view.arcane.CardPanel cp : panels) {
            if (!cp.isShowing() || cp.getCard() == null) { continue; }
            final String name = cp.getCard().getCurrentState().getName();
            if (!want.isEmpty() && !name.toLowerCase(java.util.Locale.ROOT).contains(want)) { continue; }
            final Rectangle b = boundsInWindow(cp, w);
            final int cw = cp.getCardWidth(), ch = cp.getCardHeight();
            final boolean tapped = cp.getTappedAngle() > 0;
            final int ox = cp.getCardX() - cp.getX(), oy = cp.getCardY() - cp.getY();
            final int x = b.x + ox + (tapped ? ch / 2 : cw / 2);
            final int y = b.y + oy + (tapped ? ch - cw / 2 : ch / 2);
            final String zone = cp.getCard().getZone() == null ? "?" : cp.getCard().getZone().name();
            sb.append(name).append('\t').append(zone).append('\t').append(x).append('\t').append(y)
              .append(tapped ? "\ttapped" : "").append('\n');
        }
        return sb.length() == 0 ? "no cards" : sb.toString();
    }

    private static void collectCards(final Component c, final List<forge.view.arcane.CardPanel> out) {
        if (c instanceof forge.view.arcane.CardPanel cp) {
            out.add(cp);
            return;
        }
        if (c instanceof Container ct) {
            for (final Component child : ct.getComponents()) {
                collectCards(child, out);
            }
        }
    }

    private static String hover(final Map<String, String> q) throws Exception {
        final String r = onEdt(() -> {
            final Window w = window(q);
            final JRootPane root = ((RootPaneContainer) w).getRootPane();
            final Point p = new Point(intArg(q, "x", 0), intArg(q, "y", 0));
            final Component c0 = deepestAt(root, p);
            if (c0 == null) {
                return "nothing at " + p;
            }
            final Component c = mouseTarget(c0);
            final Point cp = SwingUtilities.convertPoint(root, p, c);
            final long now = System.currentTimeMillis();
            // leave the previous target first, as a real mouse would
            final Component prev = lastHovered == null ? null : lastHovered.get();
            if (prev != null && prev != c && prev.isShowing()) {
                prev.dispatchEvent(new MouseEvent(prev, MouseEvent.MOUSE_EXITED, now, 0, -1, -1, 0, false));
            }
            lastHovered = new java.lang.ref.WeakReference<>(c);
            lastHoverAt = System.currentTimeMillis();
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_ENTERED, now, 0, cp.x, cp.y, 0, false));
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_MOVED, now, 0, cp.x, cp.y, 0, false));
            return "hovering " + describe(c);
        });
        settle(300);
        return r;
    }

    private static String scroll(final Map<String, String> q) throws Exception {
        final String r = onEdt(() -> {
            final Window w = window(q);
            final JRootPane root = ((RootPaneContainer) w).getRootPane();
            final Point p = new Point(intArg(q, "x", 0), intArg(q, "y", 0));
            Component c = deepestAt(root, p);
            final int amount = intArg(q, "amount", 3);
            final JScrollPane sp = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, c);
            if (sp != null) {
                final JScrollBar bar = sp.getVerticalScrollBar();
                bar.setValue(bar.getValue() + amount * Math.max(16, bar.getUnitIncrement()));
                return "scrolled " + describe(sp) + " to " + bar.getValue();
            }
            if (c == null) {
                return "nothing at " + p;
            }
            final Point cp = SwingUtilities.convertPoint(root, p, c);
            c.dispatchEvent(new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, cp.x, cp.y, 0, false,
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, amount));
            return "wheel on " + describe(c);
        });
        settle(200);
        return r;
    }

    private static int mods(final String m) {
        int mods = 0;
        if (m == null) {
            return 0;
        }
        for (final String s : m.split(",")) {
            switch (s.trim().toLowerCase()) {
                case "shift": mods |= InputEvent.SHIFT_DOWN_MASK; break;
                case "ctrl": mods |= InputEvent.CTRL_DOWN_MASK; break;
                case "meta": case "cmd": mods |= InputEvent.META_DOWN_MASK; break;
                case "alt": mods |= InputEvent.ALT_DOWN_MASK; break;
                default: break;
            }
        }
        return mods;
    }

    private static Component focusTarget() {
        Component c = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (c == null) {
            final List<Window> ws = showingWindows();
            c = ws.isEmpty() ? null : ((RootPaneContainer) ws.get(ws.size() - 1)).getRootPane();
        }
        return c;
    }

    private static String key(final Map<String, String> q) throws Exception {
        final String code = q.getOrDefault("code", "ENTER").toUpperCase();
        final Field f = KeyEvent.class.getField("VK_" + code);
        final int vk = f.getInt(null);
        final int mods = mods(q.get("mods"));
        final String r = onEdtAsync(() -> {
            final Component c = focusTarget();
            final long now = System.currentTimeMillis();
            final char ch = code.length() == 1 ? code.toLowerCase().charAt(0) : (vk == KeyEvent.VK_ENTER ? '\n' : KeyEvent.CHAR_UNDEFINED);
            dispatchKey(c, new KeyEvent(c, KeyEvent.KEY_PRESSED, now, mods, vk, ch));
            if (ch != KeyEvent.CHAR_UNDEFINED && mods == 0) {
                dispatchKey(c, new KeyEvent(c, KeyEvent.KEY_TYPED, now, mods, KeyEvent.VK_UNDEFINED, ch));
            }
            dispatchKey(c, new KeyEvent(c, KeyEvent.KEY_RELEASED, now, mods, vk, ch));
            return "key " + code + " to " + (c == null ? "null" : describe(c));
        }, 2000);
        settle(300);
        return r;
    }

    private static void dispatchKey(final Component c, final KeyEvent e) {
        // go through the focus manager so global dispatchers (Forge's shortcuts) see it too
        java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().redispatchEvent(c, e);
        if (!e.isConsumed()) {
            for (final java.awt.KeyEventDispatcher d : dispatchers()) {
                if (d.dispatchKeyEvent(e)) {
                    break;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<java.awt.KeyEventDispatcher> dispatchers() {
        try {
            final Method m = java.awt.KeyboardFocusManager.class.getDeclaredMethod("getKeyEventDispatchers");
            m.setAccessible(true);
            final Object r = m.invoke(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager());
            return r == null ? List.of() : (List<java.awt.KeyEventDispatcher>) r;
        } catch (final Exception e) {
            return List.of();
        }
    }

    private static String type(final Map<String, String> q) throws Exception {
        final String text = q.getOrDefault("text", "");
        final String r = onEdt(() -> {
            final Component c = focusTarget();
            if (c instanceof JTextComponent) {
                ((JTextComponent) c).replaceSelection(text);
                return "typed into " + describe(c);
            }
            final long now = System.currentTimeMillis();
            for (final char ch : text.toCharArray()) {
                c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_TYPED, now, 0, KeyEvent.VK_UNDEFINED, ch));
            }
            return "typed to " + describe(c);
        });
        settle(200);
        return r;
    }

    private static String home(final Map<String, String> q) throws Exception {
        final String doc = q.getOrDefault("doc", "?");
        if ("?".equals(doc)) {
            final StringBuilder sb = new StringBuilder();
            for (final forge.gui.framework.EDocID id : forge.gui.framework.EDocID.values()) {
                if (id.name().startsWith("HOME_")) {
                    sb.append(id.name()).append('\n');
                }
            }
            return sb.toString();
        }
        onEdtAsync(() -> {
            forge.Singletons.getControl().setCurrentScreen(forge.gui.framework.FScreen.HOME_SCREEN);
            forge.screens.home.CHomeUI.SINGLETON_INSTANCE.itemClick(forge.gui.framework.EDocID.valueOf(doc));
            return "";
        }, 5000);
        settle(600);
        return "home " + doc;
    }

    private static String screen(final Map<String, String> q) throws Exception {
        final String name = q.getOrDefault("name", "?");
        if ("?".equals(name)) {
            final StringBuilder sb = new StringBuilder();
            for (final Field f : forge.gui.framework.FScreen.class.getFields()) {
                if (f.getType() == forge.gui.framework.FScreen.class) {
                    sb.append(f.getName()).append('\n');
                }
            }
            return sb.toString();
        }
        final forge.gui.framework.FScreen s = (forge.gui.framework.FScreen) forge.gui.framework.FScreen.class.getField(name).get(null);
        final String ok = onEdtAsync(() -> String.valueOf(forge.Singletons.getControl().setCurrentScreen(s)), 5000);
        settle(600);
        return "screen " + name + " -> " + ok;
    }

    private static String size(final Map<String, String> q) throws Exception {
        final String r = onEdt(() -> {
            final Frame f = forge.view.FView.SINGLETON_INSTANCE.getFrame();
            f.setExtendedState(Frame.NORMAL);
            f.setSize(intArg(q, "w", 1600), intArg(q, "h", 1000));
            f.validate();
            return "size " + f.getWidth() + "x" + f.getHeight();
        });
        settle(500);
        return r;
    }

    private static String closeWindow(final Map<String, String> q) throws Exception {
        final String r = onEdtAsync(() -> {
            final Window w = window(q);
            if (w instanceof Frame) {
                return "refusing to close the main frame";
            }
            w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING));
            if (w.isShowing()) {
                w.setVisible(false);
            }
            return "closed " + w.getClass().getName();
        }, 2000);
        settle(300);
        return r;
    }

    private static String invoke(final Map<String, String> q) throws Exception {
        final Class<?> cls = Class.forName(q.get("class"));
        final String method = q.get("method");
        final Object r = onEdtAsync(() -> {
            Object target = null;
            try {
                target = cls.getField("SINGLETON_INSTANCE").get(null);
            } catch (final NoSuchFieldException ignored) {
                // static call
            }
            final Method m = cls.getMethod(method);
            return String.valueOf(m.invoke(target));
        }, 3000);
        settle(500);
        return "invoked -> " + r;
    }

    // ------------------------------------------------------------------ lists, tables, combos

    private static void collectOfType(final Component c, final Class<?> type, final List<Component> out) {
        if (!c.isShowing()) {
            return;
        }
        if (type.isInstance(c)) {
            out.add(c);
        }
        if (c instanceof Container) {
            for (final Component child : ((Container) c).getComponents()) {
                collectOfType(child, type, out);
            }
        }
    }

    private static List<Component> showingOfType(final Class<?> type) {
        final List<Component> out = new ArrayList<>();
        for (final Window w : reverse(showingWindows())) {
            if (w instanceof RootPaneContainer) {
                collectOfType(((RootPaneContainer) w).getRootPane(), type, out);
            }
        }
        return out;
    }

    private static boolean matches(final String t, final String wanted, final String mode) {
        if (t == null) {
            return false;
        }
        switch (mode) {
            case "exact": return t.equalsIgnoreCase(wanted);
            case "regex": return t.matches(wanted);
            default: return t.toLowerCase().contains(wanted.toLowerCase());
        }
    }

    private static String select(final Map<String, String> q) throws Exception {
        final String wanted = q.getOrDefault("text", "");
        final String mode = q.getOrDefault("match", "contains");
        final boolean dbl = "1".equals(q.get("double"));
        final String r = onEdtAsync(() -> {
            for (final Component c : showingOfType(javax.swing.JList.class)) {
                final javax.swing.JList<?> l = (javax.swing.JList<?>) c;
                for (int i = 0; i < l.getModel().getSize(); i++) {
                    if (matches(String.valueOf(l.getModel().getElementAt(i)), wanted, mode)) {
                        l.setSelectedIndex(i);
                        l.ensureIndexIsVisible(i);
                        l.requestFocusInWindow();
                        if (dbl) {
                            final Rectangle b = l.getCellBounds(i, i);
                            mouseClick(l, new Point(b.x + b.width / 2, b.y + b.height / 2), 2, 1);
                        }
                        return "selected list row " + i + ": " + l.getModel().getElementAt(i);
                    }
                }
            }
            for (final Component c : showingOfType(javax.swing.JTable.class)) {
                final javax.swing.JTable t = (javax.swing.JTable) c;
                for (int row = 0; row < t.getRowCount(); row++) {
                    for (int col = 0; col < t.getColumnCount(); col++) {
                        if (matches(String.valueOf(t.getValueAt(row, col)), wanted, mode)) {
                            t.setRowSelectionInterval(row, row);
                            t.scrollRectToVisible(t.getCellRect(row, 0, true));
                            if (dbl) {
                                final Rectangle b = t.getCellRect(row, col, true);
                                mouseClick(t, new Point(b.x + b.width / 2, b.y + b.height / 2), 2, 1);
                            }
                            return "selected table row " + row + ": " + t.getValueAt(row, col);
                        }
                    }
                }
            }
            for (final Component c : showingOfType(JComboBox.class)) {
                final JComboBox<?> cb = (JComboBox<?>) c;
                for (int i = 0; i < cb.getItemCount(); i++) {
                    if (matches(String.valueOf(cb.getItemAt(i)), wanted, mode)) {
                        cb.setSelectedIndex(i);
                        return "selected combo item " + i + ": " + cb.getItemAt(i);
                    }
                }
            }
            return "no row matching '" + wanted + "'";
        }, 2000);
        settle(intArg(q, "wait", 400));
        return r;
    }

    private static String items(final Map<String, String> q) {
        final int max = intArg(q, "max", 50);
        final StringBuilder sb = new StringBuilder();
        for (final Component c : showingOfType(javax.swing.JList.class)) {
            final javax.swing.JList<?> l = (javax.swing.JList<?>) c;
            sb.append("list ").append(describe(l)).append(" (").append(l.getModel().getSize()).append(")\n");
            for (int i = 0; i < Math.min(max, l.getModel().getSize()); i++) {
                sb.append("  ").append(i).append(": ").append(l.getModel().getElementAt(i)).append('\n');
            }
        }
        for (final Component c : showingOfType(javax.swing.JTable.class)) {
            final javax.swing.JTable t = (javax.swing.JTable) c;
            sb.append("table ").append(describe(t)).append(" (").append(t.getRowCount()).append(")\n");
            for (int row = 0; row < Math.min(max, t.getRowCount()); row++) {
                sb.append("  ").append(row).append(':');
                for (int col = 0; col < t.getColumnCount(); col++) {
                    sb.append(" | ").append(t.getValueAt(row, col));
                }
                sb.append('\n');
            }
        }
        for (final Component c : showingOfType(JComboBox.class)) {
            final JComboBox<?> cb = (JComboBox<?>) c;
            sb.append("combo ").append(describe(cb)).append(" (").append(cb.getItemCount()).append(")\n");
        }
        return sb.length() == 0 ? "no lists" : sb.toString();
    }

    // ------------------------------------------------------------------ screenshots

    private static String screenshot(final Map<String, String> q) throws Exception {
        final String out = q.get("out");
        if (out == null || out.isEmpty()) {
            return "missing out=/abs/path.png";
        }
        settle(intArg(q, "wait", 300));
        final double scale = Double.parseDouble(q.getOrDefault("scale", "1"));
        final BufferedImage img = onEdt(() -> {
            final Window w = q.containsKey("window") ? window(q) : null;
            if (w != null) {
                return paintWindow(w, scale);
            }
            // compose: main frame, then any showing dialogs on top at their relative positions
            final List<Window> ws = showingWindows();
            final Window main = ws.get(0);
            final BufferedImage base = paintWindow(main, scale);
            final Graphics2D g = base.createGraphics();
            for (int i = 1; i < ws.size(); i++) {
                final Window d = ws.get(i);
                if (!(d instanceof RootPaneContainer) || d.getWidth() < 20) {
                    continue;
                }
                final BufferedImage di = paintWindow(d, scale);
                g.drawImage(di, (int) ((d.getX() - main.getX()) * scale), (int) ((d.getY() - main.getY()) * scale), null);
            }
            g.dispose();
            return base;
        });
        final File f = new File(out);
        if (f.getParentFile() != null) {
            f.getParentFile().mkdirs();
        }
        final String lower = out.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".bmp") || lower.endsWith(".jpg")) {
            // fast formats for frame capture (video): no alpha, little or no compression
            final BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
            final Graphics2D rg = rgb.createGraphics();
            rg.drawImage(img, 0, 0, null);
            rg.dispose();
            ImageIO.write(rgb, lower.endsWith(".bmp") ? "bmp" : "jpg", f);
        } else {
            ImageIO.write(img, "png", f);
        }
        return "saved " + f.getAbsolutePath() + " " + img.getWidth() + "x" + img.getHeight();
    }

    private static BufferedImage paintWindow(final Window w, final double scale) {
        final int width = Math.max(1, (int) Math.round(w.getWidth() * scale));
        final int height = Math.max(1, (int) Math.round(w.getHeight() * scale));
        final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.scale(scale, scale);
        if (w instanceof RootPaneContainer) {
            final JRootPane root = ((RootPaneContainer) w).getRootPane();
            final Point off = SwingUtilities.convertPoint(root, 0, 0, w);
            g.translate(off.x, off.y);
            root.paint(g);
        } else {
            w.paint(g);
        }
        g.dispose();
        return img;
    }
}
