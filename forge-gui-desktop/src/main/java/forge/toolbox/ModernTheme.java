package forge.toolbox;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.io.InputStream;

import forge.localinstance.skin.FSkinProp;

/**
 * The modern UI design system: one palette, one type family, and the shared painters
 * that buttons, tabs, panels, inputs and lists use.
 * <p>
 * Colours are fixed here rather than read from the skin sprite, so every skin gets the same
 * clean, flat, high-contrast chrome; skins still provide icons and backgrounds.
 * Start Forge with {@code -Dforge.classicui=true} to get the original skin-driven look.
 */
public final class ModernTheme {
    private ModernTheme() { }

    public static final boolean ENABLED = !Boolean.getBoolean("forge.classicui");

    // ------------------------------------------------------------------ palette
    /** Window background, behind everything. */
    public static final Color BG = new Color(0x0D1117);
    /** Sidebars, panels and cards. */
    public static final Color SURFACE = new Color(0x151B24);
    /** Raised elements: inputs, buttons, table headers. */
    public static final Color SURFACE_2 = new Color(0x1C2430);
    /** Hover state over surfaces. */
    public static final Color SURFACE_3 = new Color(0x253041);
    /** Hairlines between areas. */
    public static final Color LINE = new Color(0x2A3444);
    public static final Color LINE_STRONG = new Color(0x3A475B);

    public static final Color TEXT = new Color(0xE9EDF3);
    public static final Color TEXT_DIM = new Color(0x9BA6B5);
    public static final Color TEXT_FAINT = new Color(0x6B7686);

    /** Primary accent: warm gold, used for the one thing that matters (current phase, primary action, selection rail). */
    public static final Color ACCENT = new Color(0xE8B04B);
    public static final Color ACCENT_HI = new Color(0xF5C76A);
    public static final Color ACCENT_LO = new Color(0xB9862E);
    public static final Color ON_ACCENT = new Color(0x1A1206);
    /** Secondary accent: cool blue for selection fills and links. */
    public static final Color BLUE = new Color(0x4C8DFF);
    public static final Color BLUE_SOFT = new Color(0x4C8DFF, false);
    public static final Color SELECTION = new Color(0x22406E);

    public static final Color DANGER = new Color(0xE5534B);
    public static final Color SUCCESS = new Color(0x3FB950);

    public static final int RADIUS = 8;
    public static final int RADIUS_SMALL = 6;

    /** Maps the classic skin colour slots onto the modern palette. */
    public static Color skinColor(final FSkinProp prop, final Color classic) {
        if (!ENABLED) {
            return classic;
        }
        switch (prop) {
            case CLR_THEME: return new Color(SURFACE.getRed(), SURFACE.getGreen(), SURFACE.getBlue(), 0xDC);
            case CLR_BORDERS: return LINE;
            case CLR_ZEBRA: return new Color(0x18202B);
            case CLR_HOVER: return SURFACE_3;
            case CLR_ACTIVE: return SELECTION;
            case CLR_INACTIVE: return SURFACE_2;
            case CLR_TEXT: return TEXT;
            case CLR_PHASE_INACTIVE_ENABLED: return new Color(0x2F5E9E);
            case CLR_PHASE_INACTIVE_DISABLED: return new Color(0x202835);
            case CLR_PHASE_ACTIVE_ENABLED: return ACCENT;
            case CLR_PHASE_ACTIVE_DISABLED: return new Color(0x8A6A33);
            case CLR_THEME2: return BG;
            case CLR_OVERLAY: return new Color(4, 6, 10, 200);
            default: return classic;
        }
    }

    // ------------------------------------------------------------------ fonts
    private static Font baseFont;

