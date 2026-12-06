package forge.screens.home.quest;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.mortennobel.imagescaling.ResampleOp;

import forge.CachedCardImage;
import forge.ImageCache;
import forge.card.CardRarity;
import forge.card.CardTypeView;
import forge.card.ColorSet;
import forge.card.MagicColor;
import forge.deck.Deck;
import forge.gamemodes.quest.QuestController;
import forge.gamemodes.quest.QuestEvent;
import forge.gamemodes.quest.QuestEventChallenge;
import forge.gamemodes.quest.QuestEventDifficulty;
import forge.gamemodes.quest.QuestMode;
import forge.gamemodes.quest.QuestUtil;
import forge.gamemodes.quest.data.QuestAchievements;
import forge.gamemodes.quest.data.QuestAssets;
import forge.gamemodes.quest.data.QuestPreferences.DifficultyPrefs;
import forge.item.InventoryItem;
import forge.item.PaperCard;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinImage;
import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;
import forge.util.Localizer;

/**
 * Arena-style building blocks for the quest screens (modern UI only): a top bar with rank,
 * progress and currencies, opponent/event tiles with deck art, navigation tiles and a
 * rounded options panel, plus the hub layout that puts them together.
 */
public final class ModernQuestUi {
    private ModernQuestUi() { }

    static final Color EASY = new Color(0x3FB97A);
    static final Color MEDIUM = new Color(0x4C8DFF);
    static final Color HARD = new Color(0xF0943C);
    static final Color EXPERT = new Color(0xE5534B);
    static final Color WILD = new Color(0xB36BFF);

    // ------------------------------------------------------------------ shared drawing

