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
package forge.screens.match;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.JPanel;

import forge.Singletons;
import forge.game.GameEntityView;
import forge.game.GameView;
import forge.game.card.CardView;
import forge.util.collect.FCollection;
import forge.game.combat.CombatView;
import forge.game.player.PlayerView;
import forge.game.spellability.StackItemView;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.screens.match.controllers.CDock.ArcState;
import forge.screens.match.views.VField;
import forge.screens.match.views.VStack.StackInstanceTextArea;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinnedPanel;
import forge.view.FView;
import forge.view.arcane.CardPanel;
import forge.view.arcane.CardPanelContainer;
import forge.view.arcane.util.CardPanelMouseListener;

/**
 * Semi-transparent overlay panel. Should be used with layered panes.
 * 
 */
@SuppressWarnings("serial")
public class TargetingOverlay {
    private final CMatchUI matchUI;
    private final OverlayPanel pnl = new OverlayPanel();
    private final List<CardPanel> cardPanels = new ArrayList<>();
    private final List<Arc> arcsFoeAtk = new ArrayList<>();
    private final List<Arc> arcsFoeDef = new ArrayList<>();
    private final List<Arc> arcsFriend = new ArrayList<>();
    private final ArcAssembler assembler = new ArcAssembler();
    private final Set<Integer> stackItemIDs = new HashSet<>();

    private static class Arc {
        private final int x1, y1, x2, y2;

        private Arc(final Point end, final Point start) {
            x1 = start.x;
            y1 = start.y;
            x2 = end.x;
            y2 = end.y;
        }
        
        @Override
        public boolean equals(Object obj)
        {
        	if (!(obj instanceof Arc arc)) { return false; }
        	return ((arc.x1 == x1) && (arc.x2 == x2) && (arc.y1 == y1) && (arc.y2 == y2));
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(x1, y1, x2, y2);
        }

        /** The area the arrow may cover, including its bend, head and glow. */
        private java.awt.Rectangle bounds() {
            final int grow = 40 + (int) (Math.hypot(x2 - x1, y2 - y1) * 0.2);
            final java.awt.Rectangle r = new java.awt.Rectangle(Math.min(x1, x2), Math.min(y1, y2),
                    Math.abs(x2 - x1), Math.abs(y2 - y1));
            r.grow(grow, grow);
            return r;
        }
    }

    /** The arrows as last drawn, per colour, so a repaint only touches what changed. */
    private List<List<Arc>> paintedArcs = List.of(List.of(), List.of(), List.of());

    /**
     * Repaints where arrows appeared, moved or vanished. (This used to repaint the whole window on
     * every overlay paint, which turned every small repaint, such as a pulsing button or a card in
     * flight, into a full-window repaint.)
     */
    private void repaintChangedArcs() {
        final List<List<Arc>> now = List.of(new ArrayList<>(arcsFriend), new ArrayList<>(arcsFoeAtk), new ArrayList<>(arcsFoeDef));
        if (now.equals(paintedArcs)) { return; }
        java.awt.Rectangle dirty = null;
        for (final List<List<Arc>> set : List.of(paintedArcs, now)) {
            for (final List<Arc> arcs : set) {
                for (final Arc a : arcs) {
                    dirty = dirty == null ? a.bounds() : dirty.union(a.bounds());
                }
            }
        }
        paintedArcs = now;
        if (dirty != null) { pnl.repaint(dirty); }
    }

    private final Set<CardView> cardsVisualized = new HashSet<>();
    private CardPanel activePanel = null;

    //private long lastUpdated = System.currentTimeMillis(); // TODO: determine if timer is needed (see below)
    private int allowedUpdates = 0;
    private final int MAX_CONSECUTIVE_UPDATES = 1;

    private enum ArcConnection {
        Friends,
        FoesAttacking,
        FoesBlocking,
        FriendsStackTargeting,
        FoesStackTargeting
    }

