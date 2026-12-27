package forge.screens.match;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import forge.ImageCache;
import forge.game.GameEntityView;
import forge.game.GameView;
import forge.game.card.CardView;
import forge.game.player.PlayerView;
import forge.game.spellability.StackItemView;
import forge.game.zone.ZoneType;
import forge.screens.match.views.VField;
import forge.screens.match.views.VHand;
import forge.screens.match.views.VStack;
import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;
import forge.view.FView;
import forge.view.arcane.CardPanel;

/**
 * Motion between zones for the modern UI: a cast card flies from the hand to the stack, a
 * resolving permanent from the stack onto the battlefield, a land straight from the hand, and a
 * permanent that leaves the battlefield flies to its owner's graveyard (or exile, library, hand).
 * When combat damage is dealt, each attacker lunges at the creature or player it hits.
 * <p>
 * It works from snapshots: after each batch of GUI updates it records where every visible card is,
 * and a card found in another zone than in the previous snapshot flies from its old place to its new
 * one, drawn on a layer above the match screen. The card's real panel stays hidden until it lands.
 */
public final class CardMotion {
    private static final int FLY_MS = 430, LEAVE_MS = 480, LUNGE_OUT_MS = 190, LUNGE_BACK_MS = 260;
    /** A played card first flies to the middle of the board and is shown there in full for a moment. */
    private static final int SHOW_IN_MS = 300, SHOW_HOLD_MS = 1000, SHOW_HOLD_BUSY_MS = 600, SHOW_MAX_BACKLOG_MS = 2500;
    /** Debugging aid: -Dforge.motionSlow=5 plays every motion five times slower. */
    private static final int SLOW = Math.max(1, Integer.getInteger("forge.motionSlow", 1));
    private static final float REVEAL_AT = 0.82f; // when the real panel takes over from an arriving card

    /** Where a card was seen: its rectangle on the motion layer and the zone it was in. */
    private record Spot(CardView card, Rectangle r, ZoneType zone, PlayerView player, double angle) { }

    private final CMatchUI matchUI;
    private final Layer layer = new Layer();
    private final List<Flight> flights = new ArrayList<>();
    private final Set<Integer> hidden = new HashSet<>();
    private final Timer timer = new Timer(15, e -> tick());
    private Map<Integer, Spot> last = new HashMap<>();
    /** Cards that left the hand without showing up anywhere yet (a spell while its costs are paid). */
    private final Map<Integer, Spot> limbo = new HashMap<>();
    private final Map<Integer, Long> limboSince = new HashMap<>();
    /** Lands just played, possibly from a hand that isn't shown (set from the game thread). */
    /** Spells already shown arriving on the stack, so hiding and showing the stack panel replays nothing. */
    private final Set<Integer> onStack = new HashSet<>();
    private final Set<Integer> playedFromHand = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private boolean settleQueued, skipNext, attached;
    /** What the flights covered in the last frame: the next frame repaints that and their new area only. */
    private Rectangle drawn;
    /** When the middle of the board is free for the next played card (several plays queue up there). */
    private long showcaseFreeAt;

    CardMotion(final CMatchUI matchUI) {
        this.matchUI = matchUI;
    }

    void attach() {
        if (attached) { return; }
        attached = true;
        FView.SINGLETON_INSTANCE.getLpnDocument().add(layer, FView.TARGETING_LAYER, 0);
        layer.setSize(FView.SINGLETON_INSTANCE.getLpnDocument().getSize());
    }

    void detach() {
        attached = false;
        timer.stop();
        flights.clear();
        drawn = null;
        hidden.clear();
        limbo.clear();
        limboSince.clear();
        onStack.clear();
        last = new HashMap<>();
        FView.SINGLETON_INSTANCE.getLpnDocument().remove(layer);
    }

    /** True while this card's real panel should not be drawn, because a copy of it is in flight. */
    public boolean isHidden(final CardView card) {
        return card != null && !hidden.isEmpty() && hidden.contains(card.getId());
    }

    /** Where the card was last seen on screen, in the coordinates of {@code target}; null if it was not. */
    public Rectangle lastSeen(final CardView card, final Component target) {
        Spot s = card == null ? null : last.get(card.getId());
        if (s == null && card != null) { s = limbo.get(card.getId()); }
        return s == null || !layer.isShowing() ? null : SwingUtilities.convertRectangle(layer, s.r, target);
    }

