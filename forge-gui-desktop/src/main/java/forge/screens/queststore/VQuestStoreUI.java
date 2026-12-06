package forge.screens.queststore;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;

import forge.ImageCache;
import forge.Singletons;
import forge.card.CardEdition;
import forge.card.CardRarity;
import forge.gamemodes.quest.QuestController;
import forge.gamemodes.quest.QuestSpellShop;
import forge.gamemodes.quest.QuestUtil;
import forge.gui.framework.FScreen;
import forge.gui.framework.IVTopLevelUI;
import forge.item.BoosterBox;
import forge.item.BoosterPack;
import forge.item.FatPack;
import forge.item.InventoryItem;
import forge.item.PaperCard;
import forge.item.PreconDeck;
import forge.item.SealedProduct;
import forge.item.TournamentPack;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.screens.home.quest.ModernQuestUi;
import forge.toolbox.FPanel;
import forge.toolbox.FScrollPane;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinImage;
import forge.toolbox.ModernFx;
import forge.toolbox.ModernTheme;
import forge.util.ItemPool;
import forge.view.FView;
import net.miginfocom.swing.MigLayout;

/**
 * Modern UI spell shop, laid out like a digital card game store: categories on the left, the
 * stock as product tiles (packs, boxes, deck boxes, single cards) with gold price buttons.
 * Buying goes through {@link QuestSpellShop#buy}, so prices, confirmations and opening packs
 * behave exactly as in the classic shop, which stays one click away for selling.
 */
public enum VQuestStoreUI implements IVTopLevelUI {
    SINGLETON_INSTANCE;

    enum Category {
        PACKS("Packs", "Boosters, opened right after you buy them", FSkinProp.ICO_QUEST_BOOK),
        BOXES("Boxes and bundles", "Many packs at once, plus extras", FSkinProp.ICO_QUEST_BOX),
        DECKS("Decks", "Ready-to-play preconstructed decks", FSkinProp.ICO_QUEST_NOTES),
        SINGLES("Singles", "Individual cards from the shop's opened stock", FSkinProp.ICO_QUEST_GEAR);

        final String title, subtitle;
        final FSkinProp icon;

        Category(final String title, final String subtitle, final FSkinProp icon) {
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
        }

        static Category of(final InventoryItem item) {
            if (item instanceof PaperCard) { return SINGLES; }
            if (item instanceof PreconDeck) { return DECKS; }
            if (item instanceof BoosterPack || item instanceof TournamentPack) { return PACKS; }
            return BOXES;
        }
    }

    private JPanel root;
    private final JPanel rail = new JPanel(new MigLayout("insets 24 20 20 12, gap 0, wrap 1", "[grow,fill]"));
    private final JPanel grid = new JPanel(new ModernQuestUi.WrapLayout(14, 12));
    private final FScrollPane scroller = new FScrollPane(grid, false);
    private final Header header = new Header();
    private final List<RailItem> railItems = new ArrayList<>();
    private Category current = Category.PACKS;

    // ------------------------------------------------------------------ IVTopLevelUI

    @Override
    public void instantiate() {
        root = new JPanel(new MigLayout("insets 0, gap 0", "[290!][grow,fill]", "[grow,fill]"));
        root.setOpaque(false);
        rail.setOpaque(false);
        grid.setOpaque(false);
        scroller.setOpaque(false);
        scroller.getViewport().setOpaque(false);
        scroller.setBorder((Border) null);
        scroller.getVerticalScrollBar().setUnitIncrement(28);
        scroller.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        final JPanel main = new JPanel(new MigLayout("insets 24 20 16 28, gap 0, wrap 1", "[grow,fill]", "[]14[grow,fill]"));
        main.setOpaque(false);
        main.add(header, "h 74!");
        main.add(scroller, "grow");
        root.add(rail, "grow");
        root.add(main, "grow, push");
    }

    @Override
    public void populate() {
        if (root == null) { instantiate(); }
        final FPanel pnl = FView.SINGLETON_INSTANCE.getPnlInsets();
        pnl.removeAll(); // the shared content panel may still hold the previous screen (e.g. the Bazaar)
        pnl.setBorder((Border) null);
        pnl.setLayout(new MigLayout("insets 0, gap 0", "[grow,fill]", "[grow,fill]"));
        pnl.setBackgroundTexture(FSkin.getIcon(FSkinProp.BG_TEXTURE));
        pnl.add(root, "grow, push");
    }

