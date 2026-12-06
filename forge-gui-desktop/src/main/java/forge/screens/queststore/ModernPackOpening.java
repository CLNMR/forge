package forge.screens.queststore;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import forge.ImageCache;
import forge.card.CardRarity;
import forge.item.PaperCard;
import forge.screens.home.quest.ModernQuestUi;
import forge.toolbox.FButton;
import forge.toolbox.FSkin;
import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;
import forge.view.FView;
import net.miginfocom.swing.MigLayout;

/**
 * Modern UI pack opening: the cards from a freshly bought pack lie face down over a dimmed
 * window and turn over one after another, commons first and the rarest last with a flare.
 */
public final class ModernPackOpening extends JDialog {
    private static final long serialVersionUID = 1L;
    private static final int FLIP_MS = 300, STEP_MS = 140;

    private final List<PaperCard> cards;
    private final long[] flipAt;
    private final String title, subtitle;
    private long start;
    private int hovered = -1;
    private final List<Rectangle> slots = new ArrayList<>();

    /** Shows the dialog modally; returns when the player closes it. */
    public static void show(final String title, final String message, final List<PaperCard> cards) {
        final ModernPackOpening d = new ModernPackOpening(FView.SINGLETON_INSTANCE.getFrame(), title, message, cards);
        d.setVisible(true);
        d.dispose();
    }

