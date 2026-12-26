/*
 * Forge: Play Magic: the Gathering.
 * Copyright (C) 2011  Forge Team
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package forge.screens.match.views;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.Border;
import javax.swing.border.LineBorder;

import forge.deck.CommanderBracketCalculator;
import forge.deck.Deck;
import forge.game.GameType;
import forge.game.card.CounterEnumType;
import forge.game.GameView;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;
import forge.gui.framework.DragCell;
import forge.gui.framework.DragTab;
import forge.gui.framework.EDocID;
import forge.gui.framework.IVDoc;
import forge.localinstance.skin.FSkinProp;
import forge.screens.match.CMatchUI;
import forge.screens.match.controllers.CField;
import forge.toolbox.FLabel;
import forge.toolbox.FScrollPane;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinImage;
import forge.toolbox.FSkin.SkinnedPanel;
import forge.toolbox.special.PhaseIndicator;
import forge.toolbox.special.PlayerDetailsPanel;
import forge.util.AITimeoutTracker;
import forge.util.Localizer;
import forge.view.arcane.PlayArea;
import net.miginfocom.swing.MigLayout;

/** 
 * Assembles Swing components of a player field instance.
 * 
 * <br><br><i>(V at beginning of class name denotes a view class.)</i>
 */
public class VField implements IVDoc<CField> {
    /** Faint gold seam across the top of the local player's battlefield, where the two sides meet. */
    private static final class SeamBorder extends javax.swing.border.AbstractBorder {
        private static final long serialVersionUID = 1L;
        @Override
        public void paintBorder(final java.awt.Component c, final Graphics g, final int x, final int y, final int w, final int h) {
            final java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            final Color a = forge.toolbox.ModernTheme.ACCENT;
            g2.setPaint(new java.awt.LinearGradientPaint(x, 0, x + w, 0, new float[] {0f, 0.5f, 1f},
                    new Color[] {forge.toolbox.ModernTheme.alpha(a, 0), forge.toolbox.ModernTheme.alpha(a, 90), forge.toolbox.ModernTheme.alpha(a, 0)}));
            g2.fillRect(x, y, w, 1);
            g2.setPaint(new java.awt.GradientPaint(0, y, new Color(120, 150, 190, 9), 0, y + 40, new Color(120, 150, 190, 0)));
            g2.fillRect(x, y + 1, w, 40);
            g2.dispose();
        }
        @Override
        public java.awt.Insets getBorderInsets(final java.awt.Component c) {
            return new java.awt.Insets(1, 0, 0, 0);
        }
    }

    private final static int LIFE_CRITICAL = 5;
    private final static int POISON_CRITICAL = 8;

    // Fields used with interface IVDoc
    private final CField control;
    private DragCell parentCell;
    private final EDocID docID;
    private final DragTab tab = new DragTab(Localizer.getInstance().getMessage("lblField"));

    // Other fields
    private final CMatchUI matchUI;
    private final PlayerView player;
    private boolean commanderBracketTooltipCalculated = false;
    private String commanderBracketTooltipLine;

    // Top-level containers
    private final FScrollPane scroller = new FScrollPane(false);
    private final PlayArea tabletop;
    private final SkinnedPanel avatarArea = new SkinnedPanel() {
        @Override
        protected void paintComponent(final Graphics g) {
            if (forge.toolbox.ModernTheme.ENABLED) {
                paintModernAvatar(g);
                return;
            }
            super.paintComponent(g);
            if (forge.toolbox.ModernTheme.ENABLED && lblLife.getParent() == this) {
                final java.awt.Graphics2D g2 = forge.toolbox.ModernTheme.smooth(g.create());
                final Rectangle r = lblLife.getBounds();
                final int pw = Math.min(r.width - 8, 76);
                final int px = r.x + (r.width - pw) / 2;
                forge.toolbox.ModernTheme.fillRound(g2, new Color(0x0A0E13), px, r.y + 2, pw, r.height - 4, (r.height - 4) / 2.0);
                forge.toolbox.ModernTheme.strokeRound(g2, forge.toolbox.ModernTheme.LINE_STRONG, px, r.y + 2, pw, r.height - 4, (r.height - 4) / 2.0, 1f);
                g2.dispose();
            }
        }

        @Override
        protected void paintChildren(final Graphics g) {
            if (forge.toolbox.ModernTheme.ENABLED) {
                return; // everything is drawn by paintModernAvatar
            }
            super.paintChildren(g);
            paintAITimeoutBar(g);
        }

        @Override
        public boolean contains(final int x, final int y) {
            if (!forge.toolbox.ModernTheme.ENABLED) {
                return super.contains(x, y);
            }
            // only the portrait and life badge react to the mouse, not the empty strip around them
            final int d = getHeight() - 6;
            final int cx = getWidth() / 2;
            return Math.abs(x - cx) <= d / 2 + 6 && y >= 0 && y < getHeight();
        }
    };