    /**
     * Semi-transparent overlay panel. Should be used with layered panes.
     */
    public TargetingOverlay(final CMatchUI matchUI) {
        this.matchUI = matchUI;
        pnl.setOpaque(false);
        pnl.setVisible(true);
        pnl.setFocusTraversalKeysEnabled(false);
        pnl.setBackground(FSkin.getColor(FSkin.Colors.CLR_ZEBRA));
    }

    /** @return {@link javax.swing.JPanel} */
    public JPanel getPanel() {
        return this.pnl;
    }

    // The original version of assembleArcs, without code to throttle it.
    // Re-added as the new version was causing issues for at least one user.
    private void assembleArcs(final CombatView combat) {
        //List<VField> fields = VMatchUI.SINGLETON_INSTANCE.getFieldViews();
        arcsFoeAtk.clear();
        arcsFoeDef.clear();
        arcsFriend.clear();
        cardPanels.clear();
        cardsVisualized.clear();

        final StackInstanceTextArea activeStackItem = matchUI.getCStack().getView().getHoveredItem();

        switch (matchUI.getCDock().getArcState()) {
            case OFF:
                return;
            case MOUSEOVER:
                // Draw only hovered card
                activePanel = null;
                for (final VField f : matchUI.getFieldViews()) {
                    cardPanels.addAll(f.getTabletop().getCardPanels());
                    final List<CardPanel> cPanels = f.getTabletop().getCardPanels();
                    for (final CardPanel c : cPanels) {
                        if (c.isSelected()) {
                            activePanel = c;
                            break;
                        }
                    }
                }
                if (activePanel == null && activeStackItem == null) { return; }
                break;
            case ON:
                // Draw all
                for (final VField f : matchUI.getFieldViews()) {
                    cardPanels.addAll(f.getTabletop().getCardPanels());
                }
        }

        //final Point docOffsets = FView.SINGLETON_INSTANCE.getLpnDocument().getLocationOnScreen();
        // Locations of arc endpoint, per card, with ID as primary key.
        final Map<Integer, Point> endpoints = new HashMap<>();

        Point cardLocOnScreen;
        Point locOnScreen = this.getPanel().getLocationOnScreen();

        for (CardPanel c : cardPanels) {
            if (c.isShowing()) {
	            cardLocOnScreen = c.getCardLocationOnScreen();
            endpoints.put(c.getCard().getId(), arcEndpoint(c, cardLocOnScreen, locOnScreen));
           }
       }

        if (matchUI.getCDock().getArcState() == ArcState.MOUSEOVER) {
            // Only work with the active panel
            if (activePanel != null) {
                addArcsForCard(activePanel.getCard(), endpoints, combat);
            }
        }
        else {
            // Work with all card panels currently visible
            for (final CardPanel c : cardPanels) {
                if (!c.isShowing()) {
                    continue;
                }
                addArcsForCard(c.getCard(), endpoints, combat);
            }
        }

        //draw arrow connecting active item on stack
        if (activeStackItem != null) {
            Point itemLocOnScreen = activeStackItem.getLocationOnScreen();
            if (itemLocOnScreen != null) {
                itemLocOnScreen.x += StackInstanceTextArea.CARD_WIDTH * CardPanel.TARGET_ORIGIN_FACTOR_X + StackInstanceTextArea.PADDING - locOnScreen.getX();
                itemLocOnScreen.y += StackInstanceTextArea.CARD_HEIGHT * CardPanel.TARGET_ORIGIN_FACTOR_Y + StackInstanceTextArea.PADDING - locOnScreen.getY();
    
                StackItemView instance = activeStackItem.getItem();
                PlayerView activator = instance.getActivatingPlayer();
                while (instance != null) {
                    for (CardView c : instance.getTargetCards()) {
                        addArc(endpoints.get(c.getId()), itemLocOnScreen, activator.isOpponentOf(c.getController()) ?
                                ArcConnection.FoesStackTargeting : ArcConnection.FriendsStackTargeting);
                    }
                    for (PlayerView p : instance.getTargetPlayers()) {
                        Point point = getPlayerTargetingArrowPoint(p, locOnScreen);
                        if(point != null) {
                            addArc(point, itemLocOnScreen, activator.isOpponentOf(p) ?
                                    ArcConnection.FoesStackTargeting : ArcConnection.FriendsStackTargeting);
                        }
                    }
                    instance = instance.getSubInstance();
                }
            }
        }
    }

