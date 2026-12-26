package forge.view.arcane;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.Multiset;
import com.mortennobel.imagescaling.ResampleOp;

import forge.ImageCache;
import forge.StaticData;
import forge.card.CardRules;
import forge.card.CardTypeView;
import forge.card.ColorSet;
import forge.game.card.CardView;
import forge.game.card.CardView.CardStateView;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.player.PlayerView;
import forge.item.PaperCard;
import forge.localinstance.skin.FSkinProp;
import forge.toolbox.FSkin;
import forge.toolbox.ModernTheme;
import forge.util.CardTranslation;

/**
 * Paints a battlefield permanent as an art tile: the card's illustration filling the tile,
 * a slim name plate, a power/toughness (or loyalty/defense) badge and small icons for the
 * keywords and states that matter in combat. Used only in the modern UI; the full card stays
 * one hover away in the card picture panel.
 */
final class ModernCardTile {
    private ModernCardTile() { }

    /** Height:width of a battlefield tile: square, like Arena (a printed card is 1.4). */
    static final float TILE_ASPECT = 1.0f;

    // Art box of a 488x680 card scan that is inside the illustration for the old (1993-2003),
    // modern (2003-2014) and current frames alike.
    private static final float ART_X0 = 0.115f, ART_X1 = 0.885f, ART_Y0 = 0.115f, ART_Y1 = 0.535f;

    private static final Cache<String, BufferedImage> ART_CACHE = CacheBuilder.newBuilder().maximumSize(300).build();
    private static final Map<String, int[]> PRINTED_PT = new ConcurrentHashMap<>();

    private static final Color C_WHITE = new Color(0xE9DFC2);
    private static final Color C_BLUE = new Color(0x3F86D8);
    private static final Color C_BLACK = new Color(0x7A6F86);
    private static final Color C_RED = new Color(0xDB5340);
    private static final Color C_GREEN = new Color(0x3FA35E);
    private static final Color C_GOLD = new Color(0xD9B44A);
    private static final Color C_COLORLESS = new Color(0x9AA3AE);
    private static final Color C_LAND = new Color(0x8C7A5B);

    static final Color GLOW_ATTACK = new Color(0xFF6A3D);
    static final Color GLOW_CHOSEN = new Color(0xC36BFF);
    static final Color GLOW_PLAYABLE = new Color(0x4C8DFF);
    /** Cards you can play right now breathe in this cyan. */
    static final Color GLOW_PLAYABLE_CYAN = new Color(0x38C8FF);
    static final Color BUFF = new Color(0x5BD38A);
    static final Color DEBUFF = new Color(0xFF6B61);

    private static Font fontCache;
    private static float fontCacheSize = -1;

    static boolean appliesTo(final CardPanel panel, final CardView card) {
        return ModernTheme.ENABLED && card != null && panel.getParent() instanceof PlayArea;
    }

    // ---------------------------------------------------------------- colours

    static Color frameColor(final CardView card, final boolean canShow) {
        if (!canShow || card.isFaceDown()) {
            return ModernTheme.LINE_STRONG;
        }
        final CardStateView st = card.getCurrentState();
        final CardTypeView type = st.getType();
        if (type != null && type.isLand()) {
            if (type.hasSubtype("Plains")) { return C_WHITE; }
            if (type.hasSubtype("Island")) { return C_BLUE; }
            if (type.hasSubtype("Swamp")) { return C_BLACK; }
            if (type.hasSubtype("Mountain")) { return C_RED; }
            if (type.hasSubtype("Forest")) { return C_GREEN; }
            return C_LAND;
        }
        final ColorSet cs = st.getColors();
        if (cs == null || cs.isColorless()) { return C_COLORLESS; }
        if (cs.isMulticolor()) { return C_GOLD; }
        if (cs.hasWhite()) { return C_WHITE; }
        if (cs.hasBlue()) { return C_BLUE; }
        if (cs.hasBlack()) { return C_BLACK; }
        if (cs.hasRed()) { return C_RED; }
        return C_GREEN;
    }

    // ---------------------------------------------------------------- art

