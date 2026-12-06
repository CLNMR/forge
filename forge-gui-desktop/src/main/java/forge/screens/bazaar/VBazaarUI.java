package forge.screens.bazaar;

import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;

import forge.gamemodes.quest.bazaar.QuestBazaarManager;
import forge.gui.GuiBase;
import forge.gui.UiCommand;
import forge.gui.framework.FScreen;
import forge.gui.framework.IVTopLevelUI;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.screens.home.quest.ViewStall;
import forge.toolbox.FLabel;
import forge.toolbox.FPanel;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinImage;
import forge.view.FView;
import net.miginfocom.swing.MigLayout;


/** Lays out containers and borders for resizeable layout and
 *  instantiates top-level controller for bazaar UI. */
public enum VBazaarUI implements IVTopLevelUI {
    /** */
    SINGLETON_INSTANCE;

    private JPanel pnlAllStalls;
    private ViewStall pnlSingleStall;
    private FLabel previousSelected;
    private QuestBazaarManager bazaar;

    /** Lays out containers and borders for resizeable layout and
     *  instantiates top-level controller for bazaar UI.
     * @param bazaar0 */
    VBazaarUI() {
    }

    /** */
    @SuppressWarnings("serial")
    public void populateStalls() {
        for (final String s : bazaar.getStallNames()) {

            final FLabel lbl = new FLabel.ButtonBuilder().text(s + "  ")
                    .fontAlign(SwingConstants.RIGHT).iconInBackground(true).selectable()
                    .fontSize(16).icon((SkinImage)GuiBase.getInterface().getSkinIcon(bazaar.getStall(s).getIcon())).build();

            if (forge.toolbox.ModernTheme.ENABLED) {
                pnlAllStalls.add(lbl, "h 64px!, growx, gap 0 0 0 8px");
            } else {
                pnlAllStalls.add(lbl, "h 80px!, w 90%!, gap 0 0 10px 10px");
            }

            lbl.setCommand((UiCommand) () -> {
                if (previousSelected != null) { previousSelected.setSelected(false); }
                lbl.setSelected(true);
                previousSelected = lbl;
                lbl.requestFocusInWindow();
                CBazaarUI.SINGLETON_INSTANCE.showStall(s, bazaar);
            });
        }
    }

    /** */
    public void refreshLastInstance() {
        SwingUtilities.invokeLater(() -> pnlSingleStall.updateStall());
    }

    /**
     * TODO: Write javadoc for this method.
     * @return {@link javax.swing.JPanel}
     */
    public JPanel getPnlAllStalls() {
        return this.pnlAllStalls;
    }

    /**
     * TODO: Write javadoc for this method.
     * @return {@link forge.screens.home.quest.ViewStall}
     */
    public ViewStall getPnlSingleStall() {
        return this.pnlSingleStall;
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#instantiate()
     */
    @Override
    public void instantiate() {
        // Final inits
        this.pnlAllStalls = new JPanel();
        this.pnlSingleStall = new ViewStall(this);
        this.bazaar = FModel.getQuest().getBazaar();

        pnlAllStalls.setOpaque(false);
        if (forge.toolbox.ModernTheme.ENABLED) {
            // a side rail like a store's category list, under a heading
            pnlAllStalls.setLayout(new MigLayout("insets 24 20 20 12, gap 0, wrap", "[grow,fill]"));
            final forge.toolbox.FLabel head = new forge.toolbox.FLabel.Builder().text("Bazaar").fontSize(30).fontStyle(java.awt.Font.BOLD).fontAlign(SwingConstants.LEFT).build();
            head.setFont(forge.toolbox.ModernTheme.boldFont().deriveFont(30f));
            final forge.toolbox.FLabel sub = new forge.toolbox.FLabel.Builder().text("Merchants of the realm").fontSize(13).fontAlign(SwingConstants.LEFT).build();
            sub.setForeground(forge.toolbox.ModernTheme.TEXT_DIM);
            pnlAllStalls.add(head, "h 42px!");
            pnlAllStalls.add(sub, "h 20px!, gapbottom 22");
        } else {
            pnlAllStalls.setLayout(new MigLayout("insets 0, gap 0, wrap, align center"));
        }

        // Instantiate control
        CBazaarUI.SINGLETON_INSTANCE.initBazaar(this.bazaar);
        previousSelected = ((FLabel) pnlAllStalls.getComponent(forge.toolbox.ModernTheme.ENABLED ? 2 : 0));
        if (forge.toolbox.ModernTheme.ENABLED) {
            previousSelected.setSelected(true);
        }
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#populate()
     */
    @Override
    public void populate() {
        FPanel pnl = FView.SINGLETON_INSTANCE.getPnlInsets();
        pnl.setBorder((Border)null);
        pnl.setLayout(new MigLayout("insets 0, gap 0"));
        pnl.setBackgroundTexture(FSkin.getIcon(FSkinProp.BG_TEXTURE));
        
        if (forge.toolbox.ModernTheme.ENABLED) {
            pnl.removeAll(); // don't stack on top of the store screen, which shares this panel
            pnl.add(pnlAllStalls, "w 290px!, h 100%!");
            pnl.add(pnlSingleStall, "w 100%-290px!, h 100%!");
        } else {
            pnl.add(pnlAllStalls, "w 25%!, h 100%!");
            pnl.add(pnlSingleStall, "w 75%!, h 100%!");
        }

        SwingUtilities.invokeLater(() -> {
            if (previousSelected != null) {
                previousSelected.requestFocusInWindow();
            }
        });
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#onSwitching(forge.gui.framework.FScreen)
     */
    @Override
    public boolean onSwitching(FScreen fromScreen, FScreen toScreen) {
        return true;
    }
 
    /* (non-Javadoc)
     * @see forge.view.FNavigationBar.INavigationTabData#onClosingTab()
     */
    @Override
    public boolean onClosing(FScreen screen) {
        return true;
    }
}