    /** Height of the strip holding the avatar, card counts and phase steps in the modern UI. */
    private static final int STRIP_H = 76;
    /** Below this width the strip stacks counts and steps beside the portrait instead of flanking it. */
    private static final int NARROW_W = 1150;
    private boolean narrowStrip;
    /** Extra strip height a narrow field uses for its own row of steps. */
    private static final int NARROW_PHASE_ROW = 28;
    private boolean avatarHover;
    private SkinImage avatarImage;
    private final boolean mirrored;

    /** Modern UI: round portrait with a ring that shows hover/targeting state and the life total on a badge. */
    private void paintModernAvatar(final Graphics g0) {
        if (player == null) { return; }
        final java.awt.Graphics2D g = forge.toolbox.ModernTheme.smooth(g0.create());
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        final int w = avatarArea.getWidth(), h = avatarArea.getHeight();
        final int d = h - 8;
        final int cx = w / 2, x = cx - d / 2, y = 2;
        final boolean highlighted = isHighlighted();
        final boolean selectable = control.getMatchUI().isSelectable(player);
        final GameView gv = matchUI.getGameView();
        final boolean myTurn = gv != null && player.equals(gv.getPlayerTurn());
        final Color ring = highlighted ? forge.toolbox.ModernTheme.DANGER
                : selectable ? forge.toolbox.ModernTheme.ACCENT
                : avatarHover ? forge.toolbox.ModernTheme.TEXT
                : myTurn ? forge.toolbox.ModernTheme.ACCENT_LO : forge.toolbox.ModernTheme.LINE_STRONG;
        final long sinceLife = System.currentTimeMillis() - lifeChangedAt;
        final float lifeT = lifeChangedAt == 0 ? 1f : Math.min(1f, sinceLife / (float) LIFE_ANIM_MS);
        if (lifeT < 1f) {
            final Color flash = lifeDelta < 0 ? forge.toolbox.ModernTheme.DANGER : forge.toolbox.ModernTheme.SUCCESS;
            final float k = Math.max(0f, 1f - lifeT * 1.6f);
            for (int i = 6; i >= 1; i--) {
                g.setColor(forge.toolbox.ModernTheme.alpha(flash, Math.round(k * 30 * (7 - i) / 2f)));
                g.fill(new java.awt.geom.Ellipse2D.Float(x - i * 2f, y - i * 2f, d + i * 4f, d + i * 4f));
            }
        }
        if (highlighted || selectable) {
            for (int i = 4; i >= 1; i--) {
                g.setColor(forge.toolbox.ModernTheme.alpha(ring, 22 * (5 - i)));
                g.fill(new java.awt.geom.Ellipse2D.Float(x - i * 1.6f, y - i * 1.6f, d + i * 3.2f, d + i * 3.2f));
            }
        }
        g.setColor(new Color(0, 0, 0, 120));
        g.fill(new java.awt.geom.Ellipse2D.Float(x, y + 2, d, d));
        final java.awt.Shape oldClip = g.getClip();
        g.clip(new java.awt.geom.Ellipse2D.Float(x, y, d, d));
        g.setColor(forge.toolbox.ModernTheme.SURFACE_2);
        g.fillRect(x, y, d, d);
        if (avatarImage != null) {
            FSkin.drawImage(g, avatarImage, x, y, d, d);
        }
        g.setClip(oldClip);
        g.setColor(ring);
        g.setStroke(new java.awt.BasicStroke(highlighted || selectable ? 3f : 2f));
        g.draw(new java.awt.geom.Ellipse2D.Float(x + 1, y + 1, d - 2, d - 2));

        // AI "thinking" countdown as an arc around the portrait
        final float frac = AITimeoutTracker.getRemainingFraction(aiTimeoutKey());
        if (frac >= 0f) {
            g.setColor(frac > 0.5f ? forge.toolbox.ModernTheme.SUCCESS : frac > 0.25f ? BAR_AMBER : forge.toolbox.ModernTheme.DANGER);
            g.setStroke(new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Arc2D.Float(x - 3, y - 3, d + 6, d + 6, 90, -360 * frac, java.awt.geom.Arc2D.OPEN));
        }

        // life badge across the bottom of the portrait
        final int life = player.getLife();
        final String lifeText = String.valueOf(life);
        final float pop = lifeT < 1f ? (float) (1 + 0.25 * Math.sin(Math.PI * Math.min(1f, lifeT * 3f))) : 1f;
        g.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(17f * pop));
        java.awt.FontMetrics fm = g.getFontMetrics();
        final int bh = Math.round(24 * pop), bw = Math.max(Math.round(44 * pop), fm.stringWidth(lifeText) + 22);
        final int bx = cx - bw / 2, by = h - bh - 1;
        g.setColor(new Color(0, 0, 0, 120));
        g.fill(new java.awt.geom.RoundRectangle2D.Float(bx, by + 1.5f, bw, bh, bh, bh));
        g.setColor(new Color(0x0A0E13));
        g.fill(new java.awt.geom.RoundRectangle2D.Float(bx, by, bw, bh, bh, bh));
        g.setStroke(new java.awt.BasicStroke(1.2f));
        g.setColor(life <= LIFE_CRITICAL ? forge.toolbox.ModernTheme.DANGER : forge.toolbox.ModernTheme.alpha(forge.toolbox.ModernTheme.ACCENT, 200));
        g.draw(new java.awt.geom.RoundRectangle2D.Float(bx + 0.5f, by + 0.5f, bw - 1, bh - 1, bh, bh));
        g.setColor(life <= LIFE_CRITICAL ? forge.toolbox.ModernTheme.DANGER : forge.toolbox.ModernTheme.TEXT);
        g.drawString(lifeText, cx - fm.stringWidth(lifeText) / 2, by + (bh - fm.getHeight()) / 2 + fm.getAscent());

