package forge.toolbox;

import java.awt.Component;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

import javax.swing.Timer;

/**
 * Tiny animation engine for the modern UI: one 60 fps Swing timer drives every running
 * tween and every component that wants to be repainted while something on it moves
 * (pulsing glows). The timer stops by itself when nothing is running, so an idle
 * screen costs nothing.
 */
public final class ModernFx {
    private ModernFx() { }

    private static final class Tween {
        final long start;
        final int duration;
        final DoubleConsumer frame;
        final Runnable end;
        Tween(final int duration, final DoubleConsumer frame, final Runnable end) {
            this.start = System.nanoTime();
            this.duration = Math.max(1, duration);
            this.frame = frame;
            this.end = end;
        }
    }

    private static final class Live {
        final Component c;
        final BooleanSupplier stillNeeded;
        final boolean paint;
        Live(final Component c, final BooleanSupplier stillNeeded, final boolean paint) {
            this.c = c; this.stillNeeded = stillNeeded; this.paint = paint;
        }
    }

    private static final List<Tween> TWEENS = new ArrayList<>();
    private static final List<Live> LIVE = new ArrayList<>();
    private static final Timer TIMER = new Timer(16, e -> tick());
    private static long liveFrame;

    /** Runs onFrame(t) with t from 0 to 1 over the duration (on the EDT), then onEnd. */
    public static void animate(final int durationMs, final DoubleConsumer onFrame, final Runnable onEnd) {
        if (!ModernTheme.ENABLED) {
            onFrame.accept(1.0);
            if (onEnd != null) { onEnd.run(); }
            return;
        }
        TWEENS.add(new Tween(durationMs, onFrame, onEnd));
        onFrame.accept(0.0);
        if (!TIMER.isRunning()) { TIMER.start(); }
    }

    /** Repaints the component about 30 times a second for as long as the condition holds. */
    public static void keepRepainting(final Component c, final BooleanSupplier stillNeeded) {
        keepLive(c, stillNeeded, true);
    }

    /** Checks the condition about 30 times a second for as long as it holds, without repainting anything. */
    public static void keepChecking(final Component c, final BooleanSupplier stillNeeded) {
        keepLive(c, stillNeeded, false);
    }

    private static void keepLive(final Component c, final BooleanSupplier stillNeeded, final boolean paint) {
        if (!ModernTheme.ENABLED) { return; }
        for (final Live l : LIVE) {
            if (l.c == c) { return; }
        }
        LIVE.add(new Live(c, stillNeeded, paint));
        if (!TIMER.isRunning()) { TIMER.start(); }
    }

    private static void tick() {
        final long now = System.nanoTime();
        if (!TWEENS.isEmpty()) {
            final List<Tween> done = new ArrayList<>();
            for (final Tween t : new ArrayList<>(TWEENS)) {
                final double p = Math.min(1.0, (now - t.start) / 1e6 / t.duration);
                try {
                    t.frame.accept(p);
                } catch (final RuntimeException ex) {
                    done.add(t);
                    continue;
                }
                if (p >= 1.0) { done.add(t); }
            }
            TWEENS.removeAll(done);
            for (final Tween t : done) {
                if (t.end != null) {
                    try { t.end.run(); } catch (final RuntimeException ignored) { }
                }
            }
        }
        // continuous repaints run at half rate: plenty for a slow pulse
        if (!LIVE.isEmpty() && (liveFrame++ & 1) == 0) {
            for (final Iterator<Live> it = LIVE.iterator(); it.hasNext();) {
                final Live l = it.next();
                boolean keep;
                try {
                    keep = l.c.isShowing() && l.stillNeeded.getAsBoolean();
                } catch (final RuntimeException ex) {
                    keep = false;
                }
                if (!keep) { it.remove(); }
                if (l.paint) { l.c.repaint(); }
            }
        }
        if (TWEENS.isEmpty() && LIVE.isEmpty()) {
            TIMER.stop();
        }
    }

    // ------------------------------------------------------------------ easing and shared clocks

    public static double easeOutCubic(final double t) {
        final double u = 1 - t;
        return 1 - u * u * u;
    }

    /** Overshoots a little before settling: for things that pop in. */
    public static double easeOutBack(final double t) {
        final double c1 = 1.70158, c3 = c1 + 1;
        final double u = t - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    public static double easeInOut(final double t) {
        return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
    }

    /** A shared slow breathing value between 0 and 1 (period about 1.6 s), so all glows pulse together. */
    public static double pulse() {
        final double s = (System.nanoTime() / 1e9) * (Math.PI * 2 / 1.6);
        return 0.5 + 0.5 * Math.sin(s);
    }

    public static float lerp(final float a, final float b, final double t) {
        return (float) (a + (b - a) * t);
    }
}
