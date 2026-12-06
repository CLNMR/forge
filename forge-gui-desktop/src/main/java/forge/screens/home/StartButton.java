package forge.screens.home;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;

import javax.swing.SwingUtilities;
import javax.swing.border.Border;

import forge.localinstance.skin.FSkinProp;
import forge.toolbox.FSkin;
import forge.toolbox.FSkin.SkinnedButton;
import forge.toolbox.ModernTheme;
import forge.util.Localizer;

@SuppressWarnings("serial")
public class StartButton extends SkinnedButton {
    public StartButton() {
        setOpaque(false);
        setContentAreaFilled(false);
        setBorder((Border)null);
        setBorderPainted(false);
        setRolloverEnabled(true);
        setFocusPainted(false);
        if (ModernTheme.ENABLED) {
            setText(Localizer.getInstance().getMessage("lblStart"));
            setFont(FSkin.getBoldFont(18));
        } else {
            setRolloverIcon(FSkin.getIcon(FSkinProp.IMG_BTN_START_OVER));
            setIcon(FSkin.getIcon(FSkinProp.IMG_BTN_START_UP));
            setPressedIcon(FSkin.getIcon(FSkinProp.IMG_BTN_START_DOWN));
        }
        // Accessible name.
        this.getAccessibleContext().setAccessibleName("Start game");
        addFocusListener(new FocusListener() {
            @Override
            public void focusLost(FocusEvent arg0) {
                if (!ModernTheme.ENABLED) {
                    setIcon(FSkin.getIcon(FSkinProp.IMG_BTN_START_UP));
                }
                repaint();
            }

            @Override
            public void focusGained(FocusEvent arg0) {
                if (!ModernTheme.ENABLED) {
                    setIcon(FSkin.getIcon(FSkinProp.IMG_BTN_START_OVER));
                }
                repaint();
            }
        });

        addActionListener(e -> {
            setEnabled(false);

            // ensure the click action can resolve before we allow the button to be clicked again
            SwingUtilities.invokeLater(() -> setEnabled(true));
        });
    }

    @Override
    public Dimension getPreferredSize() {
        return ModernTheme.ENABLED ? new Dimension(180, 48) : super.getPreferredSize();
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(final Graphics g) {
        if (!ModernTheme.ENABLED) {
            super.paintComponent(g);
            return;
        }
        final ModernTheme.State st = getModel().isPressed() ? ModernTheme.State.PRESSED
                : getModel().isRollover() ? ModernTheme.State.HOVER : ModernTheme.State.NORMAL;
        ModernTheme.paintButton(g, getWidth(), getHeight(), st, true, isFocusOwner());
        final Graphics2D g2 = ModernTheme.smooth(g.create());
        ModernTheme.drawCentered(g2, getText(), getFont(), ModernTheme.ON_ACCENT, getWidth(), getHeight() + (st == ModernTheme.State.PRESSED ? 2 : 0));
        g2.dispose();
    }
}
