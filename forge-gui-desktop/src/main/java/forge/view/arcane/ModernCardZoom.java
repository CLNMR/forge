package forge.view.arcane;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import forge.ImageCache;
import forge.game.card.CardView;
import forge.gui.GuiBase;
import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;

/**
 * Modern UI hover preview: the card under the mouse grows out of the hand, or opens up beside
 * a battlefield tile, as a large readable card. Drawn on the frame's layered pane above
 * everything and transparent to the mouse, so clicks still reach the card underneath.
 */
public final class ModernCardZoom extends JComponent {
    private static final long serialVersionUID = 1L;
    private static ModernCardZoom instance;

    private java.awt.Component source;
    private java.util.function.BooleanSupplier stillHovered = () -> false;
    private Iterable<forge.game.player.PlayerView> viewers;
    private CardView card;
    private boolean fromHand;
    private Rectangle from = new Rectangle(), to = new Rectangle();
    private double t;          // 0 = at the source, 1 = fully open
    private float alpha;
    private boolean closing;
    private Timer delay;
    private long gen;

    private ModernCardZoom() {
        setOpaque(false);
        setFocusable(false);
    }

    @Override
    public boolean contains(final int x, final int y) {
        return false; // never take the mouse
    }

    static void show(final CardPanel panel, final boolean hand) {
        if (!ModernTheme.ENABLED || panel == null || panel.getCard() == null) { return; }
        if (!panel.getMatchUI().mayView(panel.getCard())) { return; }
        open(panel, new Rectangle(panel.getCardX(), panel.getCardY(), panel.getCardWidth(), panel.getCardHeight()),
                panel.getCard(), panel.getMatchUI().getLocalPlayers(), panel::isSelected, hand, hand ? 0 : 200);
    }

    /** Preview for any other component that stands for a card (a stack entry, a log line...). */
    public static void showFor(final javax.swing.JComponent comp, final CardView card, final forge.screens.match.CMatchUI matchUI,
            final java.util.function.BooleanSupplier hovered) {
        if (!ModernTheme.ENABLED || comp == null || card == null || !matchUI.mayView(card)) { return; }
        open(comp, new Rectangle(0, 0, comp.getWidth(), comp.getHeight()), card, matchUI.getLocalPlayers(), hovered, false, 150);
    }

    public static void hideFor(final java.awt.Component comp) {
        hide(comp);
    }

    private static void open(final java.awt.Component panel, final Rectangle anchorInPanel, final CardView cv,
            final Iterable<forge.game.player.PlayerView> viewers, final java.util.function.BooleanSupplier hovered,
            final boolean hand, final int delayMs) {
        final boolean anchorIsCardPanel = panel instanceof CardPanel;
        final JRootPane root = SwingUtilities.getRootPane(panel);
        if (root == null) { return; }
        final JLayeredPane lp = root.getLayeredPane();
        if (instance == null) { instance = new ModernCardZoom(); }
        final ModernCardZoom z = instance;
        if (z.getParent() != lp) {
            if (z.getParent() != null) { z.getParent().remove(z); }
            lp.add(z, JLayeredPane.DRAG_LAYER);
        }
        z.setBounds(0, 0, lp.getWidth(), lp.getHeight());
        if (z.delay != null) { z.delay.stop(); }
        final long myGen = ++z.gen;
        final Runnable open = () -> {
            if (myGen != z.gen || !panel.isShowing()) { return; }
            final Rectangle from = SwingUtilities.convertRectangle(anchorIsCardPanel ? panel.getParent() : panel, anchorInPanel, lp);
            z.open(panel, from, cv, viewers, hovered, hand, lp);
        };
        if (delayMs <= 0) {
            open.run();
        } else {
            z.delay = new Timer(delayMs, e -> open.run());
            z.delay.setRepeats(false);
            z.delay.start();
        }
    }

    static void hide(final java.awt.Component panel) {
        final ModernCardZoom z = instance;
        if (z == null) { return; }
        if (panel != null && z.source != null && z.source != panel) { return; }
        z.gen++;
        if (z.delay != null) { z.delay.stop(); }
        if (z.source == null || z.closing) { return; }
        z.closing = true;
        final float a0 = z.alpha;
        final double t0 = z.t;
        ModernFx.animate(110, p -> {
            z.alpha = (float) (a0 * (1 - p));
            z.t = t0 - (t0 * 0.25) * p;
            z.repaintCard();
        }, () -> {
            if (z.closing) {
                z.repaintCard();
                z.source = null;
                z.card = null;
                z.closing = false;
            }
        });
    }