    /** The illustration cropped to fill a w x h pixel tile with rounded corners, or null while the scan is not available. */
    static BufferedImage art(final CardView card, final Iterable<PlayerView> viewers, final int w, final int h) {
        if (w < 4 || h < 4) { return null; }
        final String key = card.getCurrentState().getImageKey(viewers);
        if (key == null || key.isEmpty()) { return null; }
        final String cacheKey = key + "#tile#" + w + "x" + h;
        final BufferedImage cached = ART_CACHE.getIfPresent(cacheKey);
        if (cached != null) { return cached; }

        final BufferedImage original = ImageCache.getOriginalImage(key, false, card);
        if (original == null || ImageCache.isDefaultImage(original)) { return null; }

        final int ow = original.getWidth(), oh = original.getHeight();
        float sx0, sy0, sx1, sy1;
        final CardTypeView type = card.getCurrentState().getType();
        final boolean faceDown = card.isFaceDown();
        if (faceDown || ow > oh * 1.05f || (card.isSplitCard() && !faceDown) || oh < 100) {
            // sleeves, landscape scans (battles, planes) and split cards: use the whole picture
            sx0 = 0; sy0 = 0; sx1 = ow; sy1 = oh;
        } else if (type != null && type.hasSubtype("Saga")) {
            sx0 = ow * 0.52f; sx1 = ow * 0.92f; sy0 = oh * 0.12f; sy1 = oh * 0.86f;
        } else if (type != null && type.hasSubtype("Class")) {
            sx0 = ow * 0.08f; sx1 = ow * 0.48f; sy0 = oh * 0.12f; sy1 = oh * 0.86f;
        } else {
            sx0 = ow * ART_X0; sx1 = ow * ART_X1; sy0 = oh * ART_Y0; sy1 = oh * ART_Y1;
        }
        // cover: trim the source box to the tile's aspect, keeping its centre (slightly high, where faces are)
        final float boxW = sx1 - sx0, boxH = sy1 - sy0;
        final float target = (float) w / h;
        if (boxW / boxH > target) {
            final float nw = boxH * target;
            sx0 += (boxW - nw) / 2f;
            sx1 = sx0 + nw;
        } else {
            final float nh = boxW / target;
            final float slack = boxH - nh;
            sy0 += slack * 0.35f;
            sy1 = sy0 + nh;
        }
        final int ix = Math.max(0, Math.round(sx0)), iy = Math.max(0, Math.round(sy0));
        final int iw = Math.min(ow - ix, Math.max(1, Math.round(sx1 - sx0)));
        final int ih = Math.min(oh - iy, Math.max(1, Math.round(sy1 - sy0)));
        BufferedImage crop = original.getSubimage(ix, iy, iw, ih);
        BufferedImage result;
        try {
            if (crop.getWidth() >= 3 && crop.getHeight() >= 3 && (crop.getWidth() != w || crop.getHeight() != h)) {
                if (crop.getType() == BufferedImage.TYPE_CUSTOM) {
                    final BufferedImage copy = new BufferedImage(crop.getWidth(), crop.getHeight(), BufferedImage.TYPE_INT_RGB);
                    final Graphics2D cg = copy.createGraphics();
                    cg.drawImage(crop, 0, 0, null);
                    cg.dispose();
                    crop = copy;
                }
                result = new ResampleOp(w, h).filter(crop, null);
            } else {
                result = crop;
            }
        } catch (final RuntimeException ex) {
            result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            final Graphics2D rg = result.createGraphics();
            rg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            rg.drawImage(crop, 0, 0, w, h, null);
            rg.dispose();
        }
        // round the corners now, so painting the tile is a plain blit rather than a clipped draw
        final float screenScale = forge.gui.GuiBase.getInterface().getScreenScale();
        result = forge.toolbox.RoundedImages.bake(result, w, h, Math.max(5f * screenScale, w * 0.075f));
        ART_CACHE.put(cacheKey, result);
        return result;
    }

    static void clearCache() {
        ART_CACHE.invalidateAll();
    }

    // ---------------------------------------------------------------- base