    @Override
    public boolean onSwitching(final FScreen fromScreen, final FScreen toScreen) {
        return true;
    }

    @Override
    public boolean onClosing(final FScreen screen) {
        FModel.getQuest().save();
        return true;
    }

    // ------------------------------------------------------------------ content

    private ItemPool<InventoryItem> stock() {
        final ItemPool<InventoryItem> shop = FModel.getQuest().getCards().getShopList();
        return shop == null ? new ItemPool<>(InventoryItem.class) : shop;
    }

    /** Rebuilds the rail counts and the grid for the current category. */
    void refresh() {
        final ItemPool<InventoryItem> stock = stock();
        final int[] counts = new int[Category.values().length];
        for (final Entry<InventoryItem, Integer> e : stock) {
            counts[Category.of(e.getKey()).ordinal()] += e.getValue();
        }
        rail.removeAll();
        railItems.clear();
        final forge.toolbox.FLabel head = new forge.toolbox.FLabel.Builder().text("Store").fontAlign(javax.swing.SwingConstants.LEFT).build();
        head.setFont(ModernTheme.boldFont().deriveFont(30f));
        final forge.toolbox.FLabel sub = new forge.toolbox.FLabel.Builder().text("The spell shop").fontAlign(javax.swing.SwingConstants.LEFT).build();
        sub.setForeground(ModernTheme.TEXT_DIM);
        rail.add(head, "h 42!");
        rail.add(sub, "h 20!, gapbottom 22");
        for (final Category c : Category.values()) {
            final RailItem ri = new RailItem(FSkin.getImage(c.icon), c.title, counts[c.ordinal()] + "", () -> show(c));
            ri.selected = c == current;
            railItems.add(ri);
            rail.add(ri, "h 56!, gapbottom 8");
        }
        final RailItem sell = new RailItem(FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), "Sell cards", "", VQuestStoreUI::openClassicShop);
        rail.add(sell, "h 56!, gaptop 22");
        rail.revalidate();
        rail.repaint();