    private void open(final java.awt.Component panel, final Rectangle fromRect, final CardView cv,
            final Iterable<forge.game.player.PlayerView> viewers0, final java.util.function.BooleanSupplier hovered,
            final boolean hand, final JLayeredPane lp) {
        source = panel;
        card = cv;
        viewers = viewers0;
        stillHovered = hovered;
        fromHand = hand;
        closing = false;
        from = fromRect;
        final int W = lp.getWidth(), H = lp.getHeight();
        if (hand) {
            final int zw = Math.max(250, Math.round(from.width * 1.5f));
            final int zh = Math.round(zw * CardPanel.ASPECT_RATIO);
            int x = from.x + from.width / 2 - zw / 2;
            int y = from.y + Math.round(from.height * 0.62f) - zh;
            x = Math.max(8, Math.min(W - zw - 8, x));
            y = Math.max(8, Math.min(H - zh - 8, y));
            to = new Rectangle(x, y, zw, zh);
        } else {
            // In a separate window (a card choice) the preview fills that window's height instead.
            final boolean ownWindow = SwingUtilities.getWindowAncestor(lp) != forge.Singletons.getView().getFrame();
            final int zh = ownWindow ? Math.max(260, Math.min(480, H - 24))
                    : Math.max(300, Math.min(440, Math.round(H * 0.46f)));
            final int zw = Math.round(zh / CardPanel.ASPECT_RATIO);
            final int gap = 16;
            int x = from.x + from.width + gap;
            if (x + zw > W - 8) { x = from.x - gap - zw; }
            int y = from.y + from.height / 2 - zh / 2;
            x = Math.max(8, Math.min(W - zw - 8, x));
            y = Math.max(8, Math.min(H - zh - 8, y));
            to = new Rectangle(x, y, zw, zh);
        }
        final double t0 = t > 0 && !closing ? t * 0.5 : 0;
        ModernFx.animate(hand ? 170 : 150, p -> {
            t = t0 + (1 - t0) * ModernFx.easeOutCubic(p);
            alpha = (float) Math.min(1, p * 2.5);
            repaintCard();
        }, null);
        ModernFx.keepChecking(this, () -> {
            if (source != null && !closing) {
                final java.awt.Window active = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
                final java.awt.Window own = SwingUtilities.getWindowAncestor(this);
                // A choice window need not have focus while the main window does; anything else in front hides it.
                final boolean frontOk = active == own || (active != null && active == forge.Singletons.getView().getFrame())
                        || (active == null && forge.automation.AutomationServer.isDrivingHover());
                if (!source.isShowing() || !stillHovered.getAsBoolean() || !frontOk) {
                    hide(null);
                }
            }
            return source != null;
        });
    }

    private BufferedImage baked, bakedFrom;

    /** Where the preview was last drawn, so the next frame repaints only that and its new place. */
    private Rectangle drawnArea;

    /**
     * Repaints the preview's old and new area. The component covers the whole window, so a plain
     * repaint() would repaint everything under it on every animation frame.
     */
    private void repaintCard() {
        final Rectangle now = source == null || card == null || from == null || to == null ? null : cardRect();
        if (now != null) { now.grow(14, 18); } // the soft shadow
        final Rectangle dirty = drawnArea == null ? now : now == null ? drawnArea : drawnArea.union(now);
        drawnArea = now;
        if (dirty != null) { repaint(dirty); }
    }

    private Rectangle cardRect() {
        final Rectangle r;
        if (fromHand) {
            r = new Rectangle(
                    (int) Math.round(from.x + (to.x - from.x) * t), (int) Math.round(from.y + (to.y - from.y) * t),
                    (int) Math.round(from.width + (to.width - from.width) * t), (int) Math.round(from.height + (to.height - from.height) * t));
        } else {
            final double s = 0.9 + 0.1 * t;
            final int w = (int) Math.round(to.width * s), h = (int) Math.round(to.height * s);
            r = new Rectangle(to.x + (to.width - w) / 2, to.y + (to.height - h) / 2, w, h);
        }
        return r;
    }

    @Override
    protected void paintComponent(final Graphics g0) {
        if (source == null || card == null || alpha <= 0.01f) { return; }
        final Rectangle r = cardRect();
        final float scale = GuiBase.getInterface().getScreenScale();
        final BufferedImage img = ImageCache.getImage(card, viewers,
                Math.round(to.width * scale), Math.round(to.height * scale));
        if (img == null) { return; }
        if (bakedFrom != img || baked == null) { // rounded once at full size: each frame is then a plain blit
            baked = forge.toolbox.RoundedImages.bake(img, img.getWidth(), img.getHeight(), img.getWidth() * 0.085f / 2);
            bakedFrom = img;
        }
        final Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        final float arc = r.width * 0.085f;
        // soft shadow
        for (int i = 6; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 16));
            g.fill(new RoundRectangle2D.Float(r.x - i * 1.5f, r.y + i * 2.5f, r.width + i * 3f, r.height + i * 1.5f, arc + i * 3, arc + i * 3));
        }
        g.setColor(Color.BLACK);
        g.fill(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, arc, arc));
        g.drawImage(baked, r.x, r.y, r.width, r.height, null);
        g.setColor(new Color(255, 255, 255, 50));
        g.draw(new RoundRectangle2D.Float(r.x + 0.5f, r.y + 0.5f, r.width - 1, r.height - 1, arc, arc));
        g.dispose();
    }
}
