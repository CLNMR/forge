package forge.toolbox.special;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import forge.gui.MouseUtil;
import forge.toolbox.FSkin;

/**
 * Shows phase labels, handles repainting and on/off states. A PhaseLabel
 * has "skip" and "active" states, meaning "this phase is (not) skipped" and
 * "this is the current phase".
 */
@SuppressWarnings("serial")
public class PhaseLabel extends JLabel {
    /** Tint used when a yield marker is targeted at this (player, phase) cell. */
    private static final Color YIELD_MARKER_COLOR = new Color(0xFFA528);

    private boolean enabled = true;
    private boolean active = false;
    private boolean hover = false;
    private boolean yieldMarked = false;
    private boolean pressed = false;
    private final Timer pressTimer;
    private Runnable onToggled;
    private Runnable onRightClick;


    /**
     * Shows phase labels, handles repainting and on/off states. A
     * PhaseLabel has "skip" and "active" states, meaning
     * "this phase is (not) skipped" and "this is the current phase".
     *
     * @param txt &emsp; Label text
     */
    public PhaseLabel(final String txt) {
        super(txt);
        this.setHorizontalTextPosition(SwingConstants.CENTER);
        this.setHorizontalAlignment(SwingConstants.CENTER);

        this.pressTimer = new Timer(90, e -> {
            this.pressed = false;
            this.repaintOnlyThisLabel();
        });
        this.pressTimer.setRepeats(false);

        this.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    if (PhaseLabel.this.onRightClick != null) {
                        PhaseLabel.this.onRightClick.run();
                    }
                    return;
                }
                PhaseLabel.this.pressed = true;
                PhaseLabel.this.pressTimer.restart();
                PhaseLabel.this.enabled = !PhaseLabel.this.enabled;
                if (PhaseLabel.this.onToggled != null) {
                    PhaseLabel.this.onToggled.run();
                }
                PhaseLabel.this.repaintOnlyThisLabel();
            }

            @Override
            public void mouseEntered(final MouseEvent e) {
                PhaseLabel.this.hover = true;
                MouseUtil.setCursor(Cursor.HAND_CURSOR);
                PhaseLabel.this.repaintOnlyThisLabel();
            }

            @Override
            public void mouseExited(final MouseEvent e) {
                PhaseLabel.this.hover = false;
                MouseUtil.resetCursor();
                PhaseLabel.this.repaintOnlyThisLabel();
            }
        });
    }

    public boolean isYieldMarked() {
        return yieldMarked;
    }

    public void setYieldMarked(final boolean b) {
        if (this.yieldMarked != b) {
            this.yieldMarked = b;
            repaintOnlyThisLabel();
        }
    }

    /**
     * Determines whether play pauses at this phase or not.
     *
     * @param b &emsp; boolean, true if play pauses
     */
    @Override
    public void setEnabled(final boolean b) {
        this.enabled = b;
    }

    /**
     * Determines whether play pauses at this phase or not.
     *
     * @return boolean
     */
    public boolean getEnabled() {
        return this.enabled;
    }

    /** Fires after the user toggles this label by clicking. */
    public void setOnToggled(final Runnable r) {
        this.onToggled = r;
    }

    /** Fires when the user right-clicks this label. */
    public void setOnRightClick(final Runnable r) {
        this.onRightClick = r;
    }

    /**
     * Makes this phase the current phase (or not).
     *
     * @param b &emsp; boolean, true if phase is current
     */
    public void setActive(final boolean b) {
        this.active = b;
        this.repaintOnlyThisLabel();
    }

    /**
     * Determines if this phase is the current phase (or not).
     *
     * @return boolean
     */
    public boolean getActive() {
        return this.active;
    }

    /** Prevent label from repainting the whole screen. */
    public void repaintOnlyThisLabel() {
        final Dimension d = PhaseLabel.this.getSize();
        repaint(0, 0, d.width, d.height);
    }

    @Override
    public void paintComponent(final Graphics g) {
        final int w = this.getWidth();
        final int h = this.getHeight();
        if (forge.toolbox.ModernTheme.ENABLED) {
            paintModern(g, w, h);
            return;
        }

        // Precedence: hover > yieldMarked > active/enabled combinations.
        if (this.hover) {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_HOVER));
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }
        else if (this.yieldMarked) {
            g.setColor(YIELD_MARKER_COLOR);
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }
        else if (this.active && this.enabled) {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_PHASE_ACTIVE_ENABLED));
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }
        else if (!this.active && this.enabled) {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_PHASE_INACTIVE_ENABLED));
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }
        else if (this.active && !this.enabled) {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_PHASE_ACTIVE_DISABLED));
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }
        else {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_PHASE_INACTIVE_DISABLED));
            g.fillRoundRect(1, 1, w - 2, h - 2, 5, 5);
        }

        // raised = stop; hover previews the toggle, holding dips to pressed for click feedback
        final boolean raised = !this.pressed && (this.hover ? !this.enabled : this.enabled);
        drawBevel(g, w, h, raised);
        if (this.pressed) {
            drawPressOverlay(g, w, h);
        }

        if (this.yieldMarked) {
            drawChevron(g, w, h);
        } else {
            super.paintComponent(g);
        }
    }

    /**
     * Modern chip: a stop is a filled slate pill, no stop is just faint text, the current step is gold.
     * Hover outlines the chip in blue to preview the toggle.
     */
    private void paintModern(final Graphics g, final int w, final int h) {
        final Graphics2D g2 = forge.toolbox.ModernTheme.smooth(g.create());
        final double x = 2;
        final double y = 1.5;
        final double cw = w - 4;
        final double ch = h - 3;
        final double r = Math.min(6, ch / 2);
        Color text;
        if (this.yieldMarked) {
            forge.toolbox.ModernTheme.fillRound(g2, YIELD_MARKER_COLOR, x, y, cw, ch, r);
            text = Color.BLACK;
        } else if (this.active) {
            if (this.enabled) {
                forge.toolbox.ModernTheme.fillRound(g2, forge.toolbox.ModernTheme.alpha(forge.toolbox.ModernTheme.ACCENT, 60), x - 1.5, y - 1, cw + 3, ch + 2, r + 1.5);
                g2.setPaint(new GradientPaint(0, (float) y, forge.toolbox.ModernTheme.ACCENT_HI, 0, (float) (y + ch), forge.toolbox.ModernTheme.ACCENT));
                g2.fill(new RoundRectangle2D.Double(x, y, cw, ch, r * 2, r * 2));
                text = forge.toolbox.ModernTheme.ON_ACCENT;
            } else {
                forge.toolbox.ModernTheme.fillRound(g2, new Color(0x2A2416), x, y, cw, ch, r);
                forge.toolbox.ModernTheme.strokeRound(g2, forge.toolbox.ModernTheme.ACCENT, x, y, cw, ch, r, 1.4f);
                text = forge.toolbox.ModernTheme.ACCENT;
            }
        } else if (this.enabled) {
            forge.toolbox.ModernTheme.fillRound(g2, new Color(0x2A3647), x, y, cw, ch, r);
            text = forge.toolbox.ModernTheme.TEXT;
        } else {
            forge.toolbox.ModernTheme.strokeRound(g2, new Color(0x222B37), x, y, cw, ch, r, 1f);
            text = forge.toolbox.ModernTheme.TEXT_FAINT;
        }
        if (this.hover) {
            forge.toolbox.ModernTheme.strokeRound(g2, forge.toolbox.ModernTheme.BLUE, x, y, cw, ch, r, 1.4f);
        }
        if (this.pressed) {
            forge.toolbox.ModernTheme.fillRound(g2, new Color(0, 0, 0, 60), x, y, cw, ch, r);
        }
        if (this.yieldMarked) {
            g2.dispose();
            drawChevron(g, w, h);
            return;
        }
        forge.toolbox.ModernTheme.drawCentered(g2, getText(), forge.toolbox.FSkin.getBoldFont(11).getBaseFont(), text, w, h);
        g2.dispose();
    }

    /** Darkens the chip briefly while it is pressed, so a click reads as a physical push before the new state settles. */
    private void drawPressOverlay(final Graphics g, final int w, final int h) {
        final Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0, 0, 0, 55));
            g2.fill(new RoundRectangle2D.Float(1, 1, w - 2, h - 2, 5, 5));
        } finally {
            g2.dispose();
        }
    }

    /** Shades the filled chip into a raised or pressed-in button without altering its skin colour. */
    private void drawBevel(final Graphics g, final int w, final int h, final boolean raised) {
        final Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            final RoundRectangle2D rr = new RoundRectangle2D.Float(1, 1, w - 2, h - 2, 5, 5);
            g2.clip(rr);
            final Color top = raised ? new Color(255, 255, 255, 42) : new Color(0, 0, 0, 50);
            final Color bottom = raised ? new Color(0, 0, 0, 38) : new Color(255, 255, 255, 18);
            g2.setPaint(new GradientPaint(0, 1, top, 0, h - 1, bottom));
            g2.fill(rr);

            // Soft top rim: a bright top-edge highlight — the light-based "raised" cue for a dark panel
            final int rimAlpha = raised ? 85 : 20;
            g2.setPaint(new GradientPaint(0, 1, new Color(255, 255, 255, rimAlpha), 0, 3, new Color(255, 255, 255, 0)));
            g2.fill(rr);
        } finally {
            g2.dispose();
        }
    }

    private void drawChevron(final Graphics g, final int w, final int h) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Color.BLACK);
            // Two back-to-back triangles — total width is `size`, total height is `size`.
            int size = Math.max(6, (int) (h * 0.55));
            int x = (w - size) / 2;
            int y = (h - size) / 2;
            int[] xs1 = {x, x + size / 2, x};
            int[] ys1 = {y, y + size / 2, y + size};
            g2.fillPolygon(xs1, ys1, 3);
            int[] xs2 = {x + size / 2, x + size, x + size / 2};
            int[] ys2 = {y, y + size / 2, y + size};
            g2.fillPolygon(xs2, ys2, 3);
        } finally {
            g2.dispose();
        }
    }
}
