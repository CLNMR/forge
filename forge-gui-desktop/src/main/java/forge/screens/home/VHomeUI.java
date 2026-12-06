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
package forge.screens.home;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;

import forge.Singletons;
import forge.gamemodes.tutorial.HowToPlay;
import forge.gui.framework.EDocID;
import forge.gui.framework.FScreen;
import forge.gui.framework.ICDoc;
import forge.gui.framework.ILocalRepaint;
import forge.gui.framework.IVTopLevelUI;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.localinstance.skin.FSkinProp;
import forge.model.FModel;
import forge.screens.home.gauntlet.*;
import forge.screens.home.rogue.VSubmenuRogueMap;
import forge.screens.home.rogue.VSubmenuRogueStart;
import forge.screens.home.online.VSubmenuOnlineDecks;
import forge.screens.home.online.VSubmenuOnlineLobby;
import forge.screens.home.puzzle.VSubmenuPuzzleCreate;
import forge.screens.home.puzzle.VSubmenuPuzzleSolve;
import forge.screens.home.quest.VSubmenuChallenges;
import forge.screens.home.quest.VSubmenuDuels;
import forge.screens.home.quest.VSubmenuQuestDecks;
import forge.screens.home.quest.VSubmenuQuestDraft;
import forge.screens.home.quest.VSubmenuQuestLoadData;
import forge.screens.home.quest.VSubmenuQuestPrefs;
import forge.screens.home.quest.VSubmenuQuestStart;
import forge.screens.home.sanctioned.VSubmenuConstructed;
import forge.screens.home.sanctioned.VSubmenuDraft;
import forge.screens.home.sanctioned.VSubmenuSealed;
import forge.screens.home.settings.VSubmenuAchievements;
import forge.screens.home.settings.VSubmenuAvatars;
import forge.screens.home.settings.VSubmenuDownloaders;
import forge.screens.home.settings.VSubmenuPreferences;
import forge.screens.home.settings.VSubmenuReleaseNotes;
import forge.toolbox.FLabel;
import forge.toolbox.FScrollPanel;
import forge.toolbox.FSkin;
import forge.toolbox.ModernTheme;
import forge.toolbox.FSkin.SkinColor;
import forge.toolbox.FSkin.SkinnedPanel;
import forge.util.Localizer;
import forge.view.FView;
import net.miginfocom.swing.MigLayout;

/**
 * Top level view class for home UI drag layout.<br>
 * Uses singleton pattern.<br>
 *
 * <br><br><i>(V at beginning of class name denotes a view class.)</i>
 */

@SuppressWarnings("serial")
public enum VHomeUI implements IVTopLevelUI {
    /** */
    SINGLETON_INSTANCE;

    private final SkinColor clrTheme = FSkin.getColor(FSkin.Colors.CLR_THEME);
    private final SkinColor l00 = clrTheme.stepColor(0);

    private final List<IVSubmenu<? extends ICDoc>> allSubmenus = new ArrayList<>();
    private final Map<EDocID, LblMenuItem> allSubmenuLabels = new HashMap<>();
    private final Map<EMenuGroup, LblGroup> allGroupLabels = new HashMap<>();

    private final PnlMenu pnlMenu = new PnlMenu();
    private final PnlDisplay pnlDisplay = new PnlDisplay();
    private final FScrollPanel pnlSubmenus;

    private JLabel lblLogo = new FLabel.Builder()
        .icon(FSkin.getIcon(FSkinProp.ICO_LOGO))
        .iconAlignX(SwingConstants.CENTER)
        .iconInBackground(true).iconScaleFactor(1.0).build();

    /** Starts the guided practice game that teaches a newcomer the basics. */
    private final JLabel lblHowToPlay = new FLabel.Builder()
        .text(Localizer.getInstance().getMessage("lblHowToPlay")).fontAlign(SwingConstants.CENTER).fontSize(14)
        .tooltip(Localizer.getInstance().getMessage("lblHowToPlayTooltip"))
        .opaque().hoverable().cmdClick(() -> HowToPlay.chooseAndStart()).build();