    /** Inter, bundled with the desktop app (SIL Open Font License). */
    public static Font baseFont() {
        if (baseFont == null) {
            try (InputStream in = ModernTheme.class.getResourceAsStream("/forge/fonts/Inter-Regular.ttf")) {
                baseFont = in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (final Exception e) {
                baseFont = null;
            }
        }
        return baseFont;
    }

    private static Font boldFont;

    /** Inter SemiBold: real bold glyphs instead of a synthesised bold. */
    public static Font boldFont() {
        if (boldFont == null) {
            try (InputStream in = ModernTheme.class.getResourceAsStream("/forge/fonts/Inter-SemiBold.ttf")) {
                boldFont = in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (final Exception e) {
                boldFont = null;
            }
        }
        return boldFont;
    }

    // ------------------------------------------------------------------ painting helpers
    public static Graphics2D smooth(final Graphics g0) {
        final Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    public static void fillRound(final Graphics2D g, final Color c, final double x, final double y, final double w, final double h, final double r) {
        g.setColor(c);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2));
    }

    public static void strokeRound(final Graphics2D g, final Color c, final double x, final double y, final double w, final double h, final double r, final float width) {
        g.setColor(c);
        g.setStroke(new BasicStroke(width));
        final double o = width / 2.0;
        g.draw(new RoundRectangle2D.Double(x + o, y + o, w - width, h - width, r * 2, r * 2));
    }

    public static Color mix(final Color a, final Color b, final double t) {
        final double u = 1 - t;
        return new Color((int) (a.getRed() * u + b.getRed() * t), (int) (a.getGreen() * u + b.getGreen() * t),
                (int) (a.getBlue() * u + b.getBlue() * t), (int) (a.getAlpha() * u + b.getAlpha() * t));
    }

    public static Color alpha(final Color c, final int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    /** Button visual states. */
    public enum State { NORMAL, HOVER, PRESSED, SELECTED, DISABLED }

    /**
     * Paints a rounded button body. {@code primary} buttons are gold, others are quiet raised surfaces.
     */
    public static void paintButton(final Graphics g0, final int w, final int h, final State s, final boolean primary, final boolean focused) {
        final Graphics2D g = (Graphics2D) smooth(g0.create());
        final double r = Math.min(RADIUS, h / 2.0);
        final double inset = 1;
        final double bw = w - inset * 2;
        final double bh = h - inset * 2;
        Color top;
        Color bottom;
        Color border;
        if (primary) {
            switch (s) {
                case HOVER: top = ACCENT_HI; bottom = ACCENT; border = ACCENT_HI; break;
                case PRESSED: top = ACCENT_LO; bottom = ACCENT; border = ACCENT_LO; break;
                case DISABLED: top = new Color(0x4A4130); bottom = new Color(0x3E3628); border = new Color(0x4A4130); break;
                default: top = mix(ACCENT_HI, ACCENT, 0.4); bottom = ACCENT; border = ACCENT_HI; break;
            }
        } else {
            switch (s) {
                case HOVER: top = new Color(0x2C3849); bottom = new Color(0x253041); border = LINE_STRONG; break;
                case PRESSED: top = new Color(0x18202B); bottom = new Color(0x1C2430); border = LINE_STRONG; break;
                case SELECTED: top = new Color(0x243650); bottom = new Color(0x1F2F47); border = new Color(0x3F6AA8); break;
                case DISABLED: top = new Color(0x171D26); bottom = new Color(0x171D26); border = new Color(0x222A36); break;
                default: top = new Color(0x232C3A); bottom = SURFACE_2; border = LINE_STRONG; break;
            }
        }
        if (s != State.PRESSED && s != State.DISABLED) {
            // soft drop shadow
            fillRound(g, new Color(0, 0, 0, 70), inset, inset + 1.5, bw, bh, r);
        }
        g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
        g.fill(new RoundRectangle2D.Double(inset, inset, bw, bh, r * 2, r * 2));
        strokeRound(g, border, inset, inset, bw, bh, r, 1f);
        if (s != State.PRESSED && s != State.DISABLED) {
            // inner top highlight
            g.setClip(new RoundRectangle2D.Double(inset + 1, inset + 1, bw - 2, bh - 2, r * 2 - 2, r * 2 - 2));
            g.setColor(new Color(255, 255, 255, primary ? 70 : 18));
            g.drawLine((int) (inset + r), (int) inset + 1, (int) (w - inset - r), (int) inset + 1);
            g.setClip(null);
        }
        if (focused && s != State.DISABLED) {
            strokeRound(g, alpha(primary ? ACCENT_HI : BLUE, 150), 0, 0, w, h, r + 1, 1.5f);
        }
        g.dispose();
    }

    /** Text colour for a button in the given state. */
    public static Color buttonText(final State s, final boolean primary) {
        if (s == State.DISABLED) {
            return primary ? new Color(0x8C7D5C) : TEXT_FAINT;
        }
        return primary ? ON_ACCENT : TEXT;
    }

    /** Paints a panel card: flat surface, hairline border, rounded corners. */
    public static void paintCard(final Graphics g0, final int x, final int y, final int w, final int h, final Color fill) {
        final Graphics2D g = (Graphics2D) smooth(g0.create());
        fillRound(g, fill, x, y, w, h, RADIUS);
        strokeRound(g, LINE, x, y, w, h, RADIUS, 1f);
        g.dispose();
    }

    /** Paints text centred in the box with a soft ellipsis when it does not fit. */
    public static void drawCentered(final Graphics2D g, final String text, final Font f, final Color c, final int w, final int h) {
        final int avail = w - 8;
        // Long labels ("Continue without attacking"): first a slightly smaller font, then two lines.
        if (g.getFontMetrics(f).stringWidth(text) > avail) {
            final Font smaller = f.deriveFont(Math.max(10f, f.getSize2D() * 0.86f));
            if (g.getFontMetrics(smaller).stringWidth(text) <= avail) {
                g.setFont(smaller);
                final FontMetrics sm = g.getFontMetrics();
                g.setColor(c);
                g.drawString(text, (w - sm.stringWidth(text)) / 2, (h - sm.getHeight()) / 2 + sm.getAscent());
                return;
            }
            final int space = text.lastIndexOf(' ', text.length() / 2 + 4);
            final FontMetrics sm = g.getFontMetrics(smaller);
            if (space > 0 && h >= 2 * sm.getHeight()) {
                final String a = text.substring(0, space), b = text.substring(space + 1);
                if (sm.stringWidth(a) <= avail && sm.stringWidth(b) <= avail) {
                    g.setFont(smaller);
                    g.setColor(c);
                    final int top = (h - 2 * sm.getHeight()) / 2;
                    g.drawString(a, (w - sm.stringWidth(a)) / 2, top + sm.getAscent());
                    g.drawString(b, (w - sm.stringWidth(b)) / 2, top + sm.getHeight() + sm.getAscent());
                    return;
                }
            }
        }
        g.setFont(f);
        final FontMetrics fm = g.getFontMetrics();
        String t = text;
        if (fm.stringWidth(t) > w - 8) {
            while (t.length() > 1 && fm.stringWidth(t + "…") > w - 8) {
                t = t.substring(0, t.length() - 1);
            }
            t = t + "…";
        }
        g.setColor(c);
        g.drawString(t, (w - fm.stringWidth(t)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
    }

    /** Flat app background used wherever the classic UI tiled its texture. */
    public static java.awt.image.BufferedImage textureBackground() {
        final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = img.createGraphics();
        g.setColor(BG);
        g.fillRect(0, 0, 64, 64);
        g.dispose();
        return img;
    }

    /** Battlefield backdrop: a quiet radial light in the middle fading to near black, with a faint seam between the two sides. */
    public static java.awt.image.BufferedImage matchBackground() {
        // An arena floor under the board (the left ~76% of the window): a lit centre, two faint
        // gold rings like the edge of a duelling circle, soft rays from above and a deep vignette.
        final int w = 1920;
        final int h = 1080;
        final float cx = w * 0.38f, cy = h * 0.5f;
        final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = smooth(img.createGraphics());
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(cx, cy), w * 0.7f,
                new float[] {0f, 0.35f, 0.7f, 1f},
                new Color[] {new Color(0x22324A), new Color(0x172334), new Color(0x0D141E), new Color(0x06090D)}));
        g.fillRect(0, 0, w, h);
        // warm light pooled in the middle
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(cx, cy), h * 0.55f,
                new float[] {0f, 1f}, new Color[] {new Color(232, 176, 75, 30), new Color(232, 176, 75, 0)}));
        g.fillRect(0, 0, w, h);
        // rays from above
        for (int i = 0; i < 7; i++) {
            final float x0 = cx - 520 + i * 170;
            final java.awt.geom.Path2D ray = new java.awt.geom.Path2D.Float();
            ray.moveTo(x0 - 30, 0);
            ray.lineTo(x0 + 30, 0);
            ray.lineTo(x0 + 150 + i * 12, h);
            ray.lineTo(x0 + 40 + i * 12, h);
            ray.closePath();
            g.setPaint(new java.awt.GradientPaint(0, 0, new Color(170, 200, 255, 9), 0, h * 0.75f, new Color(170, 200, 255, 0)));
            g.fill(ray);
        }
        // duelling circle
        g.setStroke(new java.awt.BasicStroke(2.2f));
        g.setColor(alpha(ACCENT, 40));
        g.draw(new java.awt.geom.Ellipse2D.Float(cx - w * 0.33f, cy - h * 0.36f, w * 0.66f, h * 0.72f));
        g.setStroke(new java.awt.BasicStroke(1.2f));
        g.setColor(alpha(ACCENT, 22));
        g.draw(new java.awt.geom.Ellipse2D.Float(cx - w * 0.27f, cy - h * 0.28f, w * 0.54f, h * 0.56f));
        g.setColor(alpha(ACCENT, 14));
        g.draw(new java.awt.geom.Ellipse2D.Float(cx - w * 0.4f, cy - h * 0.45f, w * 0.8f, h * 0.9f));
        // small rune ticks around the inner ring
        g.setColor(alpha(ACCENT, 34));
        for (int i = 0; i < 48; i++) {
            final double a = Math.PI * 2 * i / 48;
            final double rx = w * 0.27, ry = h * 0.28;
            final double x1 = cx + Math.cos(a) * rx, y1 = cy + Math.sin(a) * ry;
            final double x2 = cx + Math.cos(a) * (rx + (i % 4 == 0 ? 16 : 8)), y2 = cy + Math.sin(a) * (ry + (i % 4 == 0 ? 10 : 5));
            g.draw(new java.awt.geom.Line2D.Double(x1, y1, x2, y2));
        }
        // vignette
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(cx, cy), w * 0.62f,
                new float[] {0.55f, 1f}, new Color[] {new Color(0, 0, 0, 0), new Color(0, 0, 0, 150)}));
        g.fillRect(0, 0, w, h);
        // fine grain so large flat areas don't band
        final java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < 70000; i++) {
            final int x = rnd.nextInt(w);
            final int y = rnd.nextInt(h);
            g.setColor(rnd.nextBoolean() ? new Color(255, 255, 255, 6) : new Color(0, 0, 0, 12));
            g.fillRect(x, y, 1, 1);
        }
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ fields, checkboxes, radios

    /** Rounded outline for text fields and combo boxes; the component paints the fill (see {@link #paintFieldBackground}). */
    public static final class FieldBorder extends javax.swing.border.AbstractBorder {
        private final java.awt.Insets insets;

        public FieldBorder(final int top, final int left, final int bottom, final int right) {
            insets = new java.awt.Insets(top, left, bottom, right);
        }

        @Override
        public void paintBorder(final java.awt.Component c, final Graphics g0, final int x, final int y, final int w, final int h) {
            final Graphics2D g = smooth(g0.create());
            final boolean focus = c.hasFocus() || (c instanceof javax.swing.JComboBox && ((javax.swing.JComboBox<?>) c).isPopupVisible());
            strokeRound(g, !c.isEnabled() ? LINE : focus ? BLUE : LINE_STRONG, x, y, w, h, RADIUS_SMALL, focus ? 1.5f : 1f);
            g.dispose();
        }

        @Override
        public java.awt.Insets getBorderInsets(final java.awt.Component c) {
            return new java.awt.Insets(insets.top, insets.left, insets.bottom, insets.right);
        }

        @Override
        public java.awt.Insets getBorderInsets(final java.awt.Component c, final java.awt.Insets i) {
            i.set(insets.top, insets.left, insets.bottom, insets.right);
            return i;
        }
    }

    public static void paintFieldBackground(final java.awt.Component c, final Graphics g0) {
        final Graphics2D g = smooth(g0.create());
        fillRound(g, c.isEnabled() ? new Color(0x111720) : new Color(0x141A22), 0, 0, c.getWidth(), c.getHeight(), RADIUS_SMALL);
        g.dispose();
    }

    /** Checkbox icon: a rounded box that fills with gold and a check mark when selected. */
    public static final class CheckIcon implements javax.swing.Icon {
        private final int size;

        public CheckIcon(final int size0) {
            size = size0;
        }

        @Override
        public void paintIcon(final java.awt.Component c, final Graphics g0, final int x, final int y) {
            final Graphics2D g = smooth(g0.create());
            final javax.swing.ButtonModel m = c instanceof javax.swing.AbstractButton ? ((javax.swing.AbstractButton) c).getModel() : null;
            final boolean on = m != null && m.isSelected();
            final boolean hover = m != null && m.isRollover();
            final boolean enabled = c.isEnabled();
            if (on) {
                fillRound(g, enabled ? ACCENT : ACCENT_LO, x, y, size, size, 4);
                g.setColor(ON_ACCENT);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                final double s = size / 16.0;
                g.draw(new java.awt.geom.Line2D.Double(x + 4 * s, y + 8.5 * s, x + 7 * s, y + 11.5 * s));
                g.draw(new java.awt.geom.Line2D.Double(x + 7 * s, y + 11.5 * s, x + 12 * s, y + 5 * s));
            } else {
                fillRound(g, new Color(0x111720), x, y, size, size, 4);
                strokeRound(g, hover ? TEXT_DIM : enabled ? LINE_STRONG : LINE, x, y, size, size, 4, 1.2f);
            }
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    /** Radio icon: a ring that gains a gold centre when selected. */
    public static final class RadioIcon implements javax.swing.Icon {
        private final int size;

        public RadioIcon(final int size0) {
            size = size0;
        }

        @Override
        public void paintIcon(final java.awt.Component c, final Graphics g0, final int x, final int y) {
            final Graphics2D g = smooth(g0.create());
            final javax.swing.ButtonModel m = c instanceof javax.swing.AbstractButton ? ((javax.swing.AbstractButton) c).getModel() : null;
            final boolean on = m != null && m.isSelected();
            final boolean hover = m != null && m.isRollover();
            g.setColor(new Color(0x111720));
            g.fill(new java.awt.geom.Ellipse2D.Double(x, y, size, size));
            g.setColor(on ? ACCENT : hover ? TEXT_DIM : LINE_STRONG);
            g.setStroke(new BasicStroke(on ? 1.8f : 1.2f));
            g.draw(new java.awt.geom.Ellipse2D.Double(x + 0.75, y + 0.75, size - 1.5, size - 1.5));
            if (on) {
                final double d = size * 0.45;
                g.fill(new java.awt.geom.Ellipse2D.Double(x + (size - d) / 2, y + (size - d) / 2, d, d));
            }
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    /** Small chevron pointing down, centred on (cx, cy). */
    public static void drawChevronDown(final Graphics2D g, final Color c, final double cx, final double cy, final double r) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        final java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
        p.moveTo(cx - r, cy - r / 2);
        p.lineTo(cx, cy + r / 2);
        p.lineTo(cx + r, cy - r / 2);
        g.draw(p);
    }

    public static AlphaComposite composite(final float a) {
        return AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a);
    }
}