    /** A land was played: if its hand isn't on screen, it flies out of the hand counter. */
    void noteFromHand(final CardView card) {
        if (card != null) { playedFromHand.add(card.getId()); }
    }

    /** The next snapshot only records positions: after undo, cards jump back instead of flying. */
    void skipNextSettle() {
        skipNext = true;
    }

    /** Call after any GUI update that may move cards; the snapshot runs once the batch is done. */
    void requestSettle() {
        if (settleQueued || !attached) { return; }
        settleQueued = true;
        SwingUtilities.invokeLater(() -> {
            settleQueued = false;
            settle();
        });
    }

    private boolean enabled() {
        return ModernTheme.ENABLED && attached && matchUI.isCurrentScreen() && layer.isShowing();
    }

    // ---------------------------------------------------------------- snapshots

    private void settle() {
        if (!attached) { return; }
        layer.setSize(layer.getParent() == null ? layer.getSize() : layer.getParent().getSize());
        final javax.swing.JRootPane root = SwingUtilities.getRootPane(layer);
        if (root != null) {
            root.validate(); // place new panels before reading where they are
        }
        final Map<Integer, Spot> now = collect();
        final Map<Integer, Spot> before = last;
        last = now;
        if (skipNext || !enabled()) {
            skipNext = false;
            limbo.clear();
            limboSince.clear();
            return;
        }
        final long time = System.currentTimeMillis();
        limboSince.values().removeIf(t -> time - t > 60_000);
        limbo.keySet().retainAll(limboSince.keySet());
        for (final Spot to : now.values()) {
            final boolean played = playedFromHand.remove(to.card.getId());
            final boolean stackShown = to.zone == ZoneType.Stack && !onStack.add(to.card.getId());
            if (to.zone != ZoneType.Stack) { onStack.remove(to.card.getId()); }
            Spot from = before.get(to.card.getId());
            if (from == null) {
                from = limbo.remove(to.card.getId());
                limboSince.remove(to.card.getId());
            }
            if (from != null) {
                if (from.zone != to.zone || from.player != null && !from.player.equals(to.player)) {
                    if (to.zone != ZoneType.Hand) { // the hand animates its own arrivals from lastSeen()
                        final boolean playedCard = from.zone == ZoneType.Hand
                                && (to.zone == ZoneType.Stack || to.zone == ZoneType.Battlefield);
                        arrive(to, cardShaped(from.r), from.angle, playedCard);
                    }
                }
            } else if (to.zone == ZoneType.Battlefield && played) {
                final Rectangle hand = zoneAnchor(to.player, ZoneType.Hand);
                if (hand != null) {
                    arrive(to, centeredCard(hand, 0.35), 0, true);
                }
            } else if (to.zone == ZoneType.Stack && !stackShown) {
                // cast from a hand we can't see: fly out of its owner's hand counter
                final Rectangle hand = zoneAnchor(to.player, ZoneType.Hand);
                if (hand != null) {
                    arrive(to, centeredCard(hand, 0.35), 0, true);
                }
            }
        }
        for (final Spot from : before.values()) {
            if (now.containsKey(from.card.getId())) { continue; }
            leave(from);
        }
    }