    private ModernPackOpening(final Window owner, final String title, final String message, final List<PaperCard> list) {
        super(owner, ModalityType.APPLICATION_MODAL);
        this.title = title;
        this.subtitle = list.size() + " cards";
        this.cards = new ArrayList<>(list);
        // reveal commons first and keep the rarest for last
        this.cards.sort(Comparator.comparingInt(ModernPackOpening::rank));
        this.flipAt = new long[cards.size()];
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        setBounds(owner.getBounds());

        final Stage stage = new Stage();
        final FButton revealAll = new FButton("Reveal all");
        final FButton done = new FButton("Done");
        done.setPrimary(true);
        done.setAttention(true);
        revealAll.addActionListener(e -> revealAll());
        done.addActionListener(e -> setVisible(false));
        final JPanel root = new JPanel(new MigLayout("insets 0, gap 0", "[grow,fill]", "[grow,fill][]")) {
            private static final long serialVersionUID = 1L;
            @Override
            protected void paintComponent(final Graphics g0) {
                // dimmed window with a warm light in the middle, behind the cards and the buttons
                final Graphics2D g = (Graphics2D) g0.create();
                final int W = getWidth(), H = getHeight();
                final float fadeIn = Math.min(1f, (System.currentTimeMillis() - (start - 450)) / 350f);
                g.setColor(new Color(4, 6, 10, Math.round(225 * fadeIn)));
                g.fillRect(0, 0, W, H);
                g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(W / 2f, H * 0.45f), W * 0.45f,
                        new float[] {0f, 1f}, new Color[] {ModernTheme.alpha(ModernTheme.ACCENT, Math.round(28 * fadeIn)), new Color(0, 0, 0, 0)}));
                g.fillRect(0, 0, W, H);
                g.dispose();
            }
        };
        root.setOpaque(false);
        final JPanel buttons = new JPanel(new MigLayout("insets 0 0 40 0, gap 12, ax center"));
        buttons.setOpaque(false);
        buttons.add(revealAll, "w 160!, h 44!");
        buttons.add(done, "w 200!, h 44!");
        root.add(stage, "grow, wrap");
        root.add(buttons, "growx");
        setContentPane(root);
        getRootPane().setOpaque(false);

        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            private static final long serialVersionUID = 1L;
            @Override public void actionPerformed(final java.awt.event.ActionEvent e) { setVisible(false); }
        });
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "reveal");
        getRootPane().getActionMap().put("reveal", new AbstractAction() {
            private static final long serialVersionUID = 1L;
            @Override public void actionPerformed(final java.awt.event.ActionEvent e) { revealAll(); }
        });

        start = System.currentTimeMillis() + 450;
        for (int i = 0; i < flipAt.length; i++) {
            flipAt[i] = start + (long) i * STEP_MS + (rank(cards.get(i)) >= 3 ? 350 : 0);
        }
        ModernFx.keepRepainting(root, () -> isVisible());
    }

    private void revealAll() {
        final long now = System.currentTimeMillis();
        for (int i = 0; i < flipAt.length; i++) {
            if (flipAt[i] > now) { flipAt[i] = now + i * 25L; }
        }
    }

    private static int rank(final PaperCard pc) {
        final CardRarity r = pc.getRarity();
        return r == CardRarity.MythicRare ? 4 : r == CardRarity.Rare ? 3 : r == CardRarity.Uncommon ? 2 : r == CardRarity.Special ? 2 : 1;
    }

    /** Dimmed backdrop, the title and the grid of cards turning over. */
    private final class Stage extends JComponent {
        private static final long serialVersionUID = 1L;

        Stage() {
            setOpaque(false);
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(final MouseEvent e) {
                    int h = -1;
                    for (int i = 0; i < slots.size(); i++) {
                        if (slots.get(i).contains(e.getPoint()) && System.currentTimeMillis() > flipAt[i] + FLIP_MS) { h = i; }
                    }
                    hovered = h;
                    setCursor(h >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(final MouseEvent e) {
                    // clicking a face-down card turns it over right away
                    final long now = System.currentTimeMillis();
                    for (int i = 0; i < slots.size(); i++) {
                        if (slots.get(i).contains(e.getPoint()) && flipAt[i] > now) { flipAt[i] = now; }
                    }
                }
            });
        }

        @Override
        public Dimension getPreferredSize() { return getParent() == null ? new Dimension(800, 600) : getParent().getSize(); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = ModernQuestUi.smooth(g0);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            final int W = ModernPackOpening.this.getWidth(), H = ModernPackOpening.this.getHeight();
            final long now = System.currentTimeMillis();
            final float fadeIn = Math.min(1f, (now - (start - 450)) / 350f);

            g.setFont(ModernQuestUi.bold(30f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(new Color(1f, 1f, 1f, fadeIn));
            g.drawString(title, (W - fm.stringWidth(title)) / 2, 74);
            g.setFont(ModernQuestUi.regular(15f));
            fm = g.getFontMetrics();
            g.setColor(ModernTheme.alpha(ModernTheme.TEXT_DIM, Math.round(255 * fadeIn)));
            g.drawString(subtitle, (W - fm.stringWidth(subtitle)) / 2, 100);

            // layout: up to eight per row, as large as fits
            final int n = cards.size();
            final int perRow = Math.min(n, n > 8 ? (int) Math.ceil(n / 2.0) : n);
            final int rows = (int) Math.ceil(n / (double) perRow);
            final int areaTop = 130, areaH = H - areaTop - 110;
            final int gap = 14;
            int cw = Math.min(190, (W - 120 - gap * (perRow - 1)) / Math.max(1, perRow));
            int ch = Math.round(cw * 1.4f);
            if (rows * ch + (rows - 1) * gap > areaH) {
                ch = (areaH - (rows - 1) * gap) / rows;
                cw = Math.round(ch / 1.4f);
            }
            slots.clear();
            final float sc = forge.gui.GuiBase.getInterface().getScreenScale();
            final BufferedImage back = FSkin.getSleeveImage(0);
            int hoveredIdx = -1;
            for (int i = 0; i < n; i++) {
                final int row = i / perRow, col = i % perRow;
                final int inRow = row == rows - 1 ? n - row * perRow : perRow;
                final int rowW = inRow * cw + (inRow - 1) * gap;
                final int x = (W - rowW) / 2 + col * (cw + gap);
                final int y = areaTop + (areaH - (rows * ch + (rows - 1) * gap)) / 2 + row * (ch + gap);
                slots.add(new Rectangle(x, y, cw, ch));
                if (i == hovered) { hoveredIdx = i; continue; }
                paintCard(g, i, x, y, cw, ch, now, back, sc, 1f);
            }
            if (hoveredIdx >= 0) {
                final Rectangle r = slots.get(hoveredIdx);
                final float z = 1.35f;
                final int zw = Math.round(r.width * z), zh = Math.round(r.height * z);
                paintCard(g, hoveredIdx, r.x + (r.width - zw) / 2, Math.max(8, r.y + (r.height - zh) / 2), zw, zh, now, back, sc, 1f);
            }
            g.dispose();
        }

        private void paintCard(final Graphics2D g0, final int i, final int x, final int y, final int w, final int h, final long now,
                final BufferedImage back, final float sc, final float alpha) {
            final Graphics2D g = (Graphics2D) g0.create();
            final PaperCard pc = cards.get(i);
            final float t = Math.max(0f, Math.min(1f, (now - flipAt[i]) / (float) FLIP_MS));
            final boolean faceUp = t >= 0.5f;
            final float sx = (float) Math.abs(Math.cos(Math.PI * t));
            final float arrive = Math.max(0f, Math.min(1f, (now - (start - 450) - i * 30) / 300f));
            final float lift = (float) (Math.sin(Math.PI * t) * 10);
            final int cx = x + w / 2;
            g.translate(cx, y + h / 2 - lift + (1 - arrive) * 30);
            g.scale(Math.max(0.02, sx), 1);
            g.translate(-w / 2.0, -h / 2.0);
            g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha * arrive));
            final float arc = w * 0.09f;
            final RoundRectangle2D rr = new RoundRectangle2D.Float(0, 0, w, h, arc, arc);
            final int rk = rank(pc);
            // the flare for rares and mythics once revealed
            final long since = now - flipAt[i] - FLIP_MS / 2;
            if (faceUp && rk >= 3) {
                final Color c = rk == 4 ? new Color(0xFF8A3D) : ModernTheme.ACCENT;
                final float burst = since < 900 ? 1f - since / 900f : 0f;
                for (int k = 6; k >= 1; k--) {
                    final float o = k * (2f + 4f * burst);
                    g.setColor(ModernTheme.alpha(c, Math.round((18 + 22 * burst) * (7 - k) / 2f)));
                    g.fill(new RoundRectangle2D.Float(-o, -o, w + o * 2, h + o * 2, arc + o * 2, arc + o * 2));
                }
            }
            g.setColor(new Color(0, 0, 0, 120));
            g.fill(new RoundRectangle2D.Float(2, 6, w, h, arc, arc));
            g.clip(rr);
            if (!faceUp) {
                if (back != null) {
                    g.drawImage(back, 0, 0, w, h, null);
                } else {
                    g.setColor(new Color(0x2B3A52));
                    g.fill(rr);
                }
            } else {
                final String key = pc.getImageKey(false);
                final BufferedImage orig = ImageCache.getOriginalImage(key, false, null);
                if (orig == null || ImageCache.isDefaultImage(orig)) {
                    forge.CachedCardImage.fetch(key, this::repaint);
                }
                final BufferedImage img = ImageCache.getImage(pc, Math.round(w * sc), Math.round(h * sc));
                g.setColor(Color.BLACK);
                g.fill(rr);
                if (img != null) { g.drawImage(img, 0, 0, w, h, null); }
            }
            g.setClip(null);
            g.setStroke(new BasicStroke(1f));
            g.setColor(new Color(255, 255, 255, 40));
            g.draw(rr);
            g.dispose();
        }
    }
}