    public static Graphics2D smooth(final Graphics g0) {
        final Graphics2D g = ModernTheme.smooth(g0.create());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    public static Font bold(final float size) { return ModernTheme.boldFont().deriveFont(size); }
    public static Font regular(final float size) { return ModernTheme.baseFont().deriveFont(size); }

    /** A rounded pill with an optional icon; returns its width. */
    public static int chip(final Graphics2D g, final int x, final int y, final int h, final SkinImage icon, final String text,
            final Color textColor, final Color fill, final Color edge, final boolean measureOnly) {
        g.setFont(bold(13f));
        final FontMetrics fm = g.getFontMetrics();
        final int is = icon == null ? 0 : h - 10;
        final int w = 12 + (icon == null ? 0 : is + 7) + fm.stringWidth(text) + 12;
        if (measureOnly) { return w; }
        g.setColor(fill);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, h, h));
        g.setColor(edge);
        g.setStroke(new BasicStroke(1f));
        g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, h, h));
        int tx = x + 12;
        if (icon != null) {
            FSkin.drawImage(g, icon, tx, y + 5, is, is);
            tx += is + 7;
        }
        g.setColor(textColor);
        g.drawString(text, tx, y + (h - fm.getHeight()) / 2 + fm.getAscent());
        return w;
    }

    public static String ellipsize(final String s, final FontMetrics fm, final int maxW) {
        if (s == null) { return ""; }
        if (fm.stringWidth(s) <= maxW) { return s; }
        int end = s.length();
        while (end > 1 && fm.stringWidth(s.substring(0, end) + "…") > maxW) { end--; }
        return s.substring(0, end).trim() + "…";
    }

    /** Word-wraps text into at most maxLines lines; the last one ends in an ellipsis if cut. */
    public static List<String> wrap(final String text, final FontMetrics fm, final int maxW, final int maxLines) {
        final List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) { return lines; }
        final String[] words = text.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        int i = 0;
        for (; i < words.length; i++) {
            final String tryLine = cur.length() == 0 ? words[i] : cur + " " + words[i];
            if (fm.stringWidth(tryLine) <= maxW) {
                cur = new StringBuilder(tryLine);
            } else {
                if (cur.length() > 0) { lines.add(cur.toString()); }
                cur = new StringBuilder(words[i]);
                if (lines.size() == maxLines) { break; }
            }
        }
        if (lines.size() < maxLines && cur.length() > 0) { lines.add(cur.toString()); i = words.length; }
        if (i < words.length && !lines.isEmpty()) {
            final int last = lines.size() - 1;
            String t = lines.get(last);
            while (t.length() > 1 && fm.stringWidth(t + "\u2026") > maxW) { t = t.substring(0, t.length() - 1); }
            lines.set(last, t.trim() + "\u2026");
        }
        return lines;
    }

    static Color difficultyColor(final QuestEventDifficulty d) {
        if (d == null) { return ModernTheme.TEXT_DIM; }
        return switch (d) {
            case EASY -> EASY;
            case MEDIUM -> MEDIUM;
            case HARD -> HARD;
            case EXPERT -> EXPERT;
            default -> WILD;
        };
    }

    static String difficultyLabel(final QuestEventDifficulty d) {
        if (d == null) { return "?"; }
        return switch (d) {
            case EASY -> "Easy";
            case MEDIUM -> "Medium";
            case HARD -> "Hard";
            case EXPERT -> "Expert";
            default -> "Wild";
        };
    }

    // ------------------------------------------------------------------ deck art

    private static final Map<String, BufferedImage> ART = new HashMap<>();
    private static final Map<Deck, PaperCard> SIGNATURE = new java.util.WeakHashMap<>();

    /** The card that best represents a deck: its rarest legendary creature or planeswalker, else its rarest creature. */
    public static PaperCard signatureCard(final Deck deck) {
        if (deck == null) { return null; }
        return SIGNATURE.computeIfAbsent(deck, d -> {
            PaperCard best = null;
            int bestScore = Integer.MIN_VALUE;
            for (final Entry<PaperCard, Integer> e : d.getMain()) {
                final PaperCard pc = e.getKey();
                final CardTypeView type = pc.getRules() == null ? null : pc.getRules().getType();
                if (type == null || type.isLand()) { continue; }
                int score = 0;
                final CardRarity r = pc.getRarity();
                if (r == CardRarity.MythicRare) { score += 40; } else if (r == CardRarity.Rare) { score += 30; } else if (r == CardRarity.Uncommon) { score += 15; }
                if (type.isPlaneswalker()) { score += 30; }
                if (type.isCreature()) { score += 20; }
                if (type.isLegendary()) { score += 10; }
                score += Math.min(8, pc.getRules().getManaCost().getCMC());
                score += Math.min(4, e.getValue());
                if (score > bestScore) { bestScore = score; best = pc; }
            }
            return best;
        });
    }

    /** Illustration of the card cropped to w x h, or null while it downloads (repaint is called when it arrives). */
    public static BufferedImage art(final PaperCard pc, final int w, final int h, final Component repaintMe) {
        if (pc == null || w < 4 || h < 4) { return null; }
        final String key = pc.getImageKey(false);
        final String cacheKey = key + "#q#" + w + "x" + h;
        final BufferedImage cached = ART.get(cacheKey);
        if (cached != null) { return cached; }
        final BufferedImage orig = ImageCache.getOriginalImage(key, false, null);
        if (orig == null || ImageCache.isDefaultImage(orig)) {
            CachedCardImage.fetch(key, repaintMe::repaint);
            return null;
        }
        final int ow = orig.getWidth(), oh = orig.getHeight();
        float sx0 = ow * 0.115f, sx1 = ow * 0.885f, sy0 = oh * 0.115f, sy1 = oh * 0.535f;
        if (ow > oh) { sx0 = 0; sx1 = ow; sy0 = 0; sy1 = oh; }
        final float bw = sx1 - sx0, bh = sy1 - sy0, target = (float) w / h;
        if (bw / bh > target) {
            final float nw = bh * target; sx0 += (bw - nw) / 2; sx1 = sx0 + nw;
        } else {
            final float nh = bw / target; sy0 += (bh - nh) * 0.3f; sy1 = sy0 + nh;
        }
        BufferedImage crop = orig.getSubimage(Math.round(sx0), Math.round(sy0),
                Math.max(1, Math.min(ow - Math.round(sx0), Math.round(sx1 - sx0))),
                Math.max(1, Math.min(oh - Math.round(sy0), Math.round(sy1 - sy0))));
        final BufferedImage rgb = new BufferedImage(crop.getWidth(), crop.getHeight(), BufferedImage.TYPE_INT_RGB);
        final Graphics2D cg = rgb.createGraphics();
        cg.drawImage(crop, 0, 0, null);
        cg.dispose();
        BufferedImage out;
        try {
            out = new ResampleOp(w, h).filter(rgb, null);
        } catch (final RuntimeException ex) {
            out = rgb;
        }
        ART.put(cacheKey, out);
        return out;
    }

    public static ColorSet deckColors(final Deck deck) {
        if (deck == null) { return ColorSet.fromMask(0); }
        byte mask = 0;
        for (final Entry<PaperCard, Integer> e : deck.getMain()) {
            if (e.getKey().getRules() != null) {
                mask |= e.getKey().getRules().getColor().getColor();
            }
        }
        return ColorSet.fromMask(mask);
    }

    public static void paintPips(final Graphics2D g, final ColorSet cs, final int x, final int y, final int size) {
        int px = x;
        for (final String c : new String[] {"W", "U", "B", "R", "G"}) {
            final byte m = MagicColor.fromName(c);
            if (cs.hasAnyColor(m)) {
                g.setColor(new Color(0, 0, 0, 90));
                g.fill(new Ellipse2D.Float(px, y + 1, size, size));
                FSkin.drawImage(g, FSkin.getImage(FSkinProp.MANA_IMG.get(c)), px, y, size, size);
                px += size + 3;
            }
        }
    }

    // ------------------------------------------------------------------ top bar

    /** Title, rank with progress to the next one, currencies, the current deck and the next challenge. */
    static final class TopBar extends JComponent {
        private static final long serialVersionUID = 1L;
        private final String title;
        private final boolean hints;
        private Rectangle deckChip = new Rectangle();

        TopBar(final String title) {
            this(title, true);
        }

        TopBar(final String title, final boolean hints) {
            this.title = title;
            this.hints = hints;
            setOpaque(false);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(final MouseEvent e) {
                    if (deckChip.contains(e.getPoint())) {
                        forge.screens.home.CHomeUI.SINGLETON_INSTANCE.itemClick(forge.gui.framework.EDocID.HOME_QUESTDECKS);
                    }
                }
            });
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(final MouseEvent e) {
                    setCursor(java.awt.Cursor.getPredefinedCursor(deckChip.contains(e.getPoint())
                            ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
                }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(600, 128);
        }

        @Override
        protected void paintComponent(final Graphics g0) {
            final QuestController quest = FModel.getQuest();
            final QuestAchievements qa = quest.getAchievements();
            if (qa == null) { return; }
            final QuestAssets assets = quest.getAssets();
            final Graphics2D g = smooth(g0);
            final int w = getWidth();

            // title and rank
            g.setFont(bold(32f));
            g.setColor(ModernTheme.TEXT);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(title, 0, fm.getAscent());
            final int level = qa.getLevel();
            final int per = Math.max(1, FModel.getQuestPreferences().getPrefInt(DifficultyPrefs.WINS_RANKUP, qa.getDifficulty()));
            final int into = qa.getWin() % per;
            g.setFont(bold(14f));
            fm = g.getFontMetrics();
            final String rank = quest.getRank();
            g.setColor(ModernTheme.ACCENT);
            g.drawString(rank, 2, 62);
            // progress to the next rank
            final int barX = 2, barY = 72, barW = 300, barH = 8;
            g.setColor(ModernTheme.SURFACE_3);
            g.fill(new RoundRectangle2D.Float(barX, barY, barW, barH, barH, barH));
            final float p = into / (float) per;
            if (p > 0) {
                g.setPaint(new GradientPaint(barX, 0, ModernTheme.ACCENT_LO, barX + barW, 0, ModernTheme.ACCENT_HI));
                g.fill(new RoundRectangle2D.Float(barX, barY, Math.max(barH, barW * p), barH, barH, barH));
            }
            g.setFont(regular(12f));
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString((per - into) + (per - into == 1 ? " win" : " wins") + " to " + quest.getRank(level + 1), barX + barW + 12, barY + 8);

            // currencies, right aligned
            final List<Object[]> chips = new ArrayList<>();
            chips.add(new Object[] {FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), QuestUtil.formatCredits(assets.getCredits()), ModernTheme.ACCENT_HI});
            if (quest.getMode() == QuestMode.Fantasy) {
                chips.add(new Object[] {FSkin.getImage(FSkinProp.ICO_QUEST_LIFE), String.valueOf(assets.getLife(quest.getMode())), ModernTheme.TEXT});
            }
            chips.add(new Object[] {FSkin.getImage(FSkinProp.ICO_QUEST_PLUS), qa.getWin() + " W  ·  " + qa.getLost() + " L", ModernTheme.TEXT});
            chips.add(new Object[] {FSkin.getImage(FSkinProp.ICO_QUEST_PLUSPLUS), "Streak " + qa.getWinStreakCurrent() + " (best " + qa.getWinStreakBest() + ")", ModernTheme.TEXT});
            final int ch = 34;
            int total = 0;
            for (final Object[] c : chips) {
                total += chip(g, 0, 0, ch, (SkinImage) c[0], (String) c[1], (Color) c[2], null, null, true) + 8;
            }
            int cx = w - total + 8;
            for (final Object[] c : chips) {
                cx += chip(g, cx, 4, ch, (SkinImage) c[0], (String) c[1], (Color) c[2],
                        new Color(10, 13, 18, 220), ModernTheme.LINE_STRONG, false) + 8;
            }
            // world under the currencies
            final String world = quest.getWorld() == null ? Localizer.getInstance().getMessage("lblNone") : quest.getWorld().getName();
            g.setFont(regular(12.5f));
            fm = g.getFontMetrics();
            final String wt = "World: " + world;
            final int wtw = fm.stringWidth(wt);
            FSkin.drawImage(g, FSkin.getImage(FSkinProp.ICO_QUEST_MAP), w - wtw - 22, 48, 16, 16);
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(wt, w - wtw, 61);

            // hints: current deck, next challenge
            if (!hints) { g.dispose(); return; }
            final Deck deck = QuestUtil.getCurrentDeck();
            final int hy = 92, hh = 30;
            int hx = 0;
            if (deck == null) {
                final int dw = chip(g, hx, hy, hh, FSkin.getImage(FSkinProp.ICO_QUEST_NOTES),
                        "No deck selected – build one in Quest Decks", new Color(0xFFB4AE),
                        new Color(60, 18, 18, 200), new Color(0xE5534B), false);
                deckChip = new Rectangle(hx, hy, dw, hh);
                hx += dw + 10;
            } else {
                final String txt = "Deck: " + deck.getName();
                final int dw = chip(g, hx, hy, hh, FSkin.getImage(FSkinProp.ICO_QUEST_NOTES), txt + "        ",
                        ModernTheme.TEXT, new Color(10, 13, 18, 200), ModernTheme.LINE_STRONG, false);
                g.setFont(bold(13f));
                paintPips(g, deckColors(deck), hx + dw - 12 - 52 + 26, hy + 8, 14);
                deckChip = new Rectangle(hx, hy, dw, hh);
                hx += dw + 10;
            }
            final int next = QuestUtil.nextChallengeInWins();
            final String nt = next <= 0 ? "A new challenge is available" : "New challenge in " + next + (next == 1 ? " win" : " wins");
            chip(g, hx, hy, hh, FSkin.getImage(FSkinProp.ICO_QUEST_GEAR), nt, next <= 0 ? ModernTheme.ACCENT_HI : ModernTheme.TEXT_DIM,
                    new Color(10, 13, 18, 160), next <= 0 ? ModernTheme.ACCENT_LO : ModernTheme.LINE, false);
            g.dispose();
        }
    }

    // ------------------------------------------------------------------ event tile

    interface TileGroup {
        void select(EventTile t);
        void activate(EventTile t);
    }

    /** An opponent or challenge as a tall card: deck art, difficulty, colours, description and rewards. */
    static final class EventTile extends JComponent {
        private static final long serialVersionUID = 1L;
        static final int LIFT = 8;
        int W = 218, H = 330;
        final QuestEvent event;
        private final TileGroup group;
        private boolean selected;
        private float hoverT, selT;

        EventTile(final QuestEvent event, final TileGroup group) {
            this.event = event;
            this.group = group;
            setOpaque(false);
            setFocusable(true);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { animateHover(1f); }
                @Override public void mouseExited(final MouseEvent e) { animateHover(0f); }
                @Override
                public void mousePressed(final MouseEvent e) {
                    if (!SwingUtilities.isLeftMouseButton(e)) { return; }
                    requestFocusInWindow();
                    group.select(EventTile.this);
                    if (e.getClickCount() == 2) { group.activate(EventTile.this); }
                }
            });
            addKeyListener(new java.awt.event.KeyAdapter() {
                @Override
                public void keyPressed(final java.awt.event.KeyEvent e) {
                    if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER) { group.activate(EventTile.this); }
                }
            });
        }

        private void animateHover(final float to) {
            final float from = hoverT;
            ModernFx.animate(150, t -> { hoverT = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t)); repaint(); }, null);
        }

        void setSelected(final boolean b) {
            if (selected == b) { return; }
            selected = b;
            final float from = selT, to = b ? 1f : 0f;
            ModernFx.animate(200, t -> { selT = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t)); repaint(); }, null);
        }

        boolean isSelectedTile() { return selected; }

        @Override
        public Dimension getPreferredSize() { return new Dimension(W + 16, H + LIFT + 12); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final int x = 8, w = W, h = H;
            final int y = LIFT + 2 - Math.round(LIFT * Math.max(hoverT, selT * 0.6f));
            final float r = 16;
            final boolean random = event.getIsRandomMatch() || event.getFullTitle().startsWith("Random Opponent");
            final boolean challenge = event instanceof QuestEventChallenge;
            final Color diff = random ? WILD : difficultyColor(event.getDifficulty());

            // glow and shadow
            if (selT > 0.01f) {
                for (int i = 6; i >= 1; i--) {
                    g.setColor(ModernTheme.alpha(ModernTheme.ACCENT, Math.round(selT * (14 + (6 - i) * 9))));
                    g.fill(new RoundRectangle2D.Float(x - i * 1.5f, y - i * 1.5f, w + i * 3, h + i * 3, r + i * 3, r + i * 3));
                }
            }
            for (int i = 3; i >= 1; i--) {
                g.setColor(new Color(0, 0, 0, 30 + Math.round(20 * hoverT)));
                g.fill(new RoundRectangle2D.Float(x - i, y + 4 + i * 2, w + i * 2, h, r, r));
            }
            final RoundRectangle2D body = new RoundRectangle2D.Float(x, y, w, h, r, r);
            g.setPaint(new GradientPaint(0, y, new Color(0x1E2733), 0, y + h, new Color(0x121820)));
            g.fill(body);

            // art
            final int artH = Math.round(H * 0.56f);
            final Shape oldClip = g.getClip();
            g.clip(body);
            g.clipRect(x, y, w, artH);
            final PaperCard sig = random ? null : signatureCard(event.getEventDeck());
            final float sc = forge.gui.GuiBase.getInterface().getScreenScale();
            final BufferedImage img = art(sig, Math.round(w * sc), Math.round(artH * sc), this);
            if (img != null) {
                g.drawImage(img, x, y, w, artH, null);
            } else {
                g.setPaint(new GradientPaint(x, y, ModernTheme.mix(diff, ModernTheme.SURFACE_2, 0.6), x + w, y + artH, ModernTheme.mix(diff, ModernTheme.BG, 0.85)));
                g.fillRect(x, y, w, artH);
                g.setFont(bold(72f));
                final FontMetrics qfm = g.getFontMetrics();
                g.setColor(new Color(255, 255, 255, 60));
                final String q = random ? "?" : (event.getTitle().isEmpty() ? "?" : event.getTitle().substring(0, 1));
                g.drawString(q, x + (w - qfm.stringWidth(q)) / 2, y + artH / 2 + qfm.getAscent() / 2 - 8);
            }
            // fade the art into the body
            g.setPaint(new GradientPaint(0, y + artH - 70, new Color(0x1E2733, true), 0, y + artH, new Color(0x1E2733)));
            g.fillRect(x, y + artH - 70, w, 71);
            g.setClip(oldClip);

            // difficulty badge and kind
            final String badge = random ? "Random" : difficultyLabel(event.getDifficulty());
            int bx = x + 12;
            bx += chip(g, bx, y + 12, 26, null, badge, Color.WHITE, ModernTheme.alpha(diff, 225), ModernTheme.alpha(Color.WHITE, 60), false) + 6;
            if (challenge) {
                chip(g, bx, y + 12, 26, null, "Challenge", ModernTheme.ON_ACCENT, ModernTheme.ACCENT, ModernTheme.ACCENT_HI, false);
            }

            // name and colours
            int ty = y + artH + 4;
            g.setFont(bold(17f));
            FontMetrics fm = g.getFontMetrics();
            final String name = random ? "Random Opponent" : event.getTitle();
            for (final String line : wrap(name, fm, w - 28, 2)) {
                g.setColor(ModernTheme.TEXT);
                g.drawString(line, x + 14, ty + fm.getAscent());
                ty += fm.getHeight() - 2;
            }
            if (!random) {
                paintPips(g, deckColors(event.getEventDeck()), x + 14, ty + 4, 16);
                ty += 24;
            } else {
                ty += 6;
            }
            // description
            g.setFont(regular(12.5f));
            fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT_DIM);
            final int footer = challenge ? 40 : 10;
            final int maxLines = Math.max(1, (y + h - footer - ty - 6) / fm.getHeight());
            for (final String line : wrap(event.getDescription(), fm, w - 28, maxLines)) {
                g.drawString(line, x + 14, ty + fm.getAscent());
                ty += fm.getHeight();
            }
            // rewards for challenges
            if (challenge) {
                final QuestEventChallenge c = (QuestEventChallenge) event;
                int rx = x + 12;
                final int ry = y + h - 38;
                g.setColor(ModernTheme.LINE);
                g.drawLine(x + 12, ry - 8, x + w - 12, ry - 8);
                rx += chip(g, rx, ry, 26, FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), String.valueOf(c.getCreditsReward()),
                        ModernTheme.ACCENT_HI, new Color(10, 13, 18, 200), ModernTheme.LINE_STRONG, false) + 6;
                final List<InventoryItem> rewards = c.getCardRewardList();
                if (rewards != null && !rewards.isEmpty()) {
                    rx += chip(g, rx, ry, 26, FSkin.getImage(FSkinProp.ICO_QUEST_BOX), "+" + rewards.size() + (rewards.size() == 1 ? " card" : " cards"),
                            ModernTheme.TEXT, new Color(10, 13, 18, 200), ModernTheme.LINE_STRONG, false) + 6;
                }
                if (c.getAILife() != 20 && rx < x + w - 70) {
                    chip(g, rx, ry, 26, FSkin.getImage(FSkinProp.ICO_QUEST_LIFE), String.valueOf(c.getAILife()),
                            ModernTheme.TEXT_DIM, new Color(10, 13, 18, 200), ModernTheme.LINE, false);
                }
            }

            // frame
            g.setStroke(new BasicStroke(selT > 0.5f ? 2f : 1.2f));
            g.setColor(selT > 0.01f ? ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.ACCENT, selT)
                    : ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.TEXT_DIM, hoverT));
            g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, r, r));
            if (isFocusOwner()) {
                g.setColor(ModernTheme.alpha(ModernTheme.BLUE, 160));
                g.draw(new RoundRectangle2D.Float(x - 3, y - 3, w + 6, h + 6, r + 6, r + 6));
            }
            g.dispose();
        }
    }

    // ------------------------------------------------------------------ navigation tile

    /** A wide button with a big icon, a title and a short explanation. */
    static final class NavTile extends JComponent {
        private static final long serialVersionUID = 1L;
        private final SkinImage icon;
        private final String title, subtitle;
        private float hoverT;

        NavTile(final SkinImage icon, final String title, final String subtitle, final Runnable action) {
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
            setOpaque(false);
            setToolTipText(title);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { animate(1f); }
                @Override public void mouseExited(final MouseEvent e) { animate(0f); }
                @Override
                public void mouseClicked(final MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && action != null) { action.run(); }
                }
            });
        }

        private void animate(final float to) {
            final float from = hoverT;
            ModernFx.animate(140, t -> { hoverT = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t)); repaint(); }, null);
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(250, 70); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final int w = getWidth(), h = getHeight();
            final RoundRectangle2D rr = new RoundRectangle2D.Float(1, 1, w - 2, h - 2, 14, 14);
            g.setPaint(new GradientPaint(0, 0, ModernTheme.mix(new Color(0x1E2733), new Color(0x2A3646), hoverT), 0, h, new Color(0x141A22)));
            g.fill(rr);
            g.setColor(ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.ACCENT, hoverT));
            g.setStroke(new BasicStroke(1.2f));
            g.draw(rr);
            final int is = h - 22;
            g.setColor(new Color(0, 0, 0, 80));
            g.fill(new Ellipse2D.Float(12, 11, is, is));
            FSkin.drawImage(g, icon, 14, 13, is - 4, is - 4);
            final int tx = 14 + is + 12;
            g.setFont(bold(15f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(ellipsize(title, fm, w - tx - 10), tx, h / 2 - 2);
            g.setFont(regular(12f));
            fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(ellipsize(subtitle, fm, w - tx - 10), tx, h / 2 + 15);
            g.dispose();
        }
    }

    /** Rounded translucent panel with a small heading, for match options. */
    static final class Card extends JPanel {
        private static final long serialVersionUID = 1L;
        private final String heading;

        Card(final String heading) {
            this.heading = heading;
            setOpaque(false);
            setBorder(javax.swing.BorderFactory.createEmptyBorder(38, 14, 14, 14));
        }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final RoundRectangle2D rr = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, 14, 14);
            g.setColor(new Color(0x151B24));
            g.fill(rr);
            g.setColor(ModernTheme.LINE);
            g.draw(rr);
            g.setFont(bold(13f));
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(heading, 14, 25);
            g.dispose();
        }
    }

    // ------------------------------------------------------------------ wrapping grid

    /** A FlowLayout that wraps rows and reports the height it needs, so it works inside a scroll pane. */
    public static final class WrapLayout extends FlowLayout {
        private static final long serialVersionUID = 1L;
        public WrapLayout(final int hgap, final int vgap) { super(FlowLayout.LEFT, hgap, vgap); }

        @Override public Dimension preferredLayoutSize(final Container target) { return size(target); }
        @Override public Dimension minimumLayoutSize(final Container target) { return size(target); }

        private Dimension size(final Container target) {
            synchronized (target.getTreeLock()) {
                int width = target.getParent() == null ? target.getWidth() : target.getParent().getWidth();
                if (width <= 0) { width = Integer.MAX_VALUE; }
                final Insets in = target.getInsets();
                final int maxW = width - in.left - in.right - getHgap() * 2;
                int rowW = 0, rowH = 0, total = in.top + in.bottom + getVgap();
                int widest = 0;
                for (final Component c : target.getComponents()) {
                    if (!c.isVisible()) { continue; }
                    final Dimension d = c.getPreferredSize();
                    if (rowW + d.width > maxW && rowW > 0) {
                        total += rowH + getVgap();
                        widest = Math.max(widest, rowW);
                        rowW = 0; rowH = 0;
                    }
                    rowW += d.width + getHgap();
                    rowH = Math.max(rowH, d.height);
                }
                total += rowH + getVgap();
                widest = Math.max(widest, rowW);
                return new Dimension(Math.min(widest + in.left + in.right, width), total);
            }
        }
    }

    // ------------------------------------------------------------------ hub layout

    /** Lays out a quest hub page: top bar, tiles, a right column of navigation and options, and the Play button. */
    static void populateHub(final JComponent display, final TopBar top, final JComponent tiles, final JComponent rightColumn, final JComponent start) {
        display.removeAll();
        display.setLayout(new net.miginfocom.swing.MigLayout("insets 22 28 20 28, gap 0", "[grow,fill]24[270!]", "[]14[grow,fill]12[]"));
        display.add(top, "span 2, growx, h 128!, wrap");
        display.add(tiles, "grow");
        display.add(rightColumn, "grow, wrap");
        display.add(start, "skip 1, w 270!, h 56!");
    }

    static JComponent column(final JComponent... parts) {
        final JPanel p = new JPanel(new net.miginfocom.swing.MigLayout("insets 0, gap 0, wrap 1, hidemode 3", "[grow,fill]", ""));
        p.setOpaque(false);
        for (final JComponent c : parts) {
            if (c instanceof Card) {
                p.add(c, "gaptop 8");
            } else {
                p.add(c, "h 70!, gapbottom 10");
            }
        }
        return p;
    }

    /** Shown in place of tiles when there is nothing to pick yet. */
    static final class EmptyState extends JComponent {
        private static final long serialVersionUID = 1L;
        private final String text;
        EmptyState(final String text) { this.text = text; setOpaque(false); }
        @Override public Dimension getPreferredSize() { return new Dimension(560, 200); }
        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final int w = getWidth() - 16, h = getHeight() - 16;
            final RoundRectangle2D rr = new RoundRectangle2D.Float(8, 8, w, h, 16, 16);
            g.setColor(new Color(0x151B24));
            g.fill(rr);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {6f, 6f}, 0f));
            g.setColor(ModernTheme.LINE_STRONG);
            g.draw(rr);
            FSkin.drawImage(g, FSkin.getImage(FSkinProp.ICO_QUEST_BIG_SHIELD), 8 + w / 2 - 32, 34, 64, 64);
            g.setFont(bold(16f));
            final FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT_DIM);
            int ty = 130;
            for (final String line : wrap(text, fm, w - 60, 2)) {
                g.drawString(line, 8 + (w - fm.stringWidth(line)) / 2, ty);
                ty += fm.getHeight();
            }
            g.dispose();
        }
    }

    /** One quest hub page (duels or challenges): owns the top bar, the tile grid and the right column. */
    static final class Hub implements TileGroup {
        final TopBar top;
        private final JPanel grid = new JPanel(new WrapLayout(12, 10));
        private final forge.toolbox.FScrollPane scroller = new forge.toolbox.FScrollPane(grid, false);
        private final List<EventTile> tiles = new ArrayList<>();
        private final JPanel empty = new JPanel();
        private JComponent right;
        private Runnable onActivate;
        NavTile unlockTile;
        java.util.function.Supplier<String> emptyText;

        Hub(final String title) {
            top = new TopBar(title);
            grid.setOpaque(false);
            scroller.setOpaque(false);
            scroller.getViewport().setOpaque(false);
            scroller.setBorder((javax.swing.border.Border) null);
            scroller.getVerticalScrollBar().setUnitIncrement(24);
            scroller.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(final java.awt.event.ComponentEvent e) { sizeTiles(); }
            });
            scroller.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroller.setVerticalScrollBarPolicy(javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        }

        /** Builds the right column once: navigation tiles from the view's buttons, then an options card. */
        void buildRight(final forge.toolbox.FLabel travel, final forge.toolbox.FLabel shop, final forge.toolbox.FLabel bazaar,
                final forge.toolbox.FLabel unlock, final Card options) {
            final NavTile tTravel = new NavTile(FSkin.getImage(FSkinProp.ICO_QUEST_BIG_MAP), travel.getText(), "Visit another world", () -> run(travel));
            final NavTile tShop = new NavTile(FSkin.getImage(FSkinProp.ICO_QUEST_BIG_BOOK), shop.getText(), "Boosters, decks and singles", () -> run(shop));
            final NavTile tBazaar = new NavTile(FSkin.getImage(FSkinProp.ICO_QUEST_BIG_BAG), bazaar.getText(), "Pets, charms and treasures", () -> run(bazaar));
            unlockTile = new NavTile(FSkin.getImage(FSkinProp.ICO_QUEST_BIG_COIN), unlock.getText(), "Spend a token on a new set", () -> run(unlock));
            right = column(tShop, tBazaar, tTravel, unlockTile, options);
        }

        private static void run(final forge.toolbox.FLabel l) {
            final Runnable r = l.getCommand();
            if (r != null) { r.run(); }
        }

        void populate(final JComponent display, final JComponent start) {
            populateHub(display, top, scroller, right, start);
            display.revalidate();
            display.repaint();
        }

        void setEvents(final List<? extends QuestEvent> events, final Runnable activate) {
            onActivate = activate;
            grid.removeAll();
            tiles.clear();
            for (final QuestEvent e : events) {
                final EventTile t = new EventTile(e, this);
                tiles.add(t);
                grid.add(t);
            }
            if (!tiles.isEmpty()) {
                sizeTiles();
                select(tiles.get(0));
            } else if (emptyText != null) {
                grid.add(new EmptyState(emptyText.get()));
            }
            grid.revalidate();
            grid.repaint();
            top.repaint();
        }

        /** Tiles grow to fill a row: up to four across, 180 to 290 px wide, 3:2 tall, no taller than the view. */
        private void sizeTiles() {
            final int avail = scroller.getViewport().getWidth() - 40;
            if (avail <= 0 || tiles.isEmpty()) { return; }
            final int perRow = Math.max(1, Math.min(Math.min(4, tiles.size()), avail / (180 + 28)));
            int tw = Math.max(180, Math.min(290, avail / perRow - 28));
            int th = Math.round(tw * 1.5f);
            final int vh = scroller.getViewport().getHeight() - 36;
            if (vh > 200 && th > vh) {
                th = Math.max(270, vh);
                tw = Math.max(180, Math.round(th / 1.5f));
            }
            boolean changed = false;
            for (final EventTile t : tiles) {
                if (t.W != tw) { t.W = tw; t.H = th; changed = true; }
            }
            if (changed) { grid.revalidate(); grid.repaint(); }
        }

        void refresh(final boolean unlockVisible) {
            if (unlockTile != null) { unlockTile.setVisible(unlockVisible); }
            if (right != null) {
                // the options card shows only when one of its controls is visible
                for (final Component c : right.getComponents()) {
                    if (c instanceof Card card) {
                        boolean any = false;
                        for (final Component o : card.getComponents()) { any |= o.isVisible(); }
                        card.setVisible(any);
                    }
                }
                right.revalidate();
                right.repaint();
            }
            top.repaint();
        }

        @Override
        public void select(final EventTile t) {
            for (final EventTile o : tiles) { o.setSelected(o == t); }
            QuestUtil.setEvent(t.event);
        }

        @Override
        public void activate(final EventTile t) {
            select(t);
            if (onActivate != null) { onActivate.run(); }
        }
    }

    /** A big selectable choice (difficulty and the like): icon, title, a few fact lines. */
    static final class ChoiceTile extends JComponent {
        private static final long serialVersionUID = 1L;
        private final SkinImage icon;
        private final String title;
        private final String[] lines;
        private final Color tint;
        private boolean selected;
        private float hoverT, selT;

        ChoiceTile(final SkinImage icon, final String title, final String[] lines, final Color tint, final Runnable onSelect) {
            this.icon = icon;
            this.title = title;
            this.lines = lines;
            this.tint = tint;
            setOpaque(false);
            setToolTipText(title);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { anim(true, 1f); }
                @Override public void mouseExited(final MouseEvent e) { anim(true, 0f); }
                @Override public void mousePressed(final MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e)) { onSelect.run(); } }
            });
        }

        private void anim(final boolean hover, final float to) {
            final float from = hover ? hoverT : selT;
            ModernFx.animate(170, t -> {
                final float v = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t));
                if (hover) { hoverT = v; } else { selT = v; }
                repaint();
            }, null);
        }

        void setSelected(final boolean b) {
            if (b == selected) { return; }
            selected = b;
            anim(false, b ? 1f : 0f);
        }

        @Override public Dimension getPreferredSize() { return new Dimension(220, 190); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final int w = getWidth() - 12, h = getHeight() - 12, x = 6;
            final int y = 6 - Math.round(4 * hoverT);
            final float r = 16;
            if (selT > 0.01f) {
                for (int i = 5; i >= 1; i--) {
                    g.setColor(ModernTheme.alpha(ModernTheme.ACCENT, Math.round(selT * (14 + (5 - i) * 10))));
                    g.fill(new RoundRectangle2D.Float(x - i, y - i, w + i * 2, h + i * 2, r + i * 2, r + i * 2));
                }
            }
            final RoundRectangle2D rr = new RoundRectangle2D.Float(x, y, w, h, r, r);
            g.setPaint(new GradientPaint(0, y, ModernTheme.mix(new Color(0x1E2733), tint, 0.18), 0, y + h, new Color(0x121820)));
            g.fill(rr);
            g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(x + 46, y + 46), 70f, new float[] {0f, 1f},
                    new Color[] {ModernTheme.alpha(tint, 70), new Color(0, 0, 0, 0)}));
            g.fill(rr);
            FSkin.drawImage(g, icon, x + 16, y + 14, 60, 60);
            g.setFont(bold(19f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(title, x + 16, y + 100);
            g.setFont(regular(12.5f));
            fm = g.getFontMetrics();
            int ty = y + 122;
            for (final String l : lines) {
                g.setColor(ModernTheme.TEXT_DIM);
                g.drawString(ellipsize(l, fm, w - 32), x + 16, ty);
                ty += fm.getHeight();
            }
            g.setStroke(new BasicStroke(selT > 0.5f ? 2f : 1.2f));
            g.setColor(selT > 0.01f ? ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.ACCENT, selT)
                    : ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.TEXT_DIM, hoverT));
            g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, r, r));
            g.dispose();
        }
    }

    /** Big gold call-to-action that runs an FLabel's command (the classic screens wire FLabels). */
    static forge.toolbox.FButton primaryFor(final forge.toolbox.FLabel source) {
        final forge.toolbox.FButton b = new forge.toolbox.FButton(source.getText());
        b.setPrimary(true);
        b.setAttention(true);
        b.setFont(bold(18f));
        b.addActionListener(e -> {
            final Runnable r = source.getCommand();
            if (r != null) { r.run(); }
        });
        return b;
    }

    private static final Map<String, PaperCard> SET_ART = new HashMap<>();

    /** A striking rare from a set, picked the same way every time, to stand for its booster. */
    public static PaperCard setArtCard(final String setCode) {
        if (setCode == null) { return null; }
        return SET_ART.computeIfAbsent(setCode, code -> {
            final List<PaperCard> pool = forge.StaticData.instance().getCommonCards().getAllCards(pc ->
                    code.equalsIgnoreCase(pc.getEdition()) && pc.getRules() != null && pc.getRules().getType().isCreature()
                    && (pc.getRarity() == CardRarity.MythicRare || pc.getRarity() == CardRarity.Rare));
            if (pool.isEmpty()) { return null; }
            pool.sort(java.util.Comparator.comparing(PaperCard::getName));
            return pool.get(Math.floorMod(code.hashCode(), pool.size()));
        });
    }

    /** A booster draft event as a tile: set art, title, boosters and the entry fee. */
    static final class DraftTile extends JComponent {
        private static final long serialVersionUID = 1L;
        final forge.gamemodes.quest.QuestEventDraft draft;
        private boolean selected;
        private float hoverT, selT;
        private final Runnable onSelect, onActivate;

        DraftTile(final forge.gamemodes.quest.QuestEventDraft draft, final Runnable onSelect, final Runnable onActivate) {
            this.draft = draft;
            this.onSelect = onSelect;
            this.onActivate = onActivate;
            setOpaque(false);
            setToolTipText(draft.getTitle());
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { anim(true, 1f); }
                @Override public void mouseExited(final MouseEvent e) { anim(true, 0f); }
                @Override
                public void mousePressed(final MouseEvent e) {
                    if (!SwingUtilities.isLeftMouseButton(e)) { return; }
                    DraftTile.this.onSelect.run();
                    if (e.getClickCount() == 2) { DraftTile.this.onActivate.run(); }
                }
            });
        }

        private void anim(final boolean hover, final float to) {
            final float from = hover ? hoverT : selT;
            ModernFx.animate(170, t -> {
                final float v = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t));
                if (hover) { hoverT = v; } else { selT = v; }
                repaint();
            }, null);
        }

        void setSelected(final boolean b) {
            if (b == selected) { return; }
            selected = b;
            anim(false, b ? 1f : 0f);
        }

        @Override public Dimension getPreferredSize() { return new Dimension(380, 300); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = smooth(g0);
            final int x = 8, w = getWidth() - 16, h = getHeight() - 20;
            final int y = 10 - Math.round(8 * Math.max(hoverT, selT * 0.6f));
            final float r = 16;
            if (selT > 0.01f) {
                for (int i = 6; i >= 1; i--) {
                    g.setColor(ModernTheme.alpha(ModernTheme.ACCENT, Math.round(selT * (14 + (6 - i) * 9))));
                    g.fill(new RoundRectangle2D.Float(x - i * 1.5f, y - i * 1.5f, w + i * 3, h + i * 3, r + i * 3, r + i * 3));
                }
            }
            final RoundRectangle2D body = new RoundRectangle2D.Float(x, y, w, h, r, r);
            g.setPaint(new GradientPaint(0, y, new Color(0x1E2733), 0, y + h, new Color(0x121820)));
            g.fill(body);
            final int artH = Math.round(h * 0.58f);
            final Shape clip = g.getClip();
            g.clip(body);
            g.clipRect(x, y, w, artH);
            final String[] sets = draft.getBoosterConfiguration();
            final PaperCard pc = setArtCard(sets == null || sets.length == 0 ? null : sets[0]);
            final float sc = forge.gui.GuiBase.getInterface().getScreenScale();
            final BufferedImage img = art(pc, Math.round(w * sc), Math.round(artH * sc), this);
            if (img != null) {
                g.drawImage(img, x, y, w, artH, null);
            } else {
                g.setPaint(new GradientPaint(x, y, new Color(0x2B3A52), x + w, y + artH, new Color(0x121820)));
                g.fillRect(x, y, w, artH);
            }
            g.setPaint(new GradientPaint(0, y + artH - 60, new Color(0x1E2733, true), 0, y + artH, new Color(0x1E2733)));
            g.fillRect(x, y + artH - 60, w, 61);
            g.setClip(clip);
            chip(g, x + 12, y + 12, 26, null, "Booster draft", Color.WHITE, ModernTheme.alpha(MEDIUM, 225), ModernTheme.alpha(Color.WHITE, 60), false);
            int ty = y + artH + 2;
            g.setFont(bold(19f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(ellipsize(draft.getTitle(), fm, w - 28), x + 14, ty + fm.getAscent());
            ty += fm.getHeight() + 2;
            g.setFont(regular(12.5f));
            fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT_DIM);
            for (final String line : wrap(draft.getBoosterList(), fm, w - 28, 2)) {
                g.drawString(line, x + 14, ty + fm.getAscent());
                ty += fm.getHeight();
            }
            final boolean afford = FModel.getQuest().getAssets().getCredits() >= draft.getEntryFee();
            chip(g, x + 12, y + h - 40, 28, FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK),
                    QuestUtil.formatCredits(draft.getEntryFee()) + " entry",
                    afford ? ModernTheme.ACCENT_HI : new Color(0xFFB4AE), new Color(10, 13, 18, 200),
                    afford ? ModernTheme.LINE_STRONG : new Color(0xE5534B), false);
            g.setStroke(new BasicStroke(selT > 0.5f ? 2f : 1.2f));
            g.setColor(selT > 0.01f ? ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.ACCENT, selT)
                    : ModernTheme.mix(ModernTheme.LINE_STRONG, ModernTheme.TEXT_DIM, hoverT));
            g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, r, r));
            g.dispose();
        }
    }
}