    private Map<Integer, Spot> collect() {
        final Map<Integer, Spot> spots = new HashMap<>();
        if (!layer.isShowing()) { return spots; }
        for (final VField f : matchUI.getFieldViews()) {
            final Component area = f.getTabletop();
            if (!area.isShowing()) { continue; }
            for (final CardPanel cp : f.getTabletop().getCardPanels()) {
                final CardView c = cp.getCard();
                if (c == null || !cp.isShowing() && cp.isDisplayEnabled()) { continue; }
                final Rectangle r = new Rectangle(cp.getCardX(), cp.getCardY(), cp.getCardWidth(), cp.getCardHeight());
                spots.put(c.getId(), new Spot(c, SwingUtilities.convertRectangle(area, r, layer),
                        ZoneType.Battlefield, c.getController(), cp.getTappedAngle()));
            }
        }
        for (final VHand h : matchUI.getHandViews()) {
            final Component area = h.getHandArea();
            if (!area.isShowing()) { continue; }
            for (final CardPanel cp : h.getHandArea().getCardPanels()) {
                final CardView c = cp.getCard();
                if (c == null) { continue; }
                final Rectangle r = new Rectangle(cp.getCardX(), cp.getCardY(), cp.getCardWidth(), cp.getCardHeight());
                spots.put(c.getId(), new Spot(c, SwingUtilities.convertRectangle(area, r, layer),
                        ZoneType.Hand, c.getController(), 0));
            }
        }
        final VStack stack = matchUI.getCStack().getView();
        for (final VStack.StackInstanceTextArea entry : stack.getEntries()) {
            final StackItemView item = entry.getItem();
            final CardView c = item.getSourceCard();
            if (c == null || item.isAbility() || c.getZone() != ZoneType.Stack || !entry.isShowing()) { continue; }
            spots.putIfAbsent(c.getId(), new Spot(c, SwingUtilities.convertRectangle(entry, entry.getThumbnailBounds(), layer),
                    ZoneType.Stack, item.getActivatingPlayer(), 0));
        }
        return spots;
    }