        // the change floats up from the badge and fades
        if (lifeT < 1f && lifeDelta != 0) {
            final String dt = (lifeDelta > 0 ? "+" : "\u2212") + Math.abs(lifeDelta);
            g.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(20f));
            final java.awt.FontMetrics dfm = g.getFontMetrics();
            final float rise = (float) forge.toolbox.ModernFx.easeOutCubic(Math.min(1f, lifeT * 1.3f)) * 44f;
            final float fade = lifeT < 0.65f ? 1f : Math.max(0f, 1f - (lifeT - 0.65f) / 0.35f);
            final int tx = cx + bw / 2 + 8;
            final int ty = Math.round(by + bh - 2 - rise);
            g.setColor(new Color(0f, 0f, 0f, 0.6f * fade));
            g.drawString(dt, tx + 1, ty + 2);
            final Color dc = lifeDelta < 0 ? new Color(0xFF6B61) : new Color(0x5BD38A);
            g.setColor(new Color(dc.getRed() / 255f, dc.getGreen() / 255f, dc.getBlue() / 255f, fade));
            g.drawString(dt, tx, ty);
        }

        // name to the left of the portrait
        g.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(12.5f));
        fm = g.getFontMetrics();
        final String name = player.getName();
        g.setColor(forge.toolbox.ModernTheme.TEXT_DIM);
        g.drawString(name, x - 12 - fm.stringWidth(name), y + d / 2 + fm.getAscent() / 2 - 1);

        // player counters (poison, energy, ...) to the right of the portrait
        int px = x + d + 12;
        final Object[][] counters = {
                {CounterEnumType.POISON, FSkinProp.IMG_POISON, POISON_CRITICAL},
                {CounterEnumType.ENERGY, FSkinProp.IMG_ENERGY, Integer.MAX_VALUE},
                {CounterEnumType.EXPERIENCE, FSkinProp.IMG_EXPERIENCE, Integer.MAX_VALUE},
                {CounterEnumType.RAD, FSkinProp.IMG_RAD, Integer.MAX_VALUE},
                {CounterEnumType.TICKET, FSkinProp.IMG_TICKET, Integer.MAX_VALUE}};
        g.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(13f));
        fm = g.getFontMetrics();
        for (final Object[] c : counters) {
            final int n = player.getCounters((CounterEnumType) c[0]);
            if (n <= 0) { continue; }
            final String t = String.valueOf(n);
            final int cw = 30 + fm.stringWidth(t), ch = 24, cy = y + d / 2 - ch / 2;
            forge.toolbox.ModernTheme.fillRound(g, new Color(10, 13, 18, 215), px, cy, cw, ch, ch / 2.0);
            forge.toolbox.ModernTheme.strokeRound(g, forge.toolbox.ModernTheme.LINE_STRONG, px + 0.5, cy + 0.5, cw - 1, ch - 1, ch / 2.0, 1f);
            FSkin.drawImage(g, FSkin.getImage((FSkinProp) c[1]), px + 5, cy + 4, 16, 16);
            g.setColor(n >= (Integer) c[2] ? forge.toolbox.ModernTheme.DANGER : forge.toolbox.ModernTheme.TEXT);
            g.drawString(t, px + 25, cy + (ch - fm.getHeight()) / 2 + fm.getAscent());
            px += cw + 6;
        }
        g.dispose();
    }

    /** Modern UI: battlefield fills the cell; a strip along the outer edge carries avatar, counts and steps. */
    private final class ModernFieldLayout implements java.awt.LayoutManager {
        @Override public void addLayoutComponent(final String name, final java.awt.Component comp) { }
        @Override public void removeLayoutComponent(final java.awt.Component comp) { }
        @Override public java.awt.Dimension preferredLayoutSize(final java.awt.Container parent) { return parent.getSize(); }
        @Override public java.awt.Dimension minimumLayoutSize(final java.awt.Container parent) { return new java.awt.Dimension(0, 0); }
        @Override
        public void layoutContainer(final java.awt.Container parent) {
            final int w = parent.getWidth(), h = parent.getHeight();
            final boolean narrow = w < NARROW_W;
            if (narrow != narrowStrip) {
                narrowStrip = narrow;
                detailsPanel.setChipsAlignRight(mirrored && !narrow);
            }
            if (narrow) {
                // Narrow field (one of several opponents side by side): portrait and card counts
                // in one row, the steps on a full-width row on the battlefield side of it.
                final int sh = STRIP_H + NARROW_PHASE_ROW;
                final int stripY = mirrored ? 0 : h - sh;
                scroller.setBounds(0, mirrored ? sh : 0, w, h - sh);
                final int rowY = mirrored ? stripY : stripY + NARROW_PHASE_ROW;
                final int aw = 230, x0 = aw + 4;
                avatarArea.setBounds(0, rowY, aw, STRIP_H);
                detailsPanel.setBounds(x0, rowY + (STRIP_H - 28) / 2, Math.max(0, w - x0 - 8), 28);
                phaseIndicator.setBounds(10, mirrored ? stripY + STRIP_H : stripY + 2, Math.max(0, w - 20), 24);
                return;
            }
            final int stripY = mirrored ? 0 : h - STRIP_H;
            scroller.setBounds(0, mirrored ? STRIP_H : 0, w, h - STRIP_H);
            final int aw = 320;
            avatarArea.setBounds(w / 2 - aw / 2, stripY, aw, STRIP_H);
            final int sideW = Math.max(0, w / 2 - aw / 2 - 14);
            final int chipsY = stripY + (STRIP_H - 28) / 2, phasesY = stripY + (STRIP_H - 24) / 2;
            if (mirrored) {
                phaseIndicator.setBounds(10, phasesY, sideW, 24);
                detailsPanel.setBounds(w / 2 + aw / 2 + 4, chipsY, sideW, 28);
            } else {
                detailsPanel.setBounds(10, chipsY, sideW, 28);
                phaseIndicator.setBounds(w / 2 + aw / 2 + 4, phasesY, sideW, 24);
            }
        }
    }

    // ---- AI "thinking" timer bar over the avatar (shrinks to 0 at the AI timeout) ----
    private static final Color BAR_BG = new Color(0, 0, 0, 165);
    /** Height of the life row under the avatar. */
    private static final int LIFE_H = forge.toolbox.ModernTheme.ENABLED ? 30 : 20;
    private static final Color BAR_AMBER = new Color(255, 165, 0);
    private static final Set<VField> LIVE_FIELDS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    static {
        // AITimeoutTracker calls this when a bar is due to appear and whenever an AI decision ends
        AITimeoutTracker.setRepaintHook(() -> SwingUtilities.invokeLater(() -> {
            final List<VField> fields;
            synchronized (LIVE_FIELDS) { fields = new ArrayList<>(LIVE_FIELDS); }
            for (final VField f : fields) { f.refreshAITimeoutBar(); }
        }));
    }
    private final Timer aiTimeoutTimer = new Timer(50, e -> refreshAITimeoutBar());
    private boolean aiTimeoutBarShown;

    /** (game, player) key of this field's player; the tracker is shared by every game in the JVM. */
    private long aiTimeoutKey() {
        final GameView gv = matchUI == null ? null : matchUI.getGameView();
        return gv == null ? Long.MIN_VALUE : AITimeoutTracker.key(gv.getId(), player.getId()); // MIN_VALUE: no session
    }

    private void refreshAITimeoutBar() {
        if (player == null) { return; }
        final boolean show = AITimeoutTracker.getRemainingFraction(aiTimeoutKey()) >= 0f;
        if (show) {
            if (!aiTimeoutTimer.isRunning()) { aiTimeoutTimer.start(); }
            avatarArea.repaint();
        } else {
            aiTimeoutTimer.stop();
            if (aiTimeoutBarShown) { avatarArea.repaint(); } // clear it
        }
        aiTimeoutBarShown = show;
    }

    private void paintAITimeoutBar(final Graphics g) {
        if (player == null) { return; }
        final float f = AITimeoutTracker.getRemainingFraction(aiTimeoutKey());
        if (f < 0f) { return; }
        final Rectangle r = lblAvatar.getBounds();
        final int barH = Math.max(4, r.height / 10);
        final int y = r.y + r.height - barH;
        g.setColor(BAR_BG);
        g.fillRect(r.x, y, r.width, barH);
        g.setColor(f > 0.5f ? Color.GREEN : f > 0.25f ? BAR_AMBER : Color.RED);
        g.fillRect(r.x, y, Math.round(r.width * f), barH);
    }

    private final PlayerDetailsPanel detailsPanel;

    // Avatar area
    private final FLabel lblAvatar     = new FLabel.Builder().fontAlign(SwingConstants.CENTER).iconScaleFactor(1.0f).build();
    private final FLabel lblName       = new FLabel.Builder().fontAlign(SwingConstants.CENTER).build();
    private final FLabel lblLife       = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).build();
    private final FLabel lblPoison     = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).icon(FSkin.getImage(FSkinProp.IMG_POISON)).iconInBackground().build();
    private final FLabel lblEnergy     = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).icon(FSkin.getImage(FSkinProp.IMG_ENERGY)).iconInBackground().build();
    private final FLabel lblExperience = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).icon(FSkin.getImage(FSkinProp.IMG_EXPERIENCE)).iconInBackground().build();
    private final FLabel lblTicket     = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).icon(FSkin.getImage(FSkinProp.IMG_TICKET)).iconInBackground().build();
    private final FLabel lblRad        = new FLabel.Builder().fontAlign(SwingConstants.CENTER).fontStyle(Font.BOLD).icon(FSkin.getImage(FSkinProp.IMG_RAD)).iconInBackground().build();

    private final PhaseIndicator phaseIndicator = new PhaseIndicator();

    private final Border borderAvatarSimple = new LineBorder(new Color(0, 0, 0, 0), 1);
    private final Border borderAvatarHighlighted = new LineBorder(Color.red, 2);
    // dashed while the player can be picked as a target, solid red once picked
    private final Border borderAvatarSelectable = BorderFactory.createDashedBorder(new Color(255, 215, 0), 2f, 5f, 3f, false);

    private final TabDiffTracker tabDiff = new TabDiffTracker();


    //========= Constructor
    /**
     * Assembles Swing components of a player field instance.
     * 
     * @param p &emsp; {@link forge.game.player.Player}
     * @param id0 &emsp; {@link forge.gui.framework.EDocID}
     */
    public VField(final CMatchUI matchUI, final EDocID id0, final PlayerView p, final boolean mirror) {
        this.docID = id0;

        this.matchUI = matchUI;
        this.player = p;
        this.mirrored = mirror;
        LIVE_FIELDS.add(this);
        if (p != null) { tab.setText(Localizer.getInstance().getMessage("lblPlayField", p.getName())); }
        else { tab.setText(Localizer.getInstance().getMessage("lblNoPlayerForEDocID", docID.toString())); }

        detailsPanel = new PlayerDetailsPanel(player, CMatchUI.FLOATING_ZONE_TYPES);

        // TODO player is hard-coded into tabletop...should be dynamic
        // (haven't looked into it too deeply). Doublestrike 12-04-12
        tabletop = new PlayArea(matchUI, scroller, mirror, player, ZoneType.Battlefield);

        control = new CField(matchUI, player, this);

        lblAvatar.setFocusable(false);
        lblLife.setFocusable(false);
        if (forge.toolbox.ModernTheme.ENABLED) {
            lblLife.setFont(FSkin.getBoldFont(18));
        }
        lblPoison.setFocusable(false);
        lblEnergy.setFocusable(false);
        lblExperience.setFocusable(false);
        lblTicket.setFocusable(false);
        lblRad.setFocusable(false);

        avatarArea.setOpaque(false);
        avatarArea.setBackground(FSkin.getColor(FSkin.Colors.CLR_HOVER));
        avatarArea.setLayout(new MigLayout("insets 0, gap 0"));
        if (forge.toolbox.ModernTheme.ENABLED) {
            avatarArea.add(lblName, "w 100%!, h 16px!, wrap");
            avatarArea.add(lblAvatar, "w 100%-6px!, h 100%-" + (LIFE_H + 22) + "px!, wrap, gap 3 3 3 0");
        } else {
            avatarArea.add(lblAvatar, "w 100%-6px!, h 100%-" + (LIFE_H + 3) + "px!, wrap, gap 3 3 3 0");
        }
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");

        // Player area hover effect
        avatarArea.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(final MouseEvent e) {
                if (forge.toolbox.ModernTheme.ENABLED) {
                    avatarHover = true;
                    avatarArea.repaint();
                    return;
                }
                avatarArea.setOpaque(true);
                if (!isHighlighted()) {
                    avatarArea.setBorder(new FSkin.LineSkinBorder(FSkin.getColor(FSkin.Colors.CLR_BORDERS)));
                }
            }

            @Override
            public void mouseExited(final MouseEvent e) {
                if (forge.toolbox.ModernTheme.ENABLED) {
                    avatarHover = false;
                    avatarArea.repaint();
                    return;
                }
                avatarArea.setOpaque(false);
                if (!isHighlighted()) {
                    avatarArea.setBorder(control.getMatchUI().isSelectable(player) ? borderAvatarSelectable : borderAvatarSimple);
                }
            }
        });

        if (forge.toolbox.ModernTheme.ENABLED) {
            tabletop.setBorder((javax.swing.border.Border) null);
            if (!mirror) {
                scroller.setBorder(new SeamBorder());
            }
            lblName.setText(p == null ? "" : p.getName());
            lblName.setForeground(forge.toolbox.ModernTheme.TEXT_DIM);
            lblName.setFont(FSkin.getBoldFont(11));
        } else {
            tabletop.setBorder(new FSkin.MatteSkinBorder(0, 1, 0, 0, FSkin.getColor(FSkin.Colors.CLR_BORDERS)));
        }
        tabletop.setOpaque(false);

        scroller.setViewportView(this.tabletop);

        updateDetails();
    }

    @Override
    public void populate() {
        final JPanel pnl = parentCell.getBody();
        if (forge.toolbox.ModernTheme.ENABLED) {
            pnl.setLayout(new ModernFieldLayout());
            phaseIndicator.setHorizontal(!mirrored);
            detailsPanel.setChipsAlignRight(mirrored);
            pnl.add(avatarArea);
            pnl.add(detailsPanel);
            pnl.add(phaseIndicator);
            pnl.add(scroller);
            return;
        }
        pnl.setLayout(new MigLayout("insets 0, gap 0"));

        pnl.add(avatarArea, "w 10%!, h 35%!");
        pnl.add(phaseIndicator, "w 5%!, h 100%!, span 1 2");
        pnl.add(scroller, "w 85%!, h 100%!, span 1 2, wrap");
        pnl.add(detailsPanel, "w 10%!, h 64%!, gapleft 1px");
    }

    @Override
    public EDocID getDocumentID() {
        return docID;
    }

    @Override
    public DragTab getTabLabel() {
        return tab;
    }

    @Override
    public CField getLayoutControl() {
        return control;
    }

    @Override
    public void setParentCell(final DragCell cell0) {
        this.parentCell = cell0;
    }

    @Override
    public DragCell getParentCell() {
        return this.parentCell;
    }

    public PlayArea getTabletop() {
        return this.tabletop;
    }

    public boolean isMirrored() {
        return mirrored;
    }

    public JPanel getAvatarArea() {
        return this.avatarArea;
    }

    public PhaseIndicator getPhaseIndicator() {
        return phaseIndicator;
    }

    public PlayerDetailsPanel getDetailsPanel() {
        return detailsPanel;
    }

    private boolean isHighlighted() {
        return control.getMatchUI().isHighlighted(player);
    }

    /** Solid red frame once the player is picked, dashed frame while the player can be picked, none otherwise. */
    public void updateAvatarBorder() {
        final boolean highlighted = isHighlighted();
        if (forge.toolbox.ModernTheme.ENABLED) {
            avatarArea.setBorder((Border) null);
            avatarArea.setOpaque(false);
            avatarArea.repaint();
            return;
        }
        avatarArea.setBorder(highlighted ? borderAvatarHighlighted
                : control.getMatchUI().isSelectable(player) ? borderAvatarSelectable : borderAvatarSimple);
        avatarArea.setOpaque(highlighted);
    }

    public void setAvatar(final SkinImage avatar) {
        avatarImage = avatar;
        avatarArea.repaint();
        lblAvatar.setIcon(avatar);
        lblAvatar.getResizeTimer().start();
    }

    public void updateManaPool() {
        detailsPanel.updateManaPool();
    }
    public void updateZones() {
        detailsPanel.updateZones();
    }

    public void updateTabLabel() {
        if (player == null) {
            return;
        }
        final int delta = tabDiff.update(tabletop.getCardPanels().size(), tab);
        String label = Localizer.getInstance().getMessage("lblPlayField", player.getName());
        if (delta != 0) {
            label += " (" + delta + " new)";
        }
        tab.setText(label);
        tab.setToolTipText(label);
    }

    private void addLblTicket() {
        if (lblTicket.isShowing() || lblExperience.isShowing() || lblEnergy.isShowing() || lblPoison.isShowing()) {
            return; // experience, energy, poison take precedence
        }
        avatarArea.remove(lblLife);
        lblLife.setIcon(FSkin.getImage(FSkinProp.ICO_QUEST_LIFE));
        avatarArea.add(lblLife, "w 50%!, h " + LIFE_H + "px!, split 2");
        avatarArea.add(lblTicket, "w 50%!, h " + LIFE_H + "px!, wrap");
    }

    private void removeLblTicket() {
        if (!lblTicket.isShowing()) {
            return;
        }
        avatarArea.remove(lblTicket);
        avatarArea.remove(lblLife);
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");
    }

    private void addLblRad() {
        if (lblRad.isShowing() || lblExperience.isShowing() || lblEnergy.isShowing() || lblPoison.isShowing()) {
            return;
        }
        avatarArea.remove(lblLife);
        lblLife.setIcon(FSkin.getImage(FSkinProp.ICO_QUEST_LIFE));
        avatarArea.add(lblLife, "w 50%!, h " + LIFE_H + "px!, split 2");
        avatarArea.add(lblRad, "w 50%!, h " + LIFE_H + "px!, wrap");
    }

    private void removeLblRad() {
        if (!lblRad.isShowing()) {
            return;
        }
        avatarArea.remove(lblRad);
        avatarArea.remove(lblLife);
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");
    }

    private void addLblExperience() {
        if (lblExperience.isShowing() || lblEnergy.isShowing() || lblPoison.isShowing()) {
            return; // energy and poison take precedence
        }
        avatarArea.remove(lblLife);
        lblLife.setIcon(FSkin.getImage(FSkinProp.ICO_QUEST_LIFE));
        avatarArea.add(lblLife, "w 50%!, h " + LIFE_H + "px!, split 2");
        avatarArea.add(lblExperience, "w 50%!, h " + LIFE_H + "px!, wrap");
    }

    private void removeLblExperience() {
        if (!lblExperience.isShowing()) {
            return;
        }
        avatarArea.remove(lblExperience);
        avatarArea.remove(lblLife);
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");
    }

    private void addLblEnergy() {
        if (lblEnergy.isShowing() || lblPoison.isShowing()) {
            return; // poison takes precedence
        }
        avatarArea.remove(lblLife);
        lblLife.setIcon(FSkin.getImage(FSkinProp.ICO_QUEST_LIFE));
        avatarArea.add(lblLife, "w 50%!, h " + LIFE_H + "px!, split 2");
        avatarArea.add(lblEnergy, "w 50%!, h " + LIFE_H + "px!, wrap");
    }
    
    private void removeLblEnergy() {
        if (!lblEnergy.isShowing()) {
            return;
        }
        avatarArea.remove(lblEnergy);
        avatarArea.remove(lblLife);
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");
    }

    private void addLblPoison() {
        if (lblPoison.isShowing()) {
            return;
        }
        avatarArea.remove(lblLife);
        lblLife.setIcon(FSkin.getImage(FSkinProp.ICO_QUEST_LIFE));
        avatarArea.add(lblLife, "w 50%!, h " + LIFE_H + "px!, split 2");
        avatarArea.add(lblPoison, "w 50%!, h " + LIFE_H + "px!, wrap");
    }
    private void removeLblPoison() {
        if (!lblPoison.isShowing()) {
            return;
        }
        avatarArea.remove(lblPoison);
        avatarArea.remove(lblLife);
        avatarArea.add(lblLife, "w 100%!, h " + LIFE_H + "px!, wrap");
    }

    private int lastLife = Integer.MIN_VALUE;
    private long lifeChangedAt;
    private int lifeDelta;
    private static final int LIFE_ANIM_MS = 1400;

    public void updateDetails() {
        // Update life total
        final int life = player.getLife();
        if (forge.toolbox.ModernTheme.ENABLED) {
            if (lastLife != Integer.MIN_VALUE && life != lastLife) {
                lifeDelta = life - lastLife;
                lifeChangedAt = System.currentTimeMillis();
                forge.toolbox.ModernFx.animate(LIFE_ANIM_MS, t -> avatarArea.repaint(), null);
            }
            lastLife = life;
        }
        lblLife.setText(String.valueOf(life));
        if (life > LIFE_CRITICAL) {
            lblLife.setForeground(FSkin.getColor(FSkin.Colors.CLR_TEXT));
        } else {
            lblLife.setForeground(Color.RED);
        }

        // Update poison and/or energy counters, poison counters take precedence
        final int poison = player.getCounters(CounterEnumType.POISON);
        final int energy = player.getCounters(CounterEnumType.ENERGY);
        final int experience = player.getCounters(CounterEnumType.EXPERIENCE);
        final int rad = player.getCounters(CounterEnumType.RAD);
        final int ticket = player.getCounters(CounterEnumType.TICKET);

        if (poison > 0) {
            removeLblEnergy();
            removeLblExperience();
            removeLblRad();
            removeLblTicket();
            addLblPoison();
            lblPoison.setText(String.valueOf(poison));
            if (poison < POISON_CRITICAL) {
                lblPoison.setForeground(FSkin.getColor(FSkin.Colors.CLR_TEXT));
            } else {
                lblPoison.setForeground(Color.RED);
            }
        } else {
            removeLblPoison();
        }

        if (energy > 0) {
            removeLblExperience();
            removeLblRad();
            removeLblTicket();
            if (poison == 0) {
                addLblEnergy();
                lblEnergy.setText(String.valueOf(energy));
            }
        } else {
            removeLblEnergy();
        }

        if (experience > 0) {
            removeLblRad();
            removeLblTicket();
            if (poison == 0 && energy == 0) {
                addLblExperience();
                lblExperience.setText(String.valueOf(experience));
            }
        } else {
            removeLblExperience();
        }

        if (rad > 0) {
            removeLblTicket();
            if (poison == 0 && energy == 0 && experience == 0) {
                addLblRad();
                lblRad.setText(String.valueOf(rad));
            }
        } else {
            removeLblRad();
        }

        if (ticket > 0) {
            if (poison == 0 && energy == 0 && experience == 0 && rad == 0) {
                addLblTicket();
                lblTicket.setText(String.valueOf(ticket));
            }
        } else {
            removeLblTicket();
        }

        updateAvatarBorder();
        this.avatarArea.setToolTipText(getPlayerDetailsHtml());
    }

    private String getPlayerDetailsHtml() {
        final String detailsHtml = player.getDetailsHtml();
        final String commanderBracketLine = getCommanderBracketTooltipLine();
        if (commanderBracketLine == null) {
            return detailsHtml;
        }

        final String nameSeparator = "<hr/>";
        final int insertIndex = detailsHtml.indexOf(nameSeparator);
        if (insertIndex < 0) {
            return detailsHtml;
        }

        final int lineIndex = insertIndex + nameSeparator.length();
        return detailsHtml.substring(0, lineIndex)
                + commanderBracketLine + "<br/>"
                + detailsHtml.substring(lineIndex);
    }

    private String getCommanderBracketTooltipLine() {
        if (commanderBracketTooltipCalculated) {
            return commanderBracketTooltipLine;
        }

        commanderBracketTooltipCalculated = true;
        if (matchUI == null || matchUI.getGameView() == null || !matchUI.getGameView().isCommander()) {
            return null;
        }
        final GameType gameType = matchUI.getGameView().getGameType();
        if (gameType == GameType.Adventure || gameType == GameType.AdventureEvent) {
            return null;
        }
        final int maximumBracket = matchUI.getMaximumCommanderBracket();
        if (maximumBracket < 1 || maximumBracket > 4) {
            return null;
        }
        final Deck deck = matchUI.getDeckForPlayer(player);
        if (deck == null) {
            return null;
        }

        commanderBracketTooltipLine = Localizer.getInstance().getMessage("lblBracket")
                + ": " + CommanderBracketCalculator.getBracket(deck);
        return commanderBracketTooltipLine;
    }

}
