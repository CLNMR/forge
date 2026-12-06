package forge.screens.match;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Rectangle;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;

import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;

/** Modern UI: a band that sweeps across the board when the turn passes ("Your turn"). */
final class ModernTurnBanner extends JComponent {
    private static final long serialVersionUID = 1L;
    private static final int MS = 1900;
    private static ModernTurnBanner instance;

    private String title = "", subtitle = "";
    private boolean mine;
    private Rectangle area = new Rectangle();
    private double t = 1;

    private ModernTurnBanner() {
        setOpaque(false);
        setFocusable(false);
    }

    @Override
    public boolean contains(final int x, final int y) {
        return false;
    }

    /** @param board the region to centre on, in the coordinates of {@code anchor} */
    static void show(final JComponent anchor, final Rectangle board, final String title, final String subtitle, final boolean mine) {
        if (!ModernTheme.ENABLED || anchor == null) { return; }
        final JRootPane root = SwingUtilities.getRootPane(anchor);
        if (root == null) { return; }
        final JLayeredPane lp = root.getLayeredPane();
        if (instance == null) { instance = new ModernTurnBanner(); }
        final ModernTurnBanner b = instance;
        if (b.getParent() != lp) {
            if (b.getParent() != null) { b.getParent().remove(b); }
            lp.add(b, JLayeredPane.PALETTE_LAYER);
        }
        b.setBounds(0, 0, lp.getWidth(), lp.getHeight());
        b.area = SwingUtilities.convertRectangle(anchor, board, lp);
        b.title = title;
        b.subtitle = subtitle;
        b.mine = mine;
        ModernFx.animate(MS, p -> { b.t = p; b.repaint(); }, () -> { b.t = 1; b.repaint(); });
    }

    @Override
    protected void paintComponent(final Graphics g0) {
        if (t >= 1 || area.width <= 0) { return; }
        // in 0..0.15, hold, out 0.8..1
        final double in = Math.min(1, t / 0.15), out = t < 0.8 ? 1 : Math.max(0, 1 - (t - 0.8) / 0.2);
        final float a = (float) (ModernFx.easeOutCubic(in) * out);
        if (a <= 0.01f) { return; }
        final Graphics2D g = ModernTheme.smooth(g0.create());
        final int bh = 96;
        final int cy = area.y + area.height / 2;
        final double widen = ModernFx.easeOutCubic(in);
        final int bw = (int) Math.round(area.width * (0.55 + 0.45 * widen));
        final int bx = area.x + (area.width - bw) / 2;
        final int by = cy - bh / 2;
        final Color edge = mine ? ModernTheme.ACCENT : new Color(0xFF6B61);
        // dark band fading out at the ends
        g.setPaint(new LinearGradientPaint(bx, 0, bx + bw, 0, new float[] {0f, 0.25f, 0.75f, 1f},
                new Color[] {new Color(5, 7, 11, 0), new Color(5, 7, 11, Math.round(215 * a)),
                        new Color(5, 7, 11, Math.round(215 * a)), new Color(5, 7, 11, 0)}));
        g.fillRect(bx, by, bw, bh);
        // light lines along the edges
        final LinearGradientPaint line = new LinearGradientPaint(bx, 0, bx + bw, 0, new float[] {0f, 0.5f, 1f},
                new Color[] {ModernTheme.alpha(edge, 0), ModernTheme.alpha(edge, Math.round(230 * a)), ModernTheme.alpha(edge, 0)});
        g.setPaint(line);
        g.fillRect(bx, by, bw, 2);
        g.fillRect(bx, by + bh - 2, bw, 2);
        g.setPaint(new GradientPaint(0, by, ModernTheme.alpha(edge, Math.round(40 * a)), 0, by + 30, ModernTheme.alpha(edge, 0)));
        g.fillRect(bx + bw / 4, by + 2, bw / 2, 30);
        // text slides in slightly
        final Font f = ModernTheme.boldFont().deriveFont(40f);
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        final int slide = (int) Math.round((1 - ModernFx.easeOutCubic(in)) * 40);
        g.setColor(new Color(1f, 1f, 1f, a));
        g.drawString(title, area.x + (area.width - fm.stringWidth(title)) / 2 - slide, by + 52);
        g.setFont(ModernTheme.baseFont().deriveFont(15f));
        fm = g.getFontMetrics();
        g.setColor(ModernTheme.alpha(edge, Math.round(255 * a)));
        g.drawString(subtitle, area.x + (area.width - fm.stringWidth(subtitle)) / 2 + slide, by + 78);
        g.dispose();
    }
}
