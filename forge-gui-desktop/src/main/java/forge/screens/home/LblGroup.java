package forge.screens.home;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import forge.gui.framework.ILocalRepaint;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.toolbox.FSkin;
import forge.toolbox.ModernTheme;
import forge.toolbox.FSkin.SkinColor;
import forge.toolbox.FSkin.SkinnedLabel;

/** 
 * Custom JLabel for title of menu item groups.
 * Handles repainting and listening for hover and click events.
 */
@SuppressWarnings("serial")
public class LblGroup extends SkinnedLabel implements ILocalRepaint {
    private static final boolean isCompactMenu = FModel.getPreferences().getPrefBoolean(FPref.UI_COMPACT_MAIN_MENU);
    private static EMenuGroup activeMenuGroup = null;
        
    private boolean hovered = false;
    private EMenuGroup group;

    private final SkinColor clrTheme = FSkin.getColor(FSkin.Colors.CLR_THEME);
    private final SkinColor l20 = clrTheme.stepColor(20);
    private final SkinColor l25 = clrTheme.stepColor(25);
    private final SkinColor l40 = clrTheme.stepColor(40);
    private final SkinColor d20 = clrTheme.stepColor(-20);
    private final SkinColor d80 = clrTheme.stepColor(-80);

    /** 
     * Custom JLabel for title of menu item groups.
     * Handles repainting and listening for hover and click events.
     * 
     * @param e0 {@link forge.screens.home.EMenuGroup}
     */
    public LblGroup(final EMenuGroup e0) {
        super("  " + e0.getTitle());

        this.setFont(FSkin.getRelativeBoldFont(14));
        this.setForeground(FSkin.getColor(FSkin.Colors.CLR_TEXT));
        if (ModernTheme.ENABLED) {
            setText(e0.getTitle());
            setFont(FSkin.getRelativeBoldFont(13));
            setBorder(new javax.swing.border.EmptyBorder(0, 18, 0, 10));
        }
        this.group = e0;

        this.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent evt) {
                groupClick(e0);
            }

            @Override
            public void mouseEntered(final MouseEvent e) {
                hovered = true;
                repaintSelf();
            }

            @Override
            public void mouseExited(final MouseEvent e) {
                hovered = false;
                repaintSelf();
            }
        });
    }

    /**
     * Handler for click on group title.
     * @param menuGroup {@link forge.screens.home.EMenuGroup}
     */
    public void groupClick(final EMenuGroup menuGroup) {
        toggleMenuGroupCollapseState(menuGroup);
    }
    
    private void toggleMenuGroupCollapseState(final EMenuGroup menuGroup) {
        if (isCompactMenu) {
            if (menuGroup != activeMenuGroup) {
                if (activeMenuGroup != null) {
                    setMenuGroupCollapseState(activeMenuGroup);
                }
                setMenuGroupCollapseState(menuGroup);       
                activeMenuGroup = menuGroup;
            }
        } else {
            setMenuGroupCollapseState(menuGroup);
            activeMenuGroup = menuGroup;
        }        
    }
    
    private void setMenuGroupCollapseState(final EMenuGroup e0) {
        final Component[] menuObjects = this.getParent().getComponents();

        // Toggle label items in this group
        for (final Component c : menuObjects) {
            if (c.getName() != null && c.getName().equals(e0.toString())) {
                if (c.isVisible()) {
                    c.setVisible(false);
                    FModel.getPreferences().setPref(
                            FPref.valueOf("SUBMENU_" + e0.toString()), "false");
                }
                else {
                    c.setVisible(true);
                    FModel.getPreferences().setPref(
                            FPref.valueOf("SUBMENU_" + e0.toString()), "true");
                }

                FModel.getPreferences().save();
                repaint();
                break;
            }
        }
    }

    @Override
    public void repaintSelf() {
        final Dimension d = this.getSize();
        repaint(0, 0, d.width, d.height);
    }

    private boolean isExpanded() {
        if (getParent() == null) {
            return false;
        }
        for (final Component c : getParent().getComponents()) {
            if (c.getName() != null && c.getName().equals(group.toString())) {
                return c.isVisible();
            }
        }
        return false;
    }

    @Override
    public void paintComponent(Graphics g) {
        if (ModernTheme.ENABLED) {
            final Graphics2D g2 = ModernTheme.smooth(g.create());
            final int w = getWidth();
            final int h = getHeight();
            if (hovered) {
                ModernTheme.fillRound(g2, ModernTheme.SURFACE_2, 8, 2, w - 16, h - 4, 6);
            }
            // chevron: right when collapsed, down when expanded
            final boolean open = isExpanded();
            g2.setColor(hovered ? ModernTheme.TEXT : ModernTheme.TEXT_FAINT);
            g2.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            final int cx = w - 26;
            final int cy = h / 2;
            if (open) {
                g2.drawPolyline(new int[] {cx - 4, cx, cx + 4}, new int[] {cy - 2, cy + 2, cy - 2}, 3);
            } else {
                g2.drawPolyline(new int[] {cx - 2, cx + 2, cx - 2}, new int[] {cy - 4, cy, cy + 4}, 3);
            }
            g2.dispose();
            setForeground(open || hovered ? ModernTheme.TEXT : ModernTheme.TEXT_DIM);
            super.paintComponent(g);
            return;
        }
        final Graphics2D g2d = (Graphics2D) g.create();

        if (this.hovered) {
            int w = getWidth();
            int h = getHeight();

            FSkin.setGraphicsColor(g, l20);
            g.fillRect(0, 0, getWidth(), getHeight());

            FSkin.setGraphicsGradientPaint(g2d, w - 10, 0, l25, w, 0, d80);
            g2d.fillRect(w - 10, 0, w, h);

            FSkin.setGraphicsColor(g, l40);
            g2d.drawLine(0, 0, w - 6, 0);
            FSkin.setGraphicsColor(g, d20);
            g2d.drawLine(0, h - 1, w - 6, h - 1);
        }

        super.paintComponent(g);
        g2d.dispose();
    }
}