    /** Where a player's zone is shown: its counter chip, else the avatar. */
    private Rectangle zoneAnchor(final PlayerView p, final ZoneType zone) {
        if (p == null) { return null; }
        final VField f = matchUI.getFieldViewFor(p);
        if (f == null) { return null; }
        Component c = f.getDetailsPanel().getZoneLabel(zone);
        if (c == null || !c.isShowing()) {
            c = f.getAvatarArea();
        }
        if (c == null || !c.isShowing()) { return null; }
        return SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), layer);
    }

    /** Finds where a card that left the visible zones went. */
    private CardView locate(final int id, final PlayerView[] owner, final ZoneType[] zone) {
        final GameView gv = matchUI.getGameView();
        if (gv == null) { return null; }
        final ZoneType[] zones = {ZoneType.Graveyard, ZoneType.Exile, ZoneType.Library, ZoneType.Hand,
                ZoneType.Command, ZoneType.Battlefield};
        for (final PlayerView p : gv.getPlayers()) {
            for (final ZoneType z : zones) {
                final Iterable<CardView> cards = p.getCards(z);
                if (cards == null) { continue; }
                for (final CardView c : cards) {
                    if (c != null && c.getId() == id) {
                        owner[0] = p;
                        zone[0] = z;
                        return c;
                    }
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- flights

    /**
     * A card turned up in a new zone: it flies there from where it was. A played card (a land, or a spell
     * on its way to the stack) is first shown in full in the middle of the board.
     */
    private void arrive(final Spot to, final Rectangle2D fromRect, final double fromAngle, final boolean showcase) {
        final long now = System.currentTimeMillis();
        final Rectangle2D stage = showcase ? showcaseRect() : null;
        final int queued = (int) Math.max(0, showcaseFreeAt - now - SHOW_IN_MS * SLOW);
        if (stage == null || queued > SHOW_MAX_BACKLOG_MS * SLOW) { // too many plays at once: go straight there
            final BufferedImage img = cardImage(to.card, Math.max(140, Math.min(420, to.r.height * 2)));
            if (img == null) { return; }
            final Flight f = new Flight(img, fromRect, cardShaped(to.r), FLY_MS);
            f.cardId = to.card.getId();
            f.angleFrom = fromAngle;
            f.angleTo = to.angle;
            f.arriving = true;
            hidden.add(f.cardId);
            repaintCard(to.card);
            start(f);
            return;
        }
        final double scale = layer.getGraphicsConfiguration() == null ? 1
                : layer.getGraphicsConfiguration().getDefaultTransform().getScaleX();
        final BufferedImage img = cardImage(to.card, (int) Math.round(stage.getHeight() * scale));
        if (img == null) { return; }
        final Flight show = new Flight(img, fromRect, stage, SHOW_IN_MS);
        show.cardId = to.card.getId();
        show.angleFrom = fromAngle;
        show.hold = (queued > 0 ? SHOW_HOLD_BUSY_MS : SHOW_HOLD_MS) * SLOW;
        show.delay = queued;
        final Flight land = new Flight(img, stage, cardShaped(to.r), FLY_MS);
        land.cardId = show.cardId;
        land.angleTo = to.angle;
        land.arriving = true;
        hidden.add(show.cardId);
        repaintCard(to.card);
        start(show);
        land.delay = (int) Math.max(0, show.start + show.ms + show.hold - now);
        start(land);
        showcaseFreeAt = show.start + show.ms + show.hold;
    }

    /** Where a played card is shown: big, in the middle of the battlefields. */
    private Rectangle2D showcaseRect() {
        Rectangle area = null;
        for (final VField f : matchUI.getFieldViews()) {
            final Component c = f.getTabletop();
            if (!c.isShowing()) { continue; }
            final Rectangle r = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), layer);
            area = area == null ? r : area.union(r);
        }
        if (area == null || area.height < 120) { return null; }
        final double h = Math.max(240, Math.min(440, area.height * 0.55));
        final double w = h / CardPanel.ASPECT_RATIO;
        return new Rectangle2D.Double(area.getCenterX() - w / 2, area.getCenterY() - h / 2, w, h);
    }

    private void leave(final Spot from) {
        if (from.zone == ZoneType.Stack && from.card.getZone() == ZoneType.Stack) {
            return; // still on the stack, the stack panel is just not showing
        }
        if (from.zone == ZoneType.Stack) { onStack.remove(from.card.getId()); }
        if (from.zone == ZoneType.Hand) {
            // left the hand: the new zone shows the arrival, from here, once the card turns up there
            limbo.put(from.card.getId(), from);
            limboSince.put(from.card.getId(), System.currentTimeMillis());
            return;
        }
        final PlayerView[] owner = new PlayerView[1];
        final ZoneType[] zone = new ZoneType[1];
        final CardView now = locate(from.card.getId(), owner, zone);
        if (zone[0] == ZoneType.Battlefield) { return; } // still around, just not drawn (e.g. attached)
        final Rectangle target = now == null ? null : zoneAnchor(owner[0], zone[0]);
        final CardView face = now != null && zone[0] != ZoneType.Library && zone[0] != ZoneType.Hand ? now : from.card;
        final BufferedImage img = cardImage(face, Math.max(140, Math.min(420, from.r.height * 2)));
        if (img == null) { return; }
        final Rectangle2D start = cardShaped(from.r);
        final Rectangle2D end;
        if (target != null) {
            end = centeredCard(target, 0.45);
        } else { // gone for good (a token): sink where it stood
            end = new Rectangle2D.Double(start.getCenterX() - start.getWidth() * 0.35, start.getCenterY() - start.getHeight() * 0.35,
                    start.getWidth() * 0.7, start.getHeight() * 0.7);
        }
        final Flight f = new Flight(img, start, end, target != null ? LEAVE_MS : 320);
        f.cardId = from.card.getId();
        f.angleFrom = from.angle;
        f.alphaEnd = target != null ? 0.55f : 0f;
        // a creature that dies from the blow it just struck leaves once it is back in its place
        final long time = System.currentTimeMillis();
        for (final Flight other : flights) {
            if (other.lunge && other.cardId == from.card.getId()) {
                f.delay = (int) Math.max(0, other.start + other.ms - time);
            }
        }
        start(f);
    }

    /** Called on the game thread: lunges the attackers and says how long to hold the damage back. */
    int lunge(final Map<CardView, GameEntityView> strikes) {
        if (!ModernTheme.ENABLED || !attached || !matchUI.isCurrentScreen() || strikes.isEmpty()) { return 0; }
        SwingUtilities.invokeLater(() -> {
            if (!enabled()) { return; }
            int i = 0;
            for (final Map.Entry<CardView, GameEntityView> strike : strikes.entrySet()) {
                final CardPanel attacker = battlefieldPanel(strike.getKey());
                if (attacker == null || !attacker.isShowing()) { continue; }
                final Rectangle target = entityRect(strike.getValue());
                if (target == null) { continue; }
                final Rectangle from = SwingUtilities.convertRectangle(attacker.getParent(), attacker.getBounds(), layer);
                final BufferedImage img = snapshot(attacker);
                final Flight f = new Flight(img, new Rectangle2D.Double(from.x, from.y, from.width, from.height),
                        new Rectangle2D.Double(target.x, target.y, target.width, target.height), LUNGE_OUT_MS + LUNGE_BACK_MS);
                f.lunge = true;
                f.cardId = strike.getKey().getId();
                f.delay = 40 * SLOW * i++; // a ripple rather than all at once
                hidden.add(f.cardId);
                attacker.repaint();
                start(f);
            }
        });
        return (LUNGE_OUT_MS + 80 + Math.min(4, strikes.size() - 1) * 40) * SLOW;
    }

    private Rectangle entityRect(final GameEntityView e) {
        if (e instanceof CardView c) {
            final CardPanel p = battlefieldPanel(c);
            if (p == null || !p.isShowing()) { return null; }
            final Rectangle r = new Rectangle(p.getCardX(), p.getCardY(), p.getCardWidth(), p.getCardHeight());
            return SwingUtilities.convertRectangle(p.getParent(), r, layer);
        }
        if (e instanceof PlayerView p) {
            final VField f = matchUI.getFieldViewFor(p);
            final Component avatar = f == null ? null : f.getAvatarArea();
            if (avatar == null || !avatar.isShowing()) { return null; }
            return SwingUtilities.convertRectangle(avatar.getParent(), avatar.getBounds(), layer);
        }
        return null;
    }

    private CardPanel battlefieldPanel(final CardView c) {
        if (c == null) { return null; }
        for (final VField f : matchUI.getFieldViews()) {
            final CardPanel p = f.getTabletop().getCardPanel(c.getId());
            if (p != null) { return p; }
        }
        return null;
    }

    private void repaintCard(final CardView c) {
        final CardPanel p = battlefieldPanel(c);
        if (p != null) { p.repaint(); }
        matchUI.getCStack().getView().repaintSelection();
    }

    private void start(final Flight f) {
        final long now = System.currentTimeMillis();
        if (!f.lunge && f.cardId >= 0) {
            // the card is still on its way somewhere (shown in the middle, say): go on from there afterwards
            for (final Flight other : new ArrayList<>(flights)) {
                if (other.lunge || other.cardId != f.cardId || other == f) { continue; }
                if (now < other.start && other.arriving) {
                    // replaces a move that has not begun yet
                    flights.remove(other);
                    f.from = other.from;
                    f.angleFrom = other.angleFrom;
                    f.delay = (int) Math.max(f.delay, other.start - now);
                } else {
                    f.from = other.to;
                    f.angleFrom = other.angleTo;
                    f.delay = (int) Math.max(f.delay, other.start + other.ms + other.hold - now);
                }
            }
        }
        f.start = now + f.delay;
        flights.add(f);
        if (!timer.isRunning()) { timer.start(); }
        repaintFlights();
    }

    /** Repaints only where flights were drawn last frame and where they are now, not the whole screen. */
    private void repaintFlights() {
        final long now = System.currentTimeMillis();
        Rectangle area = null;
        for (final Flight f : flights) {
            final Rectangle b = f.bounds(now);
            if (b != null) { area = area == null ? b : area.union(b); }
        }
        boolean still = area != null && area.equals(drawn);
        for (final Flight f : flights) {
            if (!f.isStill(now)) { still = false; break; }
        }
        if (still) { return; } // only a card held in the middle: nothing moves
        final Rectangle dirty = drawn == null ? area : area == null ? drawn : drawn.union(area);
        drawn = area;
        if (dirty != null) { layer.repaint(dirty); }
    }

    private void tick() {
        final long now = System.currentTimeMillis();
        for (final Flight f : new ArrayList<>(flights)) {
            final float t = f.progress(now);
            if (f.arriving && !f.revealed && t >= REVEAL_AT) {
                f.revealed = true;
                if (!movesLater(f)) { hidden.remove(f.cardId); }
                final CardPanel p = battlefieldPanel(cardOf(f.cardId));
                if (p != null) { p.markArrival(); p.repaint(); }
                matchUI.getCStack().getView().repaintSelection();
            }
            if (now >= f.start + f.ms + f.hold) {
                flights.remove(f);
                if (f.lunge) {
                    hidden.remove(f.cardId);
                    final CardPanel p = battlefieldPanel(cardOf(f.cardId));
                    if (p != null) { p.repaint(); }
                }
            }
        }
        repaintFlights();
        if (flights.isEmpty()) {
            timer.stop();
            if (!hidden.isEmpty()) { // nothing is flying any more: nothing may stay invisible
                hidden.clear();
                for (final VField fv : matchUI.getFieldViews()) { fv.getTabletop().repaint(); }
            }
        }
    }

    /** True if the card has another move queued after this flight, so it must stay hidden where it is. */
    private boolean movesLater(final Flight f) {
        for (final Flight other : flights) {
            if (other != f && !other.lunge && other.cardId == f.cardId && other.start > f.start) { return true; }
        }
        return false;
    }

    private CardView cardOf(final int id) {
        final Spot s = last.get(id);
        return s == null ? null : s.card;
    }

    // ---------------------------------------------------------------- images and geometry

    private BufferedImage cardImage(final CardView card, final int h) {
        final int w = Math.round(h / CardPanel.ASPECT_RATIO);
        try {
            final BufferedImage img = ImageCache.getImage(card, matchUI.getLocalPlayers(), w, h);
            if (img != null) { return img; }
        } catch (final RuntimeException ignored) { }
        return null;
    }

    /** Paints a component into a HiDPI-sharp image, as it looks right now. */
    private static BufferedImage snapshot(final Component c) {
        final double scale = c.getGraphicsConfiguration() == null ? 1
                : c.getGraphicsConfiguration().getDefaultTransform().getScaleX();
        final BufferedImage img = new BufferedImage(Math.max(1, (int) Math.ceil(c.getWidth() * scale)),
                Math.max(1, (int) Math.ceil(c.getHeight() * scale)), BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = img.createGraphics();
        g.scale(scale, scale);
        c.paint(g);
        g.dispose();
        return img;
    }

    /** A card-proportioned rectangle centered on {@code r}, as tall as it (battlefield tiles aren't card shaped). */
    private static Rectangle2D cardShaped(final Rectangle r) {
        final double ratio = r.height / (double) Math.max(1, r.width);
        if (Math.abs(ratio - CardPanel.ASPECT_RATIO) < 0.08) {
            return new Rectangle2D.Double(r.x, r.y, r.width, r.height);
        }
        final double h = Math.max(r.height, r.width * 1.05);
        final double w = h / CardPanel.ASPECT_RATIO;
        return new Rectangle2D.Double(r.getCenterX() - w / 2, r.getCenterY() - h / 2, w, h);
    }

    /** A small card centered on a chip or avatar. */
    private static Rectangle2D centeredCard(final Rectangle r, final double heightFactor) {
        final double h = Math.max(34, Math.min(90, Math.max(r.height, 60) * heightFactor * 2));
        final double w = h / CardPanel.ASPECT_RATIO;
        return new Rectangle2D.Double(r.getCenterX() - w / 2, r.getCenterY() - h / 2, w, h);
    }

    private static final class Flight {
        final BufferedImage img;
        /** The card with its corners cut away, drawn without a clip (a clipped draw is slow software rendering). */
        private BufferedImage rounded;
        Rectangle2D from;
        final Rectangle2D to;
        final int ms;
        /** How long the card stays where it arrived before the flight ends (a played card shown in full). */
        int hold;
        int cardId = -1, delay;
        long start;
        double angleFrom, angleTo;
        float alphaEnd = 1f;
        boolean arriving, revealed, lunge;

        Flight(final BufferedImage img, final Rectangle2D from, final Rectangle2D to, final int ms) {
            this.img = img;
            this.from = from;
            this.to = to;
            this.ms = ms * SLOW;
        }

        /** True while nothing about this flight changes on screen: waiting to begin, or holding still. */
        boolean isStill(final long now) {
            return now < start ? !lunge : now >= start + ms && (hold > 0 || !arriving);
        }

        float progress(final long now) {
            return now < start ? 0f : Math.min(1f, (now - start) / (float) ms);
        }

        /** Where and how the card is drawn at a moment: centre, size, angle, opacity and shadow. */
        private record Pose(double cx, double cy, double w, double h, double angle, float alpha, double shadow) { }

        void paint(final Graphics2D g0, final long now) {
            final Pose p = pose(now);
            if (p != null) { draw(g0, p.cx, p.cy, p.w, p.h, p.angle, p.alpha, p.shadow); }
        }

        /** The area painted at this moment, with room for the shadow; null when nothing is drawn. */
        Rectangle bounds(final long now) {
            final Pose p = pose(now);
            if (p == null) { return null; }
            final double cos = Math.abs(Math.cos(p.angle)), sin = Math.abs(Math.sin(p.angle));
            final double bw = p.w * cos + p.h * sin, bh = p.w * sin + p.h * cos;
            final int pad = 18; // shadow offset plus antialiasing
            return new Rectangle((int) Math.floor(p.cx - bw / 2) - pad, (int) Math.floor(p.cy - bh / 2) - pad,
                    (int) Math.ceil(bw) + 2 * pad, (int) Math.ceil(bh) + 2 * pad);
        }

        private Pose pose(final long now) {
            if (now < start) {
                return lunge ? new Pose(from.getCenterX(), from.getCenterY(), from.getWidth(), from.getHeight(), 0, 1f, 0) : null;
            }
            final float t = progress(now);
            if (lunge) {
                final float out = LUNGE_OUT_MS * SLOW / (float) ms;
                final double k = t < out ? Math.pow(t / out, 2.2) // speeds up into the blow
                        : 1 - ModernFx.easeOutCubic((t - out) / (1 - out)); // then settles back
                final double dx = to.getCenterX() - from.getCenterX(), dy = to.getCenterY() - from.getCenterY();
                // travel until the edges meet, not into the target's middle
                final double len = Math.max(1, Math.hypot(dx, dy));
                final double reach = Math.max(0, len - (from.getHeight() + to.getHeight()) * 0.42) / len;
                final double s = 1 + 0.12 * k;
                return new Pose(from.getCenterX() + dx * reach * k, from.getCenterY() + dy * reach * k,
                        from.getWidth() * s, from.getHeight() * s, 0, 1f, k);
            }
            final double e = ModernFx.easeInOut(t);
            final double cx = lerp(from.getCenterX(), to.getCenterX(), e);
            final double cy = lerp(from.getCenterY(), to.getCenterY(), e) - Math.sin(Math.PI * e) * 26; // arc
            final double lift = 1 + 0.10 * Math.sin(Math.PI * e);
            final double w = lerp(from.getWidth(), to.getWidth(), e) * lift;
            final double h = lerp(from.getHeight(), to.getHeight(), e) * lift;
            float alpha = 1f;
            if (arriving && t > REVEAL_AT) {
                alpha = 1f - (t - REVEAL_AT) / (1f - REVEAL_AT);
            } else if (!arriving) {
                alpha = (float) (1 - (1 - alphaEnd) * e * e);
            }
            return new Pose(cx, cy, w, h, lerp(angleFrom, angleTo, e), alpha, Math.sin(Math.PI * e));
        }

        private void draw(final Graphics2D g0, final double cx, final double cy, final double w, final double h,
                          final double angle, final float alpha, final double shadow) {
            final Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
            g.translate(cx, cy);
            if (angle != 0) { g.rotate(angle); }
            final double arc = Math.min(w, h) * 0.06;
            if (!lunge || shadow > 0) {
                final int off = (int) Math.round(4 + 10 * shadow);
                g.setColor(new Color(0, 0, 0, (int) Math.round(70 + 50 * shadow)));
                g.fill(new RoundRectangle2D.Double(-w / 2 + off * 0.4, -h / 2 + off, w, h, arc * 2, arc * 2));
            }
            if (!lunge && rounded == null) {
                rounded = forge.toolbox.RoundedImages.bake(img, img.getWidth(), img.getHeight(),
                        Math.min(img.getWidth(), img.getHeight()) * 0.06f);
            }
            g.drawImage(lunge ? img : rounded, (int) Math.round(-w / 2), (int) Math.round(-h / 2),
                    (int) Math.round(w), (int) Math.round(h), null);
            g.dispose();
        }

        private static double lerp(final double a, final double b, final double t) {
            return a + (b - a) * t;
        }
    }

    /** A see-through layer over the match screen that only draws flights and never takes the mouse. */
    private final class Layer extends JComponent {
        Layer() {
            setOpaque(false);
        }

        @Override
        public boolean contains(final int x, final int y) {
            return false;
        }

        @Override
        protected void paintComponent(final Graphics g) {
            if (flights.isEmpty()) { return; }
            final long now = System.currentTimeMillis();
            final Graphics2D g2 = (Graphics2D) g;
            for (final Flight f : flights) {
                f.paint(g2, now);
            }
        }
    }
}