    VHomeUI() {
        // Add main menu containing logo and menu buttons
        final JPanel pnlMainMenu = new JPanel(new MigLayout("w 200px!, ax center, insets 0, gap 0, wrap"));
        pnlMainMenu.setOpaque(false);

        final int logoSize = ModernTheme.ENABLED ? 64 : 170;
        final int logoBottomGap = ModernTheme.ENABLED ? 10 : 4;
        final int howToPlayHeight = ModernTheme.ENABLED ? 34 : 28;
        final int pnlMainMenuHeight = logoSize + logoBottomGap + howToPlayHeight + logoBottomGap + (ModernTheme.ENABLED ? 18 : 0);

        if (ModernTheme.ENABLED) {
            lblLogo = new Wordmark();
            pnlMainMenu.add(lblLogo, "w 200px!, h " + logoSize + "px!, gap 0 0 8px " + logoBottomGap + "px");
            pnlMainMenu.add(lblHowToPlay, "w 168px!, h " + howToPlayHeight + "px!, gap 0 4px 0 " + (logoBottomGap + 8) + "px");
        } else {
        pnlMainMenu.add(lblLogo, "w " + logoSize + "px!, h " + logoSize +
                "px!, gap 0 4px 0 " + logoBottomGap + "px");
        pnlMainMenu.add(lblHowToPlay, "w " + logoSize + "px!, h " + howToPlayHeight +
                "px!, gap 0 4px 0 " + logoBottomGap + "px");
        }
        pnlMenu.add(pnlMainMenu);
        
        pnlSubmenus = new FScrollPanel(new MigLayout("insets 0, gap 0, wrap, hidemode 3"), true,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        // Add new menu items here (order doesn't matter).
        allSubmenus.add(VSubmenuConstructed.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuDraft.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuSealed.SINGLETON_INSTANCE);
        //allSubmenus.add(VSubmenuWinston.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuOnlineLobby.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuOnlineDecks.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuQuestStart.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuQuestLoadData.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuQuestDecks.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuDuels.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuChallenges.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuQuestDraft.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuQuestPrefs.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuGauntletQuick.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuGauntletBuild.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuGauntletLoad.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuGauntletContests.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuGauntletCommanderQuick.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuGauntletCommanderBuild.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuRogueStart.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuRogueMap.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuPuzzleSolve.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuPuzzleCreate.SINGLETON_INSTANCE);

        allSubmenus.add(VSubmenuPreferences.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuAchievements.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuAvatars.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuDownloaders.SINGLETON_INSTANCE);
        allSubmenus.add(VSubmenuReleaseNotes.SINGLETON_INSTANCE);

        // For each group: init its panel
        final SortedMap<EMenuGroup, JPanel> allGroupPanels = new TreeMap<>();
        for (final EMenuGroup e : EMenuGroup.values()) {
            allGroupPanels.put(e, new PnlGroup());
            allGroupPanels.get(e).setVisible(false);
            allGroupPanels.get(e).setLayout(new MigLayout("insets 0, gap 0, wrap"));
            allGroupPanels.get(e).setName(e.toString());
        }

        // For each item: Add to its group, and add to the card layout in right panel.
        for (final IVSubmenu<? extends ICDoc> item : allSubmenus) {
            allSubmenuLabels.put(item.getItemEnum(), new LblMenuItem(item));
            allGroupPanels.get(item.getGroupEnum()).add(
                    allSubmenuLabels.get(item.getItemEnum()), ModernTheme.ENABLED ? "w 100%!, h 34px!, gap 0 0 0 0" : "w 100%!, h 30px!, gap 0 0 1px 1px");
        }

        // For each group: add its title, then its panel, then "click" if necessary.
        for (final EMenuGroup e : allGroupPanels.keySet()) {
            allGroupLabels.put(e, new LblGroup(e));
            pnlSubmenus.add(allGroupLabels.get(e), ModernTheme.ENABLED ? "w 100%!, h 36px!, gap 0 0 2px 0" : "w 100%!, h 30px!, gap 0 0 3px 3px");
            pnlSubmenus.add(allGroupPanels.get(e), "w 100%!, gap 0 0 0 0");

            // Expand groups expanded from previous session
            if (FModel.getPreferences().getPrefBoolean(FPref.valueOf("SUBMENU_" + e.toString()))) {
                allGroupLabels.get(e).groupClick(e);
            }
        }

        pnlMenu.add(pnlSubmenus, "w 100%!, h 100% - " + pnlMainMenuHeight + "px!");
        if (ModernTheme.ENABLED) {
            pnlDisplay.setBackground(ModernTheme.BG);
        } else {
            pnlDisplay.setBackground(l00.alphaColor(100));
        }
    }

    /** @return {@link javax.swing.JPanel} */
    public JPanel getPnlMenu() {
        return pnlMenu;
    }

    public void setSidebarVisible(final boolean visible) {
        if (pnlMenu.isVisible() != visible) {
            pnlMenu.setVisible(visible);
            final JPanel content = FView.SINGLETON_INSTANCE.getPnlInsets();
            content.revalidate();
            content.repaint();
        }
    }

    /** @return {@link javax.swing.JPanel} */
    public PnlDisplay getPnlDisplay() {
        return pnlDisplay;
    }

    /** @return {@link forge.toolbox.FScrollPanel} */
    public FScrollPanel getPnlSubmenus() {
        return pnlSubmenus;
    }

    /**
     * 
     * @return Map<EMenuItem, FLabel>
     */
    public Map<EDocID, LblMenuItem> getAllSubmenuLabels() {
        return allSubmenuLabels;
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#instantiate()
     */
    @Override
    public void instantiate() {

    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#populate()
     */
    @Override
    public void populate() {
        JPanel pnl = FView.SINGLETON_INSTANCE.getPnlInsets();
        pnl.setBorder(null);
        pnl.setLayout(new MigLayout("insets 0, gap 0, fill, hidemode 3"));

        pnl.add(pnlMenu, "w 205px!, h 100%!");
        pnl.add(pnlDisplay, "wmin 0, grow, push");
    }

    /** */
    public class PnlDisplay extends SkinnedPanel implements ILocalRepaint {
        /** Constructor. */
        public PnlDisplay() {
            this.setOpaque(false);
        }

        @Override
        public void repaintSelf() {
            final Dimension d = this.getSize();
            repaint(0, 0, d.width, d.height);
        }

        @Override
        public void paintComponent(Graphics g) {
            super.paintComponent(g);
            final Graphics2D g2d = (Graphics2D) g.create();

            g2d.setColor(this.getBackground());
            g2d.fillRect(0, 0, getWidth(), getHeight());

            g2d.dispose();
        }
    }

    /** The app's name set as a wordmark, with a small gold mark: replaces the big skin logo in the modern UI. */
    private static class Wordmark extends JLabel {
        @Override
        protected void paintComponent(final Graphics g) {
            final Graphics2D g2 = ModernTheme.smooth(g.create());
            final int h = getHeight();
            final int s = 34;
            final int x = 20;
            final int y = (h - s) / 2;
            g2.setPaint(new java.awt.GradientPaint(x, y, ModernTheme.ACCENT_HI, x + s, y + s, ModernTheme.ACCENT_LO));
            g2.fill(new java.awt.geom.RoundRectangle2D.Double(x, y, s, s, 10, 10));
            // an anvil silhouette
            g2.setColor(ModernTheme.ON_ACCENT);
            final double u = s / 34.0;
            final java.awt.geom.Path2D.Double anvil = new java.awt.geom.Path2D.Double();
            anvil.moveTo(x + 5 * u, y + 11 * u);
            anvil.lineTo(x + 29 * u, y + 11 * u);
            anvil.lineTo(x + 29 * u, y + 15 * u);
            anvil.lineTo(x + 22 * u, y + 17 * u);
            anvil.lineTo(x + 21 * u, y + 21 * u);
            anvil.lineTo(x + 25 * u, y + 25 * u);
            anvil.lineTo(x + 9 * u, y + 25 * u);
            anvil.lineTo(x + 13 * u, y + 21 * u);
            anvil.lineTo(x + 12 * u, y + 17 * u);
            anvil.lineTo(x + 8 * u, y + 15 * u);
            anvil.closePath();
            g2.fill(anvil);
            g2.setFont(FSkin.getBoldFont(22).getBaseFont());
            final java.awt.FontMetrics fm = g2.getFontMetrics();
            g2.setColor(ModernTheme.TEXT);
            g2.drawString("Forge", x + s + 12, (h - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    private class PnlMenu extends JPanel {
        private final SkinColor d80 = clrTheme.stepColor(-80);

        public PnlMenu() {
            this.setLayout(new MigLayout("insets 0, gap 0, wrap, hidemode 3"));
            this.setOpaque(false);
        }

        @Override
        public void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (ModernTheme.ENABLED) {
                g.setColor(ModernTheme.SURFACE);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(ModernTheme.LINE);
                g.fillRect(getWidth() - 1, 0, 1, getHeight());
                return;
            }
            final LblMenuItem lblSelected = CHomeUI.SINGLETON_INSTANCE.getLblSelected();
            final FScrollPanel scrollPanel = VHomeUI.SINGLETON_INSTANCE.getPnlSubmenus();
            final Graphics2D g2d = (Graphics2D) g.create();
            final int w = getWidth();
            int y1 = 0;
            int y2 = 0;
            int h1 = getHeight();
            int h2 = 0;
            
            if (lblSelected != null && lblSelected.isShowing()) {
                int scrollPanelTop = scrollPanel.getY();
                int labelTop = lblSelected.getY() + lblSelected.getParent().getY() + scrollPanelTop - scrollPanel.getVerticalScrollBar().getValue();
                y2 = labelTop + lblSelected.getHeight();

                //ensure clipped to scroll panel
                if (y2 > scrollPanelTop) {
                    if (labelTop < scrollPanelTop) {
                        labelTop = scrollPanelTop;
                    }
                    h2 = h1 - y2;
                    h1 = labelTop - y1;
                }
            }

            FSkin.setGraphicsColor(g2d, l00);
            g2d.fillRect(0, y1, w, h1);
            if (h2 > 0) {
                g2d.fillRect(0, y2, w, h2);
            }
            
            int x = w - 8;
            FSkin.setGraphicsGradientPaint(g2d, x, 0, l00, w, 0, d80);
            g2d.fillRect(x, y1, w, h1);
            if (h2 > 0) {
                g2d.fillRect(x, y2, w, h2);
            }

            g2d.dispose();
        }
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#onSwitching(forge.gui.framework.FScreen)
     */
    @Override
    public boolean onSwitching(FScreen fromScreen, FScreen toScreen) {
        return true;
    }

    /* (non-Javadoc)
     * @see forge.gui.framework.IVTopLevelUI#onClosing(forge.gui.control.FControl.Screens)
     */
    @Override
    public boolean onClosing(FScreen screen) {
        Singletons.getControl().exitForge();
        return false; //don't allow closing Home tab
    }
}