    // A throttled version of assembleArcs. Though it is still called on every
    // repaint, we take means to avoid it fully running every time (to reduce CPU usage).
    private boolean assembleArcs(final CombatView combat, boolean forceAssemble) {
        if (!this.getPanel().isShowing()) {
            return false;
        }

        if (!forceAssemble) {
            /* -- Minimum update frequency timer, currently disabled --
            long now = System.currentTimeMillis();
            if (now - lastUpdated <= 10) {
                // TODO: Minimum timer needed? How bad are CPU spikes without this on fast machines?
                return false;
            }
            */
            if (allowedUpdates >= MAX_CONSECUTIVE_UPDATES) {
                // Reduce update spam by blocking every Nth attempt (zero-based).
                // N should be adjusted to as low as possible to keep CPU usage low,
                // while being high enough to avoid visual artifacts.
                allowedUpdates = 0;
                return false;
            } else {
                allowedUpdates++;
                //lastUpdated = now; // Uncomment if enabling timer above
            }
        }

        if (!assembler.isListening() && matchUI != null && matchUI.getFieldViews() != null) {
            assembler.setListening(true);
            for (final VField f : matchUI.getFieldViews()) {
                f.getTabletop().addLayoutListener(assembler);
                f.getTabletop().addCardPanelMouseListener(assembler);
            }
        }
        //List<VField> fields = VMatchUI.SINGLETON_INSTANCE.getFieldViews();
        arcsFoeAtk.clear();
        arcsFoeDef.clear();
        arcsFriend.clear();
        cardPanels.clear();
        cardsVisualized.clear();

        try {
            switch (matchUI.getCDock().getArcState()) {
                case OFF:
                    return true;
                case MOUSEOVER:
                    // Draw only hovered card
                    activePanel = null;
                    for (final VField f : matchUI.getFieldViews()) {
                        cardPanels.addAll(f.getTabletop().getCardPanels());
                        final List<CardPanel> cPanels = f.getTabletop().getCardPanels();
                        for (final CardPanel c : cPanels) {
                            if (c.isSelected()) {
                                activePanel = c;
                                break;
                            }
                        }
                    }
                    if (activePanel == null) { return true; }
                    break;
                case ON:
                    // Draw all
                    for (final VField f : matchUI.getFieldViews()) {
                        cardPanels.addAll(f.getTabletop().getCardPanels());
                    }
            }

            //final Point docOffsets = FView.SINGLETON_INSTANCE.getLpnDocument().getLocationOnScreen();
            // Locations of arc endpoint, per card, with ID as primary key.
            final Map<Integer, Point> endpoints = getCardEndpoints();

            if (matchUI.getCDock().getArcState() == ArcState.MOUSEOVER) {
                // Only work with the active panel
                if (activePanel != null) {
                    addArcsForCard(activePanel.getCard(), endpoints, combat);
                }
            }
            else {
                // Work with all card panels currently visible
                for (final CardPanel c : cardPanels) {
                    if (!c.isShowing()) {
                        continue;
                    }
                    addArcsForCard(c.getCard(), endpoints, combat);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return true;
    }

    private Map<Integer, Point> getCardEndpoints() {
        final Map<Integer, Point> endpoints = new HashMap<>();

        Point cardLocOnScreen;
        Point locOnScreen = this.getPanel().getLocationOnScreen();

        for (CardPanel c : cardPanels) {
            if (c.isShowing()) {
	            cardLocOnScreen = c.getCardLocationOnScreen();
            endpoints.put(c.getCard().getId(), arcEndpoint(c, cardLocOnScreen, locOnScreen));
            }
        }
        return endpoints;
    }

    // This section is a refactored portion of the new-style assembleArcs.
    private void assembleStackArrows() {
        if (!this.getPanel().isShowing()) {
            return;
        }

        final StackInstanceTextArea activeStackItem = matchUI.getCStack().getView().getHoveredItem();

        if (activeStackItem != null) {
            // Add event listeners to the stack item to repaint on mouse
            // entry/exit, to clear up visual artifacts of our arrows
            if (stackItemIDs.add(activeStackItem.hashCode())) {
                activeStackItem.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(final MouseEvent e) {
                    	if (matchUI.getCDock().getArcState() == ArcState.MOUSEOVER)	{
                    		assembleStackArrows();
                    		FView.SINGLETON_INSTANCE.getFrame().repaint();
                    	}
                    }
                    @Override
                    public void mouseExited(final MouseEvent e) {
                    	if (matchUI.getCDock().getArcState() == ArcState.MOUSEOVER)	{
                    		assembleStackArrows();
                    		FView.SINGLETON_INSTANCE.getFrame().repaint();
                    	}
                    }
                    @Override
                    public void mouseClicked(final MouseEvent e) {
                    	if (matchUI.getCDock().getArcState() == ArcState.ON) {
                    		assembleStackArrows();
                    		FView.SINGLETON_INSTANCE.getFrame().repaint();
                    	}
                    }
                });
            }
            final Map<Integer, Point> endpoints = getCardEndpoints();
            Point locOnScreen = this.getPanel().getLocationOnScreen();
            Point itemLocOnScreen = activeStackItem.getLocationOnScreen();
            if (itemLocOnScreen != null) {
                itemLocOnScreen.x += StackInstanceTextArea.CARD_WIDTH * CardPanel.TARGET_ORIGIN_FACTOR_X + StackInstanceTextArea.PADDING - locOnScreen.getX();
                itemLocOnScreen.y += StackInstanceTextArea.CARD_HEIGHT * CardPanel.TARGET_ORIGIN_FACTOR_Y + StackInstanceTextArea.PADDING - locOnScreen.getY();
    
                StackItemView instance = activeStackItem.getItem();
                PlayerView activator = instance.getActivatingPlayer();
                while (instance != null) {
                    for (CardView c : instance.getTargetCards()) {
                        addArc(endpoints.get(c.getId()), itemLocOnScreen, activator.isOpponentOf(c.getController()) ?
                                ArcConnection.FoesStackTargeting : ArcConnection.FriendsStackTargeting);
                    }
                    for (PlayerView p : instance.getTargetPlayers()) {
                        Point point = getPlayerTargetingArrowPoint(p, locOnScreen);
                        if (point != null) {
                            addArc(point, itemLocOnScreen, activator.isOpponentOf(p) ?
                                    ArcConnection.FoesStackTargeting : ArcConnection.FriendsStackTargeting);
                        }
                    }
                    instance = instance.getSubInstance();
                }
            }
        }
    }

    /** Where arrows meet a card: its visual centre in the modern UI (also when tapped), the classic spot otherwise. */
    private static Point arcEndpoint(final CardPanel c, final Point cardLocOnScreen, final Point locOnScreen) {
        if (forge.toolbox.ModernTheme.ENABLED) {
            final int w = c.getCardWidth(), h = c.getCardHeight();
            final boolean tapped = c.getTappedAngle() > 0;
            final int cx = tapped ? h / 2 : w / 2;
            final int cy = tapped ? h - w / 2 : h / 2;
            return new Point(cardLocOnScreen.x - locOnScreen.x + cx, cardLocOnScreen.y - locOnScreen.y + cy);
        }
        return new Point(
                (int) (cardLocOnScreen.getX() - locOnScreen.getX() + (float) c.getWidth() * CardPanel.TARGET_ORIGIN_FACTOR_X),
                (int) (cardLocOnScreen.getY() - locOnScreen.getY() + (float) c.getHeight() * CardPanel.TARGET_ORIGIN_FACTOR_Y));
    }

    private Point getPlayerTargetingArrowPoint(final PlayerView p, final Point locOnScreen) {
        final JPanel avatarArea = matchUI.getFieldViewFor(p).getAvatarArea();
        if(!avatarArea.isShowing()) {
            return null;
        }

        final Point point = avatarArea.getLocationOnScreen();
        point.x += avatarArea.getWidth() / 2 - locOnScreen.x;
        if (forge.toolbox.ModernTheme.ENABLED) {
            // aim at the centre of the round portrait (it sits above the life badge, see VField.paintModernAvatar)
            point.y += 2 + (avatarArea.getHeight() - 8) / 2 - locOnScreen.y;
            return point;
        }
        point.y += avatarArea.getHeight() / 2 - locOnScreen.y;
        return point;
    }

    private void addArc(Point end, Point start, ArcConnection connects) {
        if (start == null || end == null) {
            return;
        }
        
        Arc newArc = new Arc(end,start);
        
        switch (connects) {
            case Friends:
            case FriendsStackTargeting:
            	if (!arcsFriend.contains(newArc)) {
            		arcsFriend.add(newArc);
            	}
                break;
            case FoesAttacking:
                if (!arcsFoeAtk.contains(newArc)) {
                	arcsFoeAtk.add(newArc);
                }
                break;
            case FoesBlocking:
            case FoesStackTargeting:
            	if (!arcsFoeDef.contains(newArc)) {
            		arcsFoeDef.add(newArc);
            	}
            	break;
        }
    }

    private void addArcsForCard(final CardView c, final Map<Integer, Point> endpoints, final CombatView combat) {
        if (!cardsVisualized.add(c)) {
            return; //don't add arcs for cards if card already visualized
        }

        final CardView attachedTo = c.getAttachedTo();
        final CardView paired = c.getPairedWith();

        if (null != attachedTo) {
            if (attachedTo.getController() != null && !attachedTo.getController().equals(c.getController())) {
                addArc(endpoints.get(attachedTo.getId()), endpoints.get(c.getId()), ArcConnection.Friends);
                cardsVisualized.add(attachedTo);
            }
        }

        for (final CardView enc : c.getAttachedCards()) {
            if (enc.getController() != null && !enc.getController().equals(c.getController())) {
                addArc(endpoints.get(c.getId()), endpoints.get(enc.getId()), ArcConnection.Friends);
                cardsVisualized.add(enc);
            }
        }

        if (null != paired) {
            addArc(endpoints.get(paired.getId()), endpoints.get(c.getId()), ArcConnection.Friends);
            cardsVisualized.add(paired);
        }
        // no combat arrows from where a creature was while it is off fighting (drawn by CardMotion)
        if (null != combat && !matchUI.getCardMotion().isHidden(c)) {
            // Modern UI: once an attacker is blocked its arrow leaves the defender and points at the blocker(s)
            final FCollection<CardView> planned = combat.getPlannedBlockers(c);
            final boolean blocked = forge.toolbox.ModernTheme.ENABLED
                    && (combat.getBlockers(c) != null || (planned != null && !planned.isEmpty()));
            final GameEntityView defender = blocked ? null : combat.getDefender(c);
            // if c is attacking a planeswalker
            if (defender instanceof CardView) {
                addArc(endpoints.get(defender.getId()), endpoints.get(c.getId()), ArcConnection.FoesAttacking);
            }
            // if c is attacking a player
            if (defender instanceof PlayerView) {
                final JPanel avatarArea = matchUI.getFieldViewFor((PlayerView)defender).getAvatarArea();
                if(avatarArea.isShowing()) {
                    Point locOnScreen = this.getPanel().getLocationOnScreen();
                    Point point = getPlayerTargetingArrowPoint((PlayerView)defender, locOnScreen);
                    addArc(point, endpoints.get(c.getId()), ArcConnection.FoesAttacking);
                }
            }
            // if c is a planeswalker that's being attacked
            for (final CardView pwAttacker : combat.getAttackersOf(c)) {
                addArc(endpoints.get(c.getId()), endpoints.get(pwAttacker.getId()), ArcConnection.FoesAttacking);
            }
            for (final CardView attackingCard : combat.getAttackers()) {
                final Iterable<CardView> cards = combat.getPlannedBlockers(attackingCard);
                if (cards == null) continue;
                for (final CardView blockingCard : cards) {
                    if (!attackingCard.equals(c) && !blockingCard.equals(c)) { continue; }
                    if (matchUI.getCardMotion().isHidden(attackingCard) || matchUI.getCardMotion().isHidden(blockingCard)) { continue; }
                    if (forge.toolbox.ModernTheme.ENABLED) {
                        addArc(endpoints.get(blockingCard.getId()), endpoints.get(attackingCard.getId()), ArcConnection.FoesBlocking);
                    } else {
                        addArc(endpoints.get(attackingCard.getId()), endpoints.get(blockingCard.getId()), ArcConnection.FoesBlocking);
                    }
                    cardsVisualized.add(blockingCard);
                    cardsVisualized.add(attackingCard);
                }
            }
        }
    }

    private class OverlayPanel extends SkinnedPanel {
        private final boolean useThrottling = FModel.getPreferences().getPrefBoolean(FPref.UI_TIMED_TARGETING_OVERLAY_UPDATES);

        // Arrow drawing code by the XMage team, used with permission.
        private Area getArrow(float length, float bendPercent) {
            float p1x = 0, p1y = 0;
            float p2x = length, p2y = 0;
            float cx = length / 2, cy = length / 8f * bendPercent;

            int bodyWidth = 15;
            float headSize = 20;

            float adjSize, ex, ey, abs_e;
            adjSize = (float) (bodyWidth / 2 / Math.sqrt(2));
            ex = p2x - cx;
            ey = p2y - cy;
            abs_e = (float) Math.sqrt(ex * ex + ey * ey);
            ex /= abs_e;
            ey /= abs_e;
            GeneralPath bodyPath = new GeneralPath();
            bodyPath.moveTo(p2x + (ey - ex) * adjSize, p2y - (ex + ey) * adjSize);
            bodyPath.quadTo(cx, cy, p1x, p1y - bodyWidth / 2);
            bodyPath.lineTo(p1x, p1y + bodyWidth / 2);
            bodyPath.quadTo(cx, cy, p2x - (ey + ex) * adjSize, p2y + (ex - ey) * adjSize);
            bodyPath.closePath();

            adjSize = (float) (headSize / Math.sqrt(2));
            ex = p2x - cx;
            ey = p2y - cy;
            abs_e = (float) Math.sqrt(ex * ex + ey * ey);
            ex /= abs_e;
            ey /= abs_e;
            GeneralPath headPath = new GeneralPath();
            headPath.moveTo(p2x - (ey + ex) * adjSize, p2y + (ex - ey) * adjSize);
            headPath.lineTo(p2x + headSize / 2, p2y);
            headPath.lineTo(p2x + (ey - ex) * adjSize, p2y - (ex + ey) * adjSize);
            headPath.closePath();

            Area area = new Area(headPath);
            area.add(new Area(bodyPath));
            return area;
        }

        private void drawArrow(Graphics2D g2d, int startX, int startY, int endX, int endY, Color color) {
            float ex = endX - startX;
            float ey = endY - startY;
            if (ex == 0 && ey == 0) { return; }

            float length = (float) Math.sqrt(ex * ex + ey * ey);
            float bendPercent = (float) Math.asin(ey / length);

            if (endX > startX) {
                bendPercent = -bendPercent;
            }

            Area arrow = getArrow(length, bendPercent);
            AffineTransform af = g2d.getTransform();

            g2d.translate(startX, startY);
            g2d.rotate(Math.atan2(ey, ex));
            g2d.setColor(color); 
            g2d.fill(arrow);
            g2d.setColor(Color.BLACK);
            g2d.draw(arrow);

            g2d.setTransform(af);
        }

        private void drawArcs(Graphics2D g2d, Color color, List<Arc> arcs) {
            for (Arc arc : arcs) {
                if (forge.toolbox.ModernTheme.ENABLED) {
                    drawModernArrow(g2d, arc.x1, arc.y1, arc.x2, arc.y2, color);
                } else {
                    drawArrow(g2d, arc.x1, arc.y1, arc.x2, arc.y2, color);
                }
            }
        }

        /**
         * Modern UI arrow: a slim curved beam with a soft glow and a dark shadow (so it reads on
         * light card art), a dot where it starts and a sharp head that ends exactly on the target.
         */
        private void drawModernArrow(final Graphics2D g0, final int x1, final int y1, final int x2, final int y2, final Color c0) {
            final double dx = x2 - x1, dy = y2 - y1, len = Math.hypot(dx, dy);
            if (len < 6) { return; }
            final Color c = new Color(c0.getRed(), c0.getGreen(), c0.getBlue());
            final Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            // bow the beam sideways, always towards the upper side, a little for long arrows
            double nx = -dy / len, ny = dx / len;
            if (ny > 0 || (ny == 0 && nx > 0)) { nx = -nx; ny = -ny; }
            final double bend = Math.min(90, len * 0.16);
            final double cx = (x1 + x2) / 2.0 + nx * bend, cy = (y1 + y2) / 2.0 + ny * bend;
            double tx = x2 - cx, ty = y2 - cy;
            final double tl = Math.hypot(tx, ty);
            tx /= tl; ty /= tl;
            final double head = 24, halfW = 12;
            final double bx = x2 - tx * head * 0.85, by = y2 - ty * head * 0.85;
            final java.awt.geom.QuadCurve2D beam = new java.awt.geom.QuadCurve2D.Double(x1, y1, cx, cy, bx, by);
            final java.awt.geom.Path2D tip = new java.awt.geom.Path2D.Double();
            tip.moveTo(x2, y2);
            tip.lineTo(x2 - tx * head - ty * halfW, y2 - ty * head + tx * halfW);
            tip.lineTo(x2 - tx * head * 0.72, y2 - ty * head * 0.72);
            tip.lineTo(x2 - tx * head + ty * halfW, y2 - ty * head - tx * halfW);
            tip.closePath();
            final java.awt.BasicStroke round = new java.awt.BasicStroke(1f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);

            // shadow
            g.setColor(new Color(0, 0, 0, 110));
            g.setStroke(new java.awt.BasicStroke(8f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.draw(beam);
            g.fill(tip);
            g.setStroke(new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.draw(tip);
            // glow
            for (final float[] layer : new float[][] {{16f, 28f}, {10f, 55f}}) {
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) layer[1]));
                g.setStroke(new java.awt.BasicStroke(layer[0], java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.draw(beam);
            }
            // core, brightening towards the target
            g.setPaint(new java.awt.GradientPaint((float) x1, (float) y1, new Color(c.getRed(), c.getGreen(), c.getBlue(), 150),
                    (float) x2, (float) y2, c));
            g.setStroke(new java.awt.BasicStroke(5.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.draw(beam);
            g.setColor(new Color(255, 255, 255, 150));
            g.setStroke(new java.awt.BasicStroke(1.4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.draw(beam);
            // head
            g.setColor(c);
            g.fill(tip);
            g.setColor(new Color(255, 255, 255, 190));
            g.setStroke(round);
            g.draw(tip);
            // origin dot
            g.setColor(new Color(0, 0, 0, 120));
            g.fill(new java.awt.geom.Ellipse2D.Double(x1 - 7, y1 - 6, 14, 14));
            g.setColor(c);
            g.fill(new java.awt.geom.Ellipse2D.Double(x1 - 6, y1 - 6, 12, 12));
            g.setColor(new Color(255, 255, 255, 200));
            g.draw(new java.awt.geom.Ellipse2D.Double(x1 - 6, y1 - 6, 12, 12));
            g.dispose();
        }

        /**
         * For some reason, the alpha channel background doesn't work properly on
         * Windows 7, so the paintComponent override is required for a
         * semi-transparent overlay.
         * 
         * @param g
         *            &emsp; Graphics object
         */
        @Override
        public void paintComponent(final Graphics g) {
            // No need for this except in match view
            if (Singletons.getControl().getCurrentScreen() != matchUI.getScreen()) {
                return;
            }

            super.paintComponent(g);

            final ArcState overlaystate = matchUI.getCDock().getArcState();

            // Arcs are off
            if (overlaystate == ArcState.OFF) { return; }

            // Arc drawing
            boolean assembled = false;
            final GameView gameView = matchUI.getGameView();
            if (gameView != null) {
                if (useThrottling) {
                    assembled = assembleArcs(gameView.getCombat(), false);
                    assembleStackArrows();
                } else {
                    assembleArcs(gameView.getCombat());
                }
            }

            if (arcsFoeAtk.isEmpty() && arcsFoeDef.isEmpty() && arcsFriend.isEmpty()) {
                if (assembled) {
                    repaintChangedArcs(); // erase arrows that are gone
                }
                return;
            }

            Graphics2D g2d = (Graphics2D) g;
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Get arrow colors from the theme or use default colors if the theme does not have them defined
            Color colorOther = FSkin.getColor(FSkin.Colors.CLR_NORMAL_TARGETING_ARROW).getColor();
            if (colorOther.getAlpha() == 0) {
                colorOther = FSkin.getColor(FSkin.Colors.CLR_ACTIVE).alphaColor(153).getColor();
            }
            Color colorCombat = FSkin.getColor(FSkin.Colors.CLR_COMBAT_TARGETING_ARROW).getColor();
            if (colorCombat.getAlpha() == 0) {
                colorCombat = new Color(255, 0, 0, 153); 
            }
            Color colorCombatAtk = FSkin.getColor(FSkin.Colors.CLR_PWATTK_TARGETING_ARROW).getColor();
            if (colorCombatAtk.getAlpha() == 0) {
                colorCombatAtk = new Color(255,138,1,153);
            }

            if (forge.toolbox.ModernTheme.ENABLED) {
                colorOther = new Color(0x5AA9FF);    // targeting
                colorCombatAtk = new Color(0xFF8A3D); // attacking a player or planeswalker
                colorCombat = new Color(0xFF4D5E);    // blocking
            }
            drawArcs(g2d, colorOther, arcsFriend);
            drawArcs(g2d, colorCombatAtk, arcsFoeAtk);
            drawArcs(g2d, colorCombat, arcsFoeDef);

            if (assembled || !useThrottling) {
                repaintChangedArcs();
            }
        }
    }

    // A class for listening to CardPanelContainer events, so that we can redraw arcs in response
    class ArcAssembler implements CardPanelContainer.LayoutEventListener, CardPanelMouseListener {
        // An "initialized"-type variable is needed since we can't initialize on construction
        // (because CardPanelContainers aren't ready at that point)
	    private boolean isListening = false;
        private boolean isDragged = false;
	    public boolean isListening() { return isListening; }
	    public void setListening(boolean listening) { isListening = listening; }

        private void assembleAndRepaint() {
            if (isDragged) { return; }

            final GameView gameView = matchUI.getGameView();
            if (gameView != null) {
                assembleArcs(gameView.getCombat(), true); // Force update despite timer
                repaintChangedArcs();
            }
        }
        @Override
        public void doingLayout() {
            assembleAndRepaint();
        }
        @Override
        public void mouseOver(CardPanel panel, MouseEvent evt) {
            assembleAndRepaint();
        }
        @Override
        public void mouseOut(CardPanel panel, MouseEvent evt) {
            assembleAndRepaint();
        }

        // Do not aggressively assemble/repaint when dragging around card panels
        @Override
        public void mouseDragStart(CardPanel dragPanel, MouseEvent evt) { isDragged = true; }
        @Override
        public void mouseDragEnd(CardPanel dragPanel, MouseEvent evt) { isDragged = false; }

        // We don't need the other mouse events the interface provides; stub them out
        @Override
        public void mouseLeftClicked(CardPanel panel, MouseEvent evt) {}
        @Override
        public void mouseRightClicked(CardPanel panel, MouseEvent evt) {}
        @Override
        public void mouseDragged(CardPanel dragPanel, int dragOffsetX, int dragOffsetY, MouseEvent evt) {}
    }
}