    static RoundRectangle2D shape(final int x, final int y, final int w, final int h) {
        final float r = Math.max(5f, w * 0.075f);
        return new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2);
    }

    /** Outer glow ring used for hover, selection, attack and the like. */
    static void glow(final Graphics2D g, final int x, final int y, final int w, final int h, final Color c, final int strength) {
        final float r = Math.max(5f, w * 0.075f);
        final float k = c.getAlpha() / 255f;
        for (int i = strength; i >= 1; i--) {
            final int a = Math.min(255, 40 + (strength - i) * 50);
            g.setColor(ModernTheme.alpha(c, Math.round(k * (i == 1 ? 235 : a / 2))));
            final float o = i * 1.6f;
            g.fill(new RoundRectangle2D.Float(x - o, y - o, w + o * 2, h + o * 2, (r + o) * 2, (r + o) * 2));
        }
    }

    static void paintBase(final Graphics2D g, final CardView card, final Iterable<PlayerView> viewers, final boolean canShow,
            final int x, final int y, final int w, final int h, final float screenScale) {
        final RoundRectangle2D outer = shape(x, y, w, h);
        // drop shadow
        g.setColor(new Color(0, 0, 0, 90));
        g.fill(shape(x + 1, y + 3, w, h));

        final Color frame = frameColor(card, canShow);
        g.setColor(ModernTheme.mix(frame, Color.BLACK, 0.35));
        g.fill(outer);

        final int bw = Math.max(2, Math.round(w * 0.025f));
        final int ax = x + bw, ay = y + bw, aw = w - bw * 2, ah = h - bw * 2;
        BufferedImage img = null;
        if (canShow || card.isFaceDown()) {
            img = art(card, viewers, Math.round(aw * screenScale), Math.round(ah * screenScale));
        }
        if (img != null) {
            final Object oldInterp = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, ax, ay, aw, ah, null); // corners are already rounded: no clip needed
            if (oldInterp != null) { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldInterp); }
        } else {
            // no scan yet: a tinted plate with the name in the middle
            final Shape oldClip = g.getClip();
            g.clip(shape(ax, ay, aw, ah));
            g.setPaint(new GradientPaint(ax, ay, ModernTheme.mix(frame, ModernTheme.SURFACE_2, 0.55), ax, ay + ah,
                    ModernTheme.mix(frame, ModernTheme.BG, 0.8)));
            g.fillRect(ax, ay, aw, ah);
            g.setClip(oldClip);
        }

        // frame: a coloured hairline with a light inner edge
        g.setStroke(new BasicStroke(Math.max(1.5f, w * 0.018f)));
        g.setColor(frame);
        g.draw(shape(x + 1, y + 1, w - 2, h - 2));
        g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(255, 255, 255, 40));
        g.draw(shape(ax, ay, aw - 1, ah - 1));
    }

    // ---------------------------------------------------------------- overlays

    private static Font font(final float size) {
        if (fontCache == null || fontCacheSize != size) {
            fontCache = ModernTheme.boldFont().deriveFont(size);
            fontCacheSize = size;
        }
        return fontCache;
    }

    static String ellipsize(final String s, final FontMetrics fm, final int maxW) {
        if (fm.stringWidth(s) <= maxW) { return s; }
        final String dots = "…";
        int end = s.length();
        while (end > 1 && fm.stringWidth(s.substring(0, end) + dots) > maxW) { end--; }
        return s.substring(0, end).trim() + dots;
    }

    static int nameBarHeight(final int w) {
        return Math.max(14, Math.round(w * 0.17f));
    }

    static void paintOverlays(final Graphics2D g, final CardPanel panel, final CardView card, final boolean canShow,
            final boolean hasImage, final int x, final int y, final int w, final int h) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        final int bw = Math.max(2, Math.round(w * 0.025f));
        final int ix = x + bw, iy = y + bw, iw = w - bw * 2;
        final CardStateView st = card.getCurrentState();

        // ---- name plate
        final int nh = nameBarHeight(w);
        if (canShow || card.isFaceDown()) {
            final String name = canShow ? CardTranslation.getTranslatedName(st.getName()) : "";
            if (!name.isEmpty()) {
                final Shape oldClip = g.getClip();
                g.clip(shape(ix, iy, iw, h - bw * 2));
                g.setPaint(new GradientPaint(0, iy, new Color(8, 10, 14, 225), 0, iy + nh, new Color(8, 10, 14, 175)));
                g.fillRect(ix, iy, iw, nh);
                g.setClip(oldClip);
                g.setColor(new Color(255, 255, 255, 28));
                g.drawLine(ix, iy + nh, ix + iw - 1, iy + nh);
                final Font f = font(Math.max(9f, Math.min(13f, w * 0.105f)));
                g.setFont(f);
                final FontMetrics fm = g.getFontMetrics();
                final int pad = Math.max(3, Math.round(w * 0.05f));
                final String text = ellipsize(name, fm, iw - pad * 2);
                g.setColor(ModernTheme.TEXT);
                g.drawString(text, ix + pad, iy + (nh - fm.getHeight()) / 2 + fm.getAscent());
            }
            if (!hasImage && canShow) {
                // no scan: show the type line in the middle of the plate
                final String typeLine = st.getType() != null ? st.getType().toString() : "";
                final Font f = ModernTheme.baseFont().deriveFont(Math.max(8f, w * 0.085f));
                g.setFont(f);
                final FontMetrics fm = g.getFontMetrics();
                g.setColor(ModernTheme.TEXT_DIM);
                final String t = ellipsize(typeLine, fm, iw - 8);
                g.drawString(t, ix + (iw - fm.stringWidth(t)) / 2, y + h / 2 + fm.getAscent() / 2);
            }
        }

        // ---- bottom row: keyword icons on the left, stats badge on the right
        final int badgeH = Math.max(16, Math.round(w * 0.2f));
        final int bottom = y + h - bw - Math.max(2, Math.round(w * 0.03f));
        int iconsRight = ix + iw - 2;
        final String[] stats = statsText(card, st, canShow);
        if (stats != null) {
            final int bwidth = paintStatsBadge(g, card, st, stats, ix + iw - 2, bottom, badgeH, w);
            iconsRight = ix + iw - 2 - bwidth - 3;
        }
        if (canShow) {
            paintKeywordIcons(g, st, ix + 2, iconsRight, bottom, badgeH, w);
        }

        // ---- counters under the name plate
        if (card.getCounters() != null && !card.getCounters().isEmpty()) {
            paintCounters(g, card, ix + 2, iy + nh + 3, iw - 4, w);
        }

        // ---- state chips (top right, below the name plate)
        final int chip = Math.max(14, Math.round(w * 0.2f));
        int cy = iy + nh + 3;
        final int cx = ix + iw - chip - 2;
        if (card.isAttacking()) {
            paintStateChip(g, cx, cy, chip, GLOW_ATTACK, 0);
            cy += chip + 3;
        } else if (card.isBlocking()) {
            paintStateChip(g, cx, cy, chip, ModernTheme.BLUE, 1);
            cy += chip + 3;
        }
        if (card.isSick() && st.isCreature()) {
            paintStateChip(g, cx, cy, chip, ModernTheme.TEXT_DIM, 2);
            cy += chip + 3;
        }
        if (card.isPhasedOut()) {
            paintStateChip(g, cx, cy, chip, ModernTheme.TEXT_FAINT, 3);
        }
    }

    /** {main, secondary-or-null, kind} where kind is "pt", "loyalty", "defense" or "vehicle". */
    private static String[] statsText(final CardView card, final CardStateView st, final boolean canShow) {
        if (!canShow && !card.isFaceDown()) { return null; }
        if (st.isCreature()) {
            final int toughnessLeft = st.getToughness() - card.getDamage();
            return new String[] { String.valueOf(st.getPower()), String.valueOf(toughnessLeft), "pt" };
        }
        if (st.isPlaneswalker()) { return new String[] { st.getLoyalty(), null, "loyalty" }; }
        if (st.isBattle()) { return new String[] { st.getDefense(), null, "defense" }; }
        if (st.isVehicle()) {
            return new String[] { String.valueOf(st.getPower()), String.valueOf(st.getToughness()), "vehicle" };
        }
        return null;
    }

    private static int[] printedPT(final CardView card) {
        final String name = card.getCurrentState().getName();
        if (name == null || name.isEmpty() || card.isToken() || card.isFaceDown()) { return null; }
        return PRINTED_PT.computeIfAbsent(name, n -> {
            try {
                final PaperCard pc = StaticData.instance().getCommonCards().getCard(n);
                if (pc == null) { return new int[0]; }
                final CardRules r = pc.getRules();
                if (r == null || r.getMainPart() == null || !r.getMainPart().getType().isCreature()) { return new int[0]; }
                return new int[] { r.getIntPower(), r.getIntToughness() };
            } catch (final RuntimeException e) {
                return new int[0];
            }
        });
    }

    private static int paintStatsBadge(final Graphics2D g, final CardView card, final CardStateView st, final String[] s,
            final int right, final int bottom, final int bh, final int w) {
        final Font f = font(Math.max(10f, Math.min(16f, bh * 0.68f)));
        g.setFont(f);
        final FontMetrics fm = g.getFontMetrics();
        final String kind = s[2];
        Color mainColor = ModernTheme.TEXT, secColor = ModernTheme.TEXT;
        if ("pt".equals(kind)) {
            final int[] printed = printedPT(card);
            if (printed != null && printed.length == 2) {
                if (st.getPower() > printed[0]) { mainColor = BUFF; } else if (st.getPower() < printed[0]) { mainColor = DEBUFF; }
                if (st.getToughness() > printed[1]) { secColor = BUFF; } else if (st.getToughness() < printed[1]) { secColor = DEBUFF; }
            }
            if (card.getDamage() > 0) { secColor = DEBUFF; }
        } else if ("vehicle".equals(kind)) {
            mainColor = secColor = ModernTheme.TEXT_DIM;
        }
        final String sep = "/";
        final int wMain = fm.stringWidth(s[0]);
        final int wSep = s[1] != null ? fm.stringWidth(sep) : 0;
        final int wSec = s[1] != null ? fm.stringWidth(s[1]) : 0;
        final int padX = Math.max(5, bh / 3);
        final int bwidth = Math.max(bh + 4, wMain + wSep + wSec + padX * 2);
        final int bx = right - bwidth, by = bottom - bh;
        final Color edge;
        final Color fill;
        if ("loyalty".equals(kind)) {
            fill = new Color(0x1B1406);
            edge = ModernTheme.ACCENT;
        } else if ("defense".equals(kind)) {
            fill = new Color(0x1E0D0B);
            edge = C_RED;
        } else {
            fill = new Color(14, 17, 23, 235);
            edge = new Color(255, 255, 255, 70);
        }
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(new RoundRectangle2D.Float(bx, by + 1.5f, bwidth, bh, bh * 0.55f, bh * 0.55f));
        g.setColor(fill);
        final RoundRectangle2D rr = new RoundRectangle2D.Float(bx, by, bwidth, bh, bh * 0.55f, bh * 0.55f);
        g.fill(rr);
        g.setColor(edge);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(rr);
        final int ty = by + (bh - fm.getHeight()) / 2 + fm.getAscent();
        int tx = bx + (bwidth - (wMain + wSep + wSec)) / 2;
        g.setColor("loyalty".equals(kind) ? ModernTheme.ACCENT_HI : mainColor);
        g.drawString(s[0], tx, ty);
        if (s[1] != null) {
            tx += wMain;
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(sep, tx, ty);
            tx += wSep;
            g.setColor(secColor);
            g.drawString(s[1], tx, ty);
        }
        return bwidth;
    }

    private static void paintKeywordIcons(final Graphics2D g, final CardStateView st, final int left, final int right,
            final int bottom, final int bh, final int w) {
        final List<FSkinProp> icons = new ArrayList<>(FSkinProp.iconsFromCardState(st));
        if (icons.isEmpty()) { return; }
        final int size = Math.max(14, Math.round(bh * 0.95f));
        final int gap = 2;
        final int room = right - left;
        int fit = Math.max(0, (room + gap) / (size + gap));
        if (fit <= 0) { return; }
        final boolean overflow = icons.size() > fit;
        final int shown = overflow ? Math.max(0, fit - 1) : icons.size();
        int x = left;
        final int y = bottom - size;
        for (int i = 0; i < shown; i++) {
            paintIconDisc(g, x, y, size);
            final int pad = Math.max(2, size / 7);
            FSkin.drawImage(g, FSkin.getImage(icons.get(i)), x + pad, y + pad, size - pad * 2, size - pad * 2);
            x += size + gap;
        }
        if (overflow) {
            paintIconDisc(g, x, y, size);
            final String more = "+" + (icons.size() - shown);
            g.setFont(font(Math.max(8f, size * 0.5f)));
            final FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(more, x + (size - fm.stringWidth(more)) / 2, y + (size - fm.getHeight()) / 2 + fm.getAscent());
        }
    }

    private static void paintIconDisc(final Graphics2D g, final int x, final int y, final int size) {
        g.setColor(new Color(0, 0, 0, 100));
        g.fill(new Ellipse2D.Float(x, y + 1.5f, size, size));
        g.setColor(new Color(14, 17, 23, 225));
        g.fill(new Ellipse2D.Float(x, y, size, size));
        g.setColor(new Color(255, 255, 255, 60));
        g.setStroke(new BasicStroke(1f));
        g.draw(new Ellipse2D.Float(x + 0.5f, y + 0.5f, size - 1, size - 1));
    }

    private static void paintCounters(final Graphics2D g, final CardView card, final int x, final int y, final int maxW, final int w) {
        final Font f = font(Math.max(8.5f, Math.min(12f, w * 0.095f)));
        g.setFont(f);
        final FontMetrics fm = g.getFontMetrics();
        final int ch = fm.getHeight() + 2;
        int cy = y;
        for (final Multiset.Entry<CounterType> e : card.getCounters().entrySet()) {
            final CounterType ct = e.getElement();
            if (ct.is(CounterEnumType.LOYALTY) && card.getCurrentState().isPlaneswalker()) { continue; }
            if (ct.is(CounterEnumType.DEFENSE) && card.getCurrentState().isBattle()) { continue; }
            String label = ct.getCounterOnCardDisplayName();
            if (label == null || label.isEmpty()) { label = ct.getName(); }
            final String count = String.valueOf(e.getCount());
            final int dot = ch - 8;
            final int cw0 = 4 + dot + 4 + fm.stringWidth(count) + 6;
            final String lbl = ellipsize(label, fm, Math.max(0, maxW - cw0 - 4));
            final int cw = cw0 + (lbl.isEmpty() ? 0 : fm.stringWidth(lbl) + 4);
            final RoundRectangle2D rr = new RoundRectangle2D.Float(x, cy, cw, ch, ch, ch);
            g.setColor(new Color(14, 17, 23, 225));
            g.fill(rr);
            final Color cc = new Color(ct.getRed(), ct.getGreen(), ct.getBlue());
            g.setColor(ModernTheme.alpha(cc, 200));
            g.setStroke(new BasicStroke(1f));
            g.draw(rr);
            g.setColor(cc);
            g.fill(new Ellipse2D.Float(x + 4, cy + 4, dot, dot));
            final int ty = cy + (ch - fm.getHeight()) / 2 + fm.getAscent();
            int tx = x + 4 + dot + 4;
            if (!lbl.isEmpty()) {
                g.setColor(ModernTheme.TEXT_DIM);
                g.drawString(lbl, tx, ty);
                tx += fm.stringWidth(lbl) + 4;
            }
            g.setColor(ModernTheme.TEXT);
            g.drawString(count, tx, ty);
            cy += ch + 2;
        }
    }

    /** kind: 0 attacking (sword), 1 blocking (shield), 2 summoning sick (moon), 3 phased out (dashed ring). */
    private static void paintStateChip(final Graphics2D g, final int x, final int y, final int s, final Color c, final int kind) {
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(new Ellipse2D.Float(x, y + 1.5f, s, s));
        g.setColor(new Color(14, 17, 23, 230));
        g.fill(new Ellipse2D.Float(x, y, s, s));
        g.setColor(ModernTheme.alpha(c, 220));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Float(x + 0.6f, y + 0.6f, s - 1.2f, s - 1.2f));
        final float cx = x + s / 2f, cy = y + s / 2f, r = s * 0.28f;
        g.setStroke(new BasicStroke(Math.max(1.4f, s / 9f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(c);
        switch (kind) {
            case 0 -> { // sword pointing up-right
                g.draw(new Line2D.Float(cx - r, cy + r, cx + r, cy - r));
                g.draw(new Line2D.Float(cx - r * 0.95f, cy + r * 0.05f, cx - r * 0.05f, cy + r * 0.95f));
                g.draw(new Line2D.Float(cx - r * 1.15f, cy + r * 1.15f, cx - r * 0.8f, cy + r * 0.8f));
            }
            case 1 -> { // shield
                final GeneralPath p = new GeneralPath();
                p.moveTo(cx, cy - r * 1.1f);
                p.lineTo(cx + r, cy - r * 0.6f);
                p.curveTo(cx + r, cy + r * 0.3f, cx + r * 0.4f, cy + r * 0.9f, cx, cy + r * 1.15f);
                p.curveTo(cx - r * 0.4f, cy + r * 0.9f, cx - r, cy + r * 0.3f, cx - r, cy - r * 0.6f);
                p.closePath();
                g.draw(p);
            }
            case 2 -> { // crescent moon
                final java.awt.geom.Area moon = new java.awt.geom.Area(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
                moon.subtract(new java.awt.geom.Area(new Ellipse2D.Float(cx - r * 0.35f, cy - r * 1.25f, r * 2, r * 2)));
                g.fill(moon);
            }
            default -> {
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 2f, 2.5f }, 0f));
                g.draw(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
            }
        }
        g.setStroke(new BasicStroke(1f));
    }

    /** Marks a chosen card: a crosshair ring in the middle of the art. */
    static void paintReticle(final Graphics2D g, final int x, final int y, final int w, final int h) {
        final float r = Math.max(10f, w * 0.2f);
        final float cx = x + w / 2f, cy = y + h / 2f;
        g.setColor(new Color(0, 0, 0, 130));
        g.fill(new Ellipse2D.Float(cx - r - 3, cy - r - 2, r * 2 + 6, r * 2 + 6));
        g.setStroke(new BasicStroke(Math.max(2f, w * 0.022f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GLOW_CHOSEN);
        g.draw(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        g.setColor(Color.WHITE);
        final float a = r * 0.45f, b = r * 1.25f;
        g.draw(new Line2D.Float(cx, cy - b, cx, cy - a));
        g.draw(new Line2D.Float(cx, cy + a, cx, cy + b));
        g.draw(new Line2D.Float(cx - b, cy, cx - a, cy));
        g.draw(new Line2D.Float(cx + a, cy, cx + b, cy));
        g.fill(new Ellipse2D.Float(cx - 2.5f, cy - 2.5f, 5, 5));
        g.setStroke(new BasicStroke(1f));
    }

    /** Damage taken: a red flash over the art and the amount floating up and fading. */
    static void paintHit(final Graphics2D g, final int x, final int y, final int w, final int h, final float t, final int amount) {
        final float flash = Math.max(0f, 1f - t * 2.2f);
        if (flash > 0) {
            g.setColor(new Color(1f, 0.15f, 0.1f, 0.55f * flash));
            g.fill(shape(x, y, w, h));
        }
        final float a = t < 0.7f ? 1f : Math.max(0f, 1f - (t - 0.7f) / 0.3f);
        final String text = "-" + amount;
        final Font f = ModernTheme.boldFont().deriveFont(Math.max(16f, w * 0.26f));
        g.setFont(f);
        final FontMetrics fm = g.getFontMetrics();
        final float rise = (float) forge.toolbox.ModernFx.easeOutCubic(Math.min(1f, t * 1.4f)) * h * 0.28f;
        final int tx = x + (w - fm.stringWidth(text)) / 2;
        final int ty = Math.round(y + h * 0.55f - rise);
        g.setColor(new Color(0f, 0f, 0f, 0.6f * a));
        g.drawString(text, tx + 1, ty + 2);
        g.setColor(new Color(1f, 0.35f, 0.3f, a));
        g.drawString(text, tx, ty);
    }

    static void dim(final Graphics2D g, final int x, final int y, final int w, final int h, final float alpha) {
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0f, 0f, 0f, alpha));
        g.fill(shape(x, y, w, h));
    }
}