        grid.removeAll();
        final List<Entry<InventoryItem, Integer>> items = new ArrayList<>();
        for (final Entry<InventoryItem, Integer> e : stock) {
            if (Category.of(e.getKey()) == current) { items.add(e); }
        }
        items.sort(current == Category.SINGLES
                ? Comparator.<Entry<InventoryItem, Integer>>comparingInt(e -> -rarityRank(e.getKey())).thenComparing(e -> e.getKey().getName())
                : Comparator.<Entry<InventoryItem, Integer>>comparingInt(e -> -QuestSpellShop.getCardValue(e.getKey())).thenComparing(e -> e.getKey().getName()));
        for (final Entry<InventoryItem, Integer> e : items) {
            grid.add(new StoreTile(e.getKey(), e.getValue()));
        }
        if (items.isEmpty()) {
            grid.add(new EmptyNote("Nothing in this aisle right now. The shop restocks as you win duels."));
        }
        header.repaint();
        grid.revalidate();
        grid.repaint();
        SwingUtilities.invokeLater(() -> scroller.getVerticalScrollBar().setValue(0));
    }

    private static int rarityRank(final InventoryItem item) {
        if (!(item instanceof PaperCard pc)) { return 0; }
        final CardRarity r = pc.getRarity();
        return r == CardRarity.MythicRare ? 4 : r == CardRarity.Rare ? 3 : r == CardRarity.Uncommon ? 2 : 1;
    }

    private void show(final Category c) {
        current = c;
        refresh();
    }

    private void buy(final InventoryItem item) {
        final ItemPool<InventoryItem> one = new ItemPool<>(InventoryItem.class);
        one.add(item, 1);
        final PoolItemManager shop = new PoolItemManager();
        shop.setPool(stock(), false);
        final PoolItemManager inventory = new PoolItemManager();
        QuestSpellShop.buy(one, shop, inventory, true);
        FModel.getQuest().save();
        refresh();
    }

    /** The classic shop with both tables, for selling cards (and buying from a table if preferred). */
    static void openClassicShop() {
        FScreen.QUEST_CARD_SHOP.setTabCaption("Sell cards");
        Singletons.getControl().setCurrentScreen(FScreen.QUEST_CARD_SHOP);
        forge.screens.deckeditor.CDeckEditorUI.SINGLETON_INSTANCE.setEditorController(
                new forge.screens.deckeditor.controllers.CEditorQuestCardShop(FModel.getQuest(),
                        forge.screens.deckeditor.CDeckEditorUI.SINGLETON_INSTANCE.getCDetailPicture()));
    }

    // ------------------------------------------------------------------ header

    private final class Header extends JComponent {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(final Graphics g0) {
            final QuestController q = FModel.getQuest();
            if (q.getAssets() == null) { return; }
            final Graphics2D g = ModernQuestUi.smooth(g0);
            g.setFont(ModernQuestUi.bold(30f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(current.title, 0, fm.getAscent());
            g.setFont(ModernQuestUi.regular(14f));
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(current.subtitle, 2, 60);
            final String credits = QuestUtil.formatCredits(q.getAssets().getCredits());
            final int w = ModernQuestUi.chip(g, 0, 0, 38, FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), credits, ModernTheme.ACCENT_HI, null, null, true);
            ModernQuestUi.chip(g, getWidth() - w, 2, 38, FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), credits, ModernTheme.ACCENT_HI,
                    new Color(10, 13, 18, 220), ModernTheme.ACCENT_LO, false);
            g.dispose();
        }
    }

    // ------------------------------------------------------------------ rail

    private static final class RailItem extends JComponent {
        private static final long serialVersionUID = 1L;
        private final SkinImage icon;
        private final String title, count;
        boolean selected;
        private float hoverT;

        RailItem(final SkinImage icon, final String title, final String count, final Runnable action) {
            this.icon = icon;
            this.title = title;
            this.count = count;
            setOpaque(false);
            setToolTipText(title);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { anim(1f); }
                @Override public void mouseExited(final MouseEvent e) { anim(0f); }
                @Override public void mouseClicked(final MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e)) { action.run(); } }
            });
        }

        private void anim(final float to) {
            final float from = hoverT;
            ModernFx.animate(140, t -> { hoverT = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t)); repaint(); }, null);
        }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = ModernQuestUi.smooth(g0);
            final int w = getWidth(), h = getHeight();
            final RoundRectangle2D rr = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, 12, 12);
            g.setColor(selected ? new Color(0x22406E) : ModernTheme.mix(new Color(0x161C25), new Color(0x222B38), hoverT));
            g.fill(rr);
            g.setColor(selected ? ModernTheme.BLUE : ModernTheme.mix(ModernTheme.LINE, ModernTheme.LINE_STRONG, hoverT));
            g.draw(rr);
            if (selected) {
                g.setColor(ModernTheme.ACCENT);
                g.fill(new RoundRectangle2D.Float(0, 10, 4, h - 20, 4, 4));
            }
            FSkin.drawImage(g, icon, 14, (h - 30) / 2, 30, 30);
            g.setFont(ModernQuestUi.bold(15f));
            final FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            g.drawString(title, 56, (h - fm.getHeight()) / 2 + fm.getAscent());
            if (!count.isEmpty()) {
                g.setFont(ModernQuestUi.bold(12f));
                final FontMetrics cf = g.getFontMetrics();
                final int cw = Math.max(26, cf.stringWidth(count) + 14);
                g.setColor(new Color(10, 13, 18, 200));
                g.fill(new RoundRectangle2D.Float(w - cw - 12, (h - 22) / 2f, cw, 22, 22, 22));
                g.setColor(ModernTheme.TEXT_DIM);
                g.drawString(count, w - 12 - cw + (cw - cf.stringWidth(count)) / 2, (h - cf.getHeight()) / 2 + cf.getAscent());
            }
            g.dispose();
        }
    }

    private static final class EmptyNote extends JComponent {
        private static final long serialVersionUID = 1L;
        private final String text;
        EmptyNote(final String text) { this.text = text; setOpaque(false); }
        @Override public Dimension getPreferredSize() { return new Dimension(620, 140); }
        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = ModernQuestUi.smooth(g0);
            final RoundRectangle2D rr = new RoundRectangle2D.Float(8, 8, getWidth() - 16, getHeight() - 16, 16, 16);
            g.setColor(new Color(0x151B24));
            g.fill(rr);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {6f, 6f}, 0f));
            g.setColor(ModernTheme.LINE_STRONG);
            g.draw(rr);
            g.setFont(ModernQuestUi.bold(15f));
            final FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT_DIM);
            g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, getHeight() / 2 + fm.getAscent() / 2 - 2);
            g.dispose();
        }
    }

    // ------------------------------------------------------------------ product tile

    /** One product: its picture (pack, box, deck box or card), its name and a gold price button. */
    private final class StoreTile extends JComponent {
        private static final long serialVersionUID = 1L;
        private static final int W = 210, VIS_H = 286, H = VIS_H + 104;
        private final InventoryItem item;
        private final int qty;
        private float hoverT, btnHoverT;
        private Rectangle btn = new Rectangle();

        StoreTile(final InventoryItem item, final int qty) {
            this.item = item;
            this.qty = qty;
            setOpaque(false);
            setToolTipText(item.getName());
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(final MouseEvent e) { anim(true, 1f); }
                @Override
                public void mouseExited(final MouseEvent e) {
                    anim(true, 0f);
                    anim(false, 0f);
                    setCursor(Cursor.getDefaultCursor());
                }
                @Override
                public void mouseClicked(final MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && btn.contains(e.getPoint())) { buy(item); }
                }
            });
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(final MouseEvent e) {
                    final boolean over = btn.contains(e.getPoint());
                    setCursor(over ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                    if (over != (btnHoverT > 0.5f)) { anim(false, over ? 1f : 0f); }
                }
            });
        }

        private void anim(final boolean tile, final float to) {
            final float from = tile ? hoverT : btnHoverT;
            ModernFx.animate(150, t -> {
                final float v = ModernFx.lerp(from, to, ModernFx.easeOutCubic(t));
                if (tile) { hoverT = v; } else { btnHoverT = v; }
                repaint();
            }, null);
        }

        @Override public Dimension getPreferredSize() { return new Dimension(W + 20, H + 14); }

        @Override
        protected void paintComponent(final Graphics g0) {
            final Graphics2D g = ModernQuestUi.smooth(g0);
            final int x = 10;
            final int lift = Math.round(8 * hoverT);
            final int y = 10 - lift;
            final float sc = forge.gui.GuiBase.getInterface().getScreenScale();

            // soft spotlight under the product
            g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(x + W / 2f, y + VIS_H - 10), W * 0.6f,
                    new float[] {0f, 1f}, new Color[] {new Color(0, 0, 0, 120 + Math.round(40 * hoverT)), new Color(0, 0, 0, 0)}));
            g.fillRect(x - 20, y + VIS_H - 60, W + 40, 90);

            if (item instanceof PaperCard pc) {
                paintSingle(g, pc, x + 8, y, W - 16, VIS_H - 8, sc);
            } else if (item instanceof PreconDeck pd) {
                paintBox(g, x + 10, y + 26, W - 20, VIS_H - 36, ModernQuestUi.signatureCard(pd.getDeck()), pd.getName(), "DECK", sc, true);
            } else if (item instanceof FatPack || item instanceof BoosterBox) {
                final String code = ((SealedProduct) item).getEdition();
                paintBox(g, x + 4, y + 40, W - 8, VIS_H - 56, ModernQuestUi.setArtCard(code), editionName(code),
                        item instanceof BoosterBox ? "BOOSTER BOX" : "BUNDLE", sc, false);
            } else {
                final String code = item instanceof SealedProduct sp ? sp.getEdition() : null;
                paintPack(g, x + 26, y, W - 52, VIS_H - 4, code, item.getName(), sc);
            }

            // name and kind
            int ty = y + VIS_H + 10;
            g.setFont(ModernQuestUi.bold(15f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(ModernTheme.TEXT);
            final List<String> lines = ModernQuestUi.wrap(item.getName(), fm, W - 8, 2);
            for (final String line : lines) {
                g.drawString(line, x + (W - fm.stringWidth(line)) / 2, ty + fm.getAscent());
                ty += fm.getHeight() - 3;
            }
            g.setFont(ModernQuestUi.regular(12f));
            fm = g.getFontMetrics();
            final String kind = kindLine();
            g.setColor(ModernTheme.TEXT_DIM);
            final String kindFit = ModernQuestUi.ellipsize(kind, fm, W - 4);
            g.drawString(kindFit, x + (W - fm.stringWidth(kindFit)) / 2, ty + fm.getAscent() + 1);

            // price button
            final int price = QuestSpellShop.getCardValue(item);
            final boolean afford = FModel.getQuest().getAssets().getCredits() >= price;
            final int bw = W - 40, bh = 36;
            btn = new Rectangle(x + 20, y + H - bh - 2, bw, bh);
            final RoundRectangle2D rb = new RoundRectangle2D.Float(btn.x, btn.y, bw, bh, bh, bh);
            if (afford) {
                g.setPaint(new GradientPaint(0, btn.y, ModernTheme.mix(ModernTheme.ACCENT_HI, Color.WHITE, 0.25 * btnHoverT), 0, btn.y + bh, ModernTheme.ACCENT));
            } else {
                g.setColor(new Color(0x2A2F38));
            }
            g.fill(rb);
            g.setColor(afford ? ModernTheme.ACCENT_LO : ModernTheme.LINE_STRONG);
            g.draw(rb);
            final String ptxt = QuestUtil.formatCredits(price);
            g.setFont(ModernQuestUi.bold(15f));
            fm = g.getFontMetrics();
            final int iw = 20, tw = iw + 6 + fm.stringWidth(ptxt);
            final int px = btn.x + (bw - tw) / 2;
            FSkin.drawImage(g, FSkin.getImage(FSkinProp.ICO_QUEST_COINSTACK), px, btn.y + (bh - iw) / 2, iw, iw);
            g.setColor(afford ? ModernTheme.ON_ACCENT : new Color(0xFF9A93));
            g.drawString(ptxt, px + iw + 6, btn.y + (bh - fm.getHeight()) / 2 + fm.getAscent());
            g.dispose();
        }

        private String kindLine() {
            if (item instanceof PaperCard pc) {
                final int owned = FModel.getQuest().getCards().getCardpool().count(pc);
                return pc.getRarity().getLongName() + (owned > 0 ? "  ·  you own " + owned : "") + (qty > 1 ? "  ·  " + qty + " in stock" : "");
            }
            if (item instanceof PreconDeck pd) {
                return "Preconstructed deck" + (pd.getEdition() != null ? "  ·  " + pd.getEdition() : "");
            }
            if (item instanceof SealedProduct sp) {
                final String n = editionName(sp.getEdition());
                return (n == null ? sp.getItemType() : n) + (qty > 1 ? "  ·  " + qty + " in stock" : "");
            }
            return item.getItemType();
        }
    }

    private static String editionName(final String code) {
        if (code == null || "?".equals(code)) { return null; }
        final CardEdition ed = FModel.getMagicDb().getEditions().get(code);
        return ed == null ? code : ed.getName();
    }

    /** Colour of a colour-themed booster ("Black Booster Pack"), or null. */
    private static Color colorBoosterTint(final String name) {
        final String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.startsWith("white")) { return new Color(0xE9DFC2); }
        if (n.startsWith("blue")) { return new Color(0x3F86D8); }
        if (n.startsWith("black")) { return new Color(0x5B5266); }
        if (n.startsWith("red")) { return new Color(0xDB5340); }
        if (n.startsWith("green")) { return new Color(0x3FA35E); }
        return null;
    }

    // ------------------------------------------------------------------ product drawings

    private static void paintSingle(final Graphics2D g, final PaperCard pc, final int x, final int y, final int w, final int h, final float sc) {
        final int ch = Math.min(h, Math.round(w * 1.4f));
        final int cw = Math.round(ch / 1.4f);
        final int cx = x + (w - cw) / 2, cy = y + (h - ch);
        // download the real scan if it is missing (the stand-in render shows meanwhile)
        final String key = pc.getImageKey(false);
        final BufferedImage orig = ImageCache.getOriginalImage(key, false, null);
        if (orig == null || ImageCache.isDefaultImage(orig)) {
            forge.CachedCardImage.fetch(key, () -> FView.SINGLETON_INSTANCE.getPnlInsets().repaint());
        }
        final BufferedImage img = ImageCache.getImage(pc, Math.round(cw * sc), Math.round(ch * sc));
        final RoundRectangle2D rr = new RoundRectangle2D.Float(cx, cy, cw, ch, cw * 0.09f, cw * 0.09f);
        g.setColor(new Color(0, 0, 0, 120));
        g.fill(new RoundRectangle2D.Float(cx + 2, cy + 5, cw, ch, cw * 0.09f, cw * 0.09f));
        final Shape clip = g.getClip();
        g.clip(rr);
        g.setColor(Color.BLACK);
        g.fill(rr);
        if (img != null) { g.drawImage(img, cx, cy, cw, ch, null); }
        g.setClip(clip);
        if (pc.getRarity() == CardRarity.MythicRare || pc.getRarity() == CardRarity.Rare) {
            g.setStroke(new BasicStroke(1.6f));
            g.setColor(ModernTheme.alpha(pc.getRarity() == CardRarity.MythicRare ? new Color(0xFF8A3D) : ModernTheme.ACCENT, 200));
            g.draw(rr);
        }
    }

    /** A foil booster wrapper: crimped ends, the set's art, a sheen and the set name. */
    private static void paintPack(final Graphics2D g, final int x, final int y, final int w, final int h, final String code,
            final String name, final float sc) {
        final Color tint = colorBoosterTint(name);
        final int crimp = 12;
        final Path2D shape = new Path2D.Float();
        shape.moveTo(x, y + crimp);
        for (int i = 0; i <= 12; i++) { shape.lineTo(x + w * i / 12f, y + (i % 2 == 0 ? crimp : 2)); }
        shape.lineTo(x + w, y + h - crimp);
        for (int i = 12; i >= 0; i--) { shape.lineTo(x + w * i / 12f, y + h - (i % 2 == 0 ? crimp : 2)); }
        shape.closePath();
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(java.awt.geom.AffineTransform.getTranslateInstance(3, 6).createTransformedShape(shape));
        final Shape clip = g.getClip();
        g.clip(shape);
        final Color base = tint != null ? tint : new Color(0x2B3A52);
        g.setPaint(new GradientPaint(x, y, ModernTheme.mix(base, Color.WHITE, 0.15), x + w, y + h, ModernTheme.mix(base, Color.BLACK, 0.55)));
        g.fillRect(x, y, w, h);
        final PaperCard art = tint == null ? ModernQuestUi.setArtCard(code) : null;
        final int ay = y + crimp + 30, ah = Math.round(h * 0.56f);
        final BufferedImage img = ModernQuestUi.art(art, Math.round(w * sc), Math.round(ah * sc), FView.SINGLETON_INSTANCE.getPnlInsets());
        if (img != null) {
            g.drawImage(img, x, ay, w, ah, null);
            g.setPaint(new GradientPaint(0, ay + ah - 40, new Color(0, 0, 0, 0), 0, ay + ah, new Color(0, 0, 0, 160)));
            g.fillRect(x, ay + ah - 40, w, 40);
        }
        // crimped bands, a label strip and the foil sheen
        g.setColor(new Color(255, 255, 255, 40));
        g.fillRect(x, y, w, crimp + 2);
        g.fillRect(x, y + h - crimp - 2, w, crimp + 2);
        g.setColor(new Color(10, 13, 18, 200));
        g.fillRect(x, y + crimp + 4, w, 24);
        g.setFont(ModernQuestUi.bold(11f));
        FontMetrics fm = g.getFontMetrics();
        final String lower = name.toLowerCase(java.util.Locale.ROOT);
        final String label = lower.contains("starter") ? "STARTER DECK" : lower.contains("tournament") ? "TOURNAMENT PACK"
                : lower.contains("draft") ? "DRAFT BOOSTER" : lower.contains("set booster") ? "SET BOOSTER"
                : lower.contains("collector") ? "COLLECTOR BOOSTER" : "BOOSTER";
        g.setColor(ModernTheme.ACCENT_HI);
        g.drawString(label, x + (w - fm.stringWidth(label)) / 2, y + crimp + 4 + (24 - fm.getHeight()) / 2 + fm.getAscent());
        final String set = editionName(code);
        final String title = set != null ? set : name.replace(" Booster Pack", "");
        g.setFont(ModernQuestUi.bold(14f));
        fm = g.getFontMetrics();
        int ty = ay + ah + 10;
        for (final String line : ModernQuestUi.wrap(title, fm, w - 16, 3)) {
            g.setColor(new Color(0, 0, 0, 120));
            g.drawString(line, x + (w - fm.stringWidth(line)) / 2 + 1, ty + fm.getAscent() + 1);
            g.setColor(Color.WHITE);
            g.drawString(line, x + (w - fm.stringWidth(line)) / 2, ty + fm.getAscent());
            ty += fm.getHeight() - 2;
        }
        g.setPaint(new LinearGradientPaint(x, y, x + w, y + h, new float[] {0f, 0.42f, 0.5f, 0.58f, 1f},
                new Color[] {new Color(255, 255, 255, 0), new Color(255, 255, 255, 0), new Color(255, 255, 255, 55),
                        new Color(255, 255, 255, 0), new Color(255, 255, 255, 0)}));
        g.fill(shape);
        g.setClip(clip);
        g.setColor(new Color(255, 255, 255, 50));
        g.setStroke(new BasicStroke(1f));
        g.draw(shape);
    }

    /** A box seen slightly from above: front face with art and name, a lighter top and a darker side. */
    private static void paintBox(final Graphics2D g, final int x, final int y, final int w, final int h, final PaperCard art,
            final String name, final String kind, final float sc, final boolean deckBox) {
        final int depth = Math.round(w * 0.12f);
        final int fw = w - depth, fh = h - depth;
        final int fx = x, fy = y + depth;
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(new RoundRectangle2D.Float(fx + 4, fy + 8, w - 4, fh, 10, 10));
        // top face
        final GeneralPath top = new GeneralPath();
        top.moveTo(fx, fy);
        top.lineTo(fx + depth, fy - depth);
        top.lineTo(fx + fw + depth, fy - depth);
        top.lineTo(fx + fw, fy);
        top.closePath();
        g.setColor(new Color(0x3A475B));
        g.fill(top);
        // side face
        final GeneralPath side = new GeneralPath();
        side.moveTo(fx + fw, fy);
        side.lineTo(fx + fw + depth, fy - depth);
        side.lineTo(fx + fw + depth, fy + fh - depth);
        side.lineTo(fx + fw, fy + fh);
        side.closePath();
        g.setColor(new Color(0x0E131A));
        g.fill(side);
        // front
        final RoundRectangle2D front = new RoundRectangle2D.Float(fx, fy, fw, fh, 6, 6);
        final Shape clip = g.getClip();
        g.clip(front);
        g.setPaint(new GradientPaint(fx, fy, new Color(0x243042), fx, fy + fh, new Color(0x0F141B)));
        g.fill(front);
        final int ah = deckBox ? fh : Math.round(fh * 0.72f);
        final BufferedImage img = ModernQuestUi.art(art, Math.round(fw * sc), Math.round(ah * sc), FView.SINGLETON_INSTANCE.getPnlInsets());
        if (img != null) { g.drawImage(img, fx, fy, fw, ah, null); }
        g.setPaint(new GradientPaint(0, fy + fh - 70, new Color(0, 0, 0, 0), 0, fy + fh, new Color(0, 0, 0, 210)));
        g.fillRect(fx, fy + fh - 70, fw, 70);
        g.setFont(ModernQuestUi.bold(10.5f));
        FontMetrics fm = g.getFontMetrics();
        final int kw = fm.stringWidth(kind) + 16;
        g.setColor(ModernTheme.alpha(ModernTheme.ACCENT, 230));
        g.fill(new RoundRectangle2D.Float(fx + 8, fy + 8, kw, 20, 20, 20));
        g.setColor(ModernTheme.ON_ACCENT);
        g.drawString(kind, fx + 16, fy + 8 + (20 - fm.getHeight()) / 2 + fm.getAscent());
        g.setFont(ModernQuestUi.bold(13.5f));
        fm = g.getFontMetrics();
        int ty = fy + fh - 12 - fm.getHeight() * Math.min(2, ModernQuestUi.wrap(name, fm, fw - 16, 2).size()) + fm.getAscent();
        for (final String line : ModernQuestUi.wrap(name == null ? "" : name, fm, fw - 16, 2)) {
            g.setColor(Color.WHITE);
            g.drawString(line, fx + 8, ty);
            ty += fm.getHeight();
        }
        g.setClip(clip);
        g.setColor(new Color(255, 255, 255, 40));
        g.draw(front);
    }

    /** Called by the controller when the screen opens. */
    public void open() {
        if (root == null) { instantiate(); }
        refresh();
    }
}
