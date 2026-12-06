package forge.toolbox;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicComboBoxUI;

/**
 * Look of plain {@link javax.swing.JComboBox}es in the modern theme: rounded dark field,
 * chevron instead of an arrow button. {@link FComboBox} has its own delegate.
 */
public class ModernComboBoxUI extends BasicComboBoxUI {
    public static ComponentUI createUI(final JComponent c) {
        return new ModernComboBoxUI();
    }

    @Override
    public void installUI(final JComponent c) {
        super.installUI(c);
        comboBox.setOpaque(false);
        comboBox.setBorder(new ModernTheme.FieldBorder(2, 8, 2, 4));
        comboBox.setBackground(new Color(0x111720));
        comboBox.setForeground(ModernTheme.TEXT);
    }

    @Override
    protected JButton createArrowButton() {
        final JButton b = new JButton() {
            @Override
            protected void paintComponent(final Graphics g) {
                final Graphics2D g2 = ModernTheme.smooth(g.create());
                ModernTheme.drawChevronDown(g2, comboBox.isEnabled() ? ModernTheme.TEXT_DIM : ModernTheme.TEXT_FAINT, getWidth() / 2.0 - 2, getHeight() / 2.0, 4);
                g2.dispose();
            }
        };
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        b.setFocusable(false);
        return b;
    }

    @Override
    public void paint(final Graphics g, final JComponent c) {
        ModernTheme.paintFieldBackground(c, g);
        super.paint(g, c);
    }

    @Override
    public void paintCurrentValueBackground(final Graphics g, final Rectangle bounds, final boolean hasFocus) {
        // the rounded field is the background
    }

    @Override
    protected Insets getInsets() {
        return comboBox.getInsets();
    }

    @Override
    public void paintCurrentValue(final Graphics g, final Rectangle bounds, final boolean hasFocus) {
        final java.awt.Component r = comboBox.getRenderer().getListCellRendererComponent(listBox, comboBox.getSelectedItem(), -1, false, false);
        r.setFont(comboBox.getFont());
        r.setForeground(comboBox.isEnabled() ? ModernTheme.TEXT : ModernTheme.TEXT_FAINT);
        if (r instanceof JComponent) {
            ((JComponent) r).setOpaque(false);
        }
        currentValuePane.paintComponent(g, r, comboBox, bounds.x, bounds.y, bounds.width, bounds.height, false);
    }
}
