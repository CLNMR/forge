package forge.screens.home.quest;

import java.awt.Font;

import javax.swing.SwingUtilities;

import forge.gamemodes.quest.QuestUtil;
import forge.gamemodes.quest.bazaar.IQuestBazaarItem;
import forge.gamemodes.quest.data.QuestAssets;
import forge.gui.GuiBase;
import forge.gui.UiCommand;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.screens.bazaar.VBazaarUI;
import forge.toolbox.FHtmlViewer;
import forge.toolbox.FLabel;
import forge.toolbox.FPanel;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinImage;
import net.miginfocom.swing.MigLayout;

/** An update-able panel instance representing a single item. */
@SuppressWarnings("serial")
public class ViewItem extends FPanel {
    private final FLabel lblIcon, lblName, lblPrice, btnPurchase;
    private final FHtmlViewer tarDesc;
    private IQuestBazaarItem item;

    /** An update-able panel instance representing a single item. */
    public ViewItem() {
        // Final inits
        this.lblIcon = new FLabel.Builder().iconScaleFactor(1).iconInBackground(true).build();
        this.lblName = new FLabel.Builder().fontStyle(Font.BOLD).build();
        this.lblPrice = new FLabel.Builder().fontStyle(Font.BOLD).fontSize(12).build();
        this.tarDesc = new FHtmlViewer();
        this.btnPurchase = new FLabel.Builder().text("Buy").opaque(true).fontSize(20).hoverable(true).build();

        this.setBackground(FSkin.getColor(FSkin.Colors.CLR_THEME2));

        if (forge.toolbox.ModernTheme.ENABLED) {
            // a product card: spotlit icon, name, description, and a gold price button
            this.setLayout(new MigLayout("insets 18 18 18 18, gap 0, wrap 1", "[grow,fill]", "[]10[]6[grow,fill]12[]"));
            this.lblName.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(17f));
            this.lblName.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
            this.add(this.lblIcon, "w 110px!, h 110px!, ax center");
            this.add(this.lblName, "h 26px!");
            this.add(this.tarDesc, "growy");
            this.add(this.btnBuyModern, "h 44px!");
            this.btnBuyModern.setPrimary(true);
            this.btnBuyModern.addActionListener(e -> {
                QuestUtil.buyQuestItem(getItem());
                VBazaarUI.SINGLETON_INSTANCE.refreshLastInstance();
            });
            this.setOpaque(false);
            return;
        }

        // Layout
        this.setLayout(new MigLayout("insets 0, gap 0"));

        this.add(this.lblIcon, "w 100px!, h n:90%:100px, ay center, span 1 3, gap 5px 5px 5px 5px");
        this.add(this.lblName, "pushx, w 60%!, h 22px!, gap 0 0 5px 5px");
        this.add(this.btnPurchase, "w 80px!, h 80px!, ay center, span 1 3, gap 0 15px 0 0, wrap");

        this.add(this.tarDesc, "w 60%!, gap 0 0 0 10px, wrap");
        this.add(this.lblPrice, "w 60%!, h 20px!, gap 0 0 0 5px");

        this.btnPurchase.setCommand((UiCommand) () -> {
            QuestUtil.buyQuestItem(getItem());
            VBazaarUI.SINGLETON_INSTANCE.refreshLastInstance();
        });
    }

    /**
     * @param i0
     *            &emsp; {@link forge.gamemodes.quest.bazaar.IQuestBazaarItem}
     */
    private final forge.toolbox.FButton btnBuyModern = new forge.toolbox.FButton("Buy");

    @Override
    public java.awt.Dimension getPreferredSize() {
        return forge.toolbox.ModernTheme.ENABLED ? new java.awt.Dimension(300, 380) : super.getPreferredSize();
    }

    @Override
    public void paintComponent(final java.awt.Graphics g0) {
        if (!forge.toolbox.ModernTheme.ENABLED) {
            super.paintComponent(g0);
            return;
        }
        final java.awt.Graphics2D g = ModernQuestUi.smooth(g0);
        final int w = getWidth(), h = getHeight();
        final java.awt.geom.RoundRectangle2D rr = new java.awt.geom.RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, 18, 18);
        g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x1E2733), 0, h, new java.awt.Color(0x121820)));
        g.fill(rr);
        // spotlight behind the icon
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(w / 2f, 74), 110f, new float[] {0f, 1f},
                new java.awt.Color[] {forge.toolbox.ModernTheme.alpha(forge.toolbox.ModernTheme.ACCENT, 60), new java.awt.Color(0, 0, 0, 0)}));
        g.fill(rr);
        g.setColor(forge.toolbox.ModernTheme.LINE_STRONG);
        g.draw(rr);
        g.dispose();
    }

    public void setItem(final IQuestBazaarItem i0) {
        this.item = i0;
    }

    /** @return {@link forge.gamemodes.quest.bazaar.IQuestBazaarItem} */
    public IQuestBazaarItem getItem() {
        return this.item;
    }

    /** Updates this panel with current item stats. */
    public void update() {
        SwingUtilities.invokeLater(() -> {
            final QuestAssets qA = FModel.getQuest().getAssets();
            IQuestBazaarItem bazaarItem = ViewItem.this.getItem();

            SkinImage i;
            try {
                i = (SkinImage) bazaarItem.getIcon(qA);
            } catch (final Exception e1) {
                // give up, icon unknown
                e1.printStackTrace();
                i = (SkinImage) GuiBase.getInterface().getSkinIcon(FSkinProp.ICO_UNKNOWN);
            }

            // pets and plants use token pictures that may never have been downloaded: show a stand-in
            if (i instanceof FSkin.UnskinnedIcon u && u.getIcon().getIconWidth() <= 0) {
                final String n = String.valueOf(bazaarItem.getPurchaseName()).toLowerCase(java.util.Locale.ROOT);
                i = FSkin.getIcon(n.contains("plant") || n.contains("wall") ? FSkinProp.ICO_QUEST_LEAF : FSkinProp.ICO_QUEST_FOX);
            }
            ViewItem.this.lblIcon.setIcon(i);

            ViewItem.this.lblName.setText(bazaarItem.getPurchaseName());
            ViewItem.this.lblPrice.setText("Cost: " + bazaarItem.getBuyingPrice(qA) + " credits");
            String desc = bazaarItem.getPurchaseDescription(qA);
            ViewItem.this.tarDesc.setText(FSkin.encodeSymbols(desc, false)); //encode in case there are mana symbols in description

            ViewItem.this.btnPurchase.setEnabled(!(qA.getCredits() < bazaarItem.getBuyingPrice(qA)));
            final boolean afford = qA.getCredits() >= bazaarItem.getBuyingPrice(qA);
            ViewItem.this.btnBuyModern.setText(bazaarItem.getBuyingPrice(qA) <= 0 ? "Take it"
                    : (afford ? "Buy  \u00b7  " : "Need ") + QuestUtil.formatCredits(bazaarItem.getBuyingPrice(qA)) + " credits");
            ViewItem.this.btnBuyModern.setEnabled(afford);
            ViewItem.this.lblPrice.setVisible(!forge.toolbox.ModernTheme.ENABLED);

            ViewItem.this.revalidate();
            ViewItem.this.repaintSelf();
        });
    }
}
