package forge.gui.framework;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;

import javax.swing.border.EmptyBorder;

import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinnedLabel;

/**
 * The tab label object in drag layout.
 * No modification should be necessary to this object.
 * Simply call the constructor with a title string argument.
 */
@SuppressWarnings("serial")
public final class DragTab extends SkinnedLabel implements ILocalRepaint {
    private boolean selected = false;
    private boolean hidden = false;
    private int priority = 10;
    private float flashIntensity = 0f;

    /**
     * The tab label object in drag layout.
     * No modification should be necessary to this object.
     * Simply call the constructor with a title string argument.
     * 
     * @param title0 &emsp; {java.lang.String}
     */
    public DragTab(final String title0) {
        super(title0);
        setToolTipText(title0);
        setOpaque(false);
        setSelected(false);
        setBorder(new EmptyBorder(2, 5, 2, 5));
        this.setForeground(FSkin.getColor(FSkin.Colors.CLR_TEXT));
        if (forge.toolbox.ModernTheme.ENABLED) {
            setBorder(new EmptyBorder(2, 10, 2, 10));
            setFont(FSkin.getBoldFont(13));
        }

        this.addMouseListener(SRearrangingUtil.getRearrangeClickEvent());
        this.addMouseMotionListener(SRearrangingUtil.getRearrangeDragEvent());
    }

    /** @param isSelected0 &emsp; boolean */
    public void setSelected(final boolean isSelected0) {
        selected = isSelected0;
        repaintSelf();
    }

    /** True when this is the active tab in its DragCell. */
    public boolean isSelected() {
        return selected;
    }

    /** Hidden tabs remain in the layout but cannot be selected or offered in overflow. */
    public boolean isHidden() {
        return hidden;
    }

    /** Refresh the parent cell after changing the hidden state of related tabs. */
    public void setHidden(final boolean hidden0) {
        hidden = hidden0;
        setVisible(!hidden);
    }

    /** Decreases display priority of this tab in relation to its siblings in an overflow case. */
    public void priorityDecrease() {
        priority++;
    }

    /** Sets this tab as first to be displayed if siblings overflow. */
    public void priorityOne() {
        priority = 1;
    }

    /**
     * Returns display priority of this tab in relation to its siblings in an overflow case.
     * @return int
     */
    public int getPriority() {
        return priority;
    }

    // There should be no need for this method.
    @SuppressWarnings("unused")
    private void setPriority() {
        // Intentionally empty.
    }

    /** Sets the red flash overlay intensity (0..1) and repaints. */
    public void setFlashIntensity(final float intensity) {
        flashIntensity = Math.max(0f, Math.min(1f, intensity));
        repaintSelf();
    }

    @Override
    public void repaintSelf() {
        final Dimension d = DragTab.this.getSize();
        repaint(0, 0, d.width, d.height);
    }

    @Override
    public void paintComponent(final Graphics g) {
        if (forge.toolbox.ModernTheme.ENABLED) {
            final java.awt.Graphics2D g2 = forge.toolbox.ModernTheme.smooth(g.create());
            final int w = getWidth();
            final int h = getHeight();
            if (selected) {
                forge.toolbox.ModernTheme.fillRound(g2, forge.toolbox.ModernTheme.SURFACE, 0, 0, w, h + 8, 6);
                forge.toolbox.ModernTheme.fillRound(g2, forge.toolbox.ModernTheme.ACCENT, 8, h - 2, w - 16, 2, 1);
            }
            if (flashIntensity > 0f) {
                g2.setColor(new Color(1f, 0.2f, 0.2f, flashIntensity * 0.8f));
                g2.fillRoundRect(0, 0, w, h + 8, 12, 12);
            }
            g2.dispose();
            setForeground(selected ? forge.toolbox.ModernTheme.TEXT : forge.toolbox.ModernTheme.TEXT_DIM);
            super.paintComponent(g);
            return;
        }
        if (!selected) {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_INACTIVE));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() * 2, 6, 6);
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_BORDERS));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() * 2, 6, 6);
        }
        else {
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_ACTIVE));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() * 2, 6, 6);
            FSkin.setGraphicsColor(g, FSkin.getColor(FSkin.Colors.CLR_BORDERS));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() * 2, 6, 6);
        }

        if (flashIntensity > 0f) {
            g.setColor(new Color(1f, 0f, 0f, flashIntensity));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() * 2, 6, 6);
        }

        super.paintComponent(g);
    }
}
