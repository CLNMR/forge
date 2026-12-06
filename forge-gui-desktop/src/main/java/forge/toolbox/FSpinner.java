package forge.toolbox;

import java.awt.Insets;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.text.NumberFormatter;

import forge.toolbox.FSkin.SkinnedSpinner;

/**
 * A custom instance of JSpinner using Forge skin properties.  Only numeric
 * integer spinners are implemented, since that's all we've needed so far.
 *
 */
@SuppressWarnings("serial")
public class FSpinner extends SkinnedSpinner {
    public static class Builder {
        //========== Default values for FTextField are set here.
        private int    initialValue = 0;
        private int    minValue = 0;
        private int    maxValue = Integer.MAX_VALUE;
        private String toolTip;

        public FSpinner build() { return new FSpinner(this); }

        public Builder initialValue(final int i0) { initialValue = i0; return this; }
        public Builder minValue(final int i0)     { minValue = i0; return this; }
        public Builder maxValue(final int i0)     { maxValue = i0; return this; }
    }

    private FSpinner(final Builder builder) {
        this.setOpaque(false);

        this.setModel(new SpinnerNumberModel(builder.initialValue, builder.minValue, builder.maxValue, 1));
        this.setEditor(new JSpinner.NumberEditor(this, "##"));
        final JFormattedTextField txt = this.getTextField();
        ((NumberFormatter)txt.getFormatter()).setAllowsInvalid(false);
        this.setForeground(FSkin.getColor(FSkin.Colors.CLR_TEXT));
        this.setBackground(FSkin.getColor(FSkin.Colors.CLR_THEME2));
        this.setCaretColor(FSkin.getColor(FSkin.Colors.CLR_TEXT));
        txt.setMargin(new Insets(5, 5, 5, 5));
        txt.setOpaque(true);
        if (ModernTheme.ENABLED) {
            txt.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 8, 2, 4));
            txt.setBackground(new java.awt.Color(0x111720));
            txt.setForeground(ModernTheme.TEXT);
            this.setBorder(javax.swing.BorderFactory.createLineBorder(ModernTheme.LINE_STRONG));
            for (final java.awt.Component c : getComponents()) {
                if (c instanceof javax.swing.JButton) {
                    final javax.swing.JButton b = (javax.swing.JButton) c;
                    b.setBackground(ModernTheme.SURFACE_2);
                    b.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 1, 0, 0, ModernTheme.LINE));
                }
            }
        }

        this.setToolTipText(builder.toolTip);
        this.setFocusable(true);
    }
}
