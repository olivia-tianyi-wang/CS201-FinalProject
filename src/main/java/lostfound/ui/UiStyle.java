package lostfound.ui;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** A few shared defaults keep the standard Swing controls consistent. */
public final class UiStyle {
    static final Color BLUE = new Color(0x012169);
    static final Color BORDER = new Color(0xE2E8F0);
    private static final DateTimeFormatter POSTED_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** Uses the saved creation time everywhere a post is shown. */
    static JLabel postedTime(LocalDateTime time) {
        JLabel label = new JLabel("Posted: " + time.format(POSTED_TIME));
        label.setFont(label.getFont().deriveFont(12f));
        label.setForeground(new Color(0x64748B));
        // Leave a little room for font rendering at different display scales.
        Dimension size = label.getPreferredSize();
        Dimension displaySize = new Dimension(size.width + 12, size.height);
        label.setPreferredSize(displaySize);
        label.setMaximumSize(displaySize);
        return label;
    }

    /** Sets shared Swing defaults before the application's controls are constructed. */
    public static void install() {
        try {
            // The bundled Metal look and feel keeps controls consistent across computers.
            UIManager.setLookAndFeel("javax.swing.plaf.metal.MetalLookAndFeel");
        } catch (Exception error) {
            throw new IllegalStateException("Cannot initialize Swing appearance.", error);
        }
        UIManager.put("Button.gradient", null);
        UIManager.put("CheckBox.gradient", null);
        String[] fonts = {"Label", "Button", "TextField", "TextArea", "ComboBox",
                "CheckBox", "List", "Tree", "OptionPane"};
        for (String control : fonts) {
            UIManager.put(control + ".font", new Font("SansSerif", Font.PLAIN, 14));
            UIManager.put(control + ".foreground", new Color(0x202124));
            UIManager.put(control + ".background", Color.WHITE);
        }
        UIManager.put("Panel.background", Color.WHITE);
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("ComboBox.buttonBackground", Color.WHITE);
        UIManager.put("List.selectionBackground", BLUE);
        UIManager.put("List.selectionForeground", Color.WHITE);
        UIManager.put("Tree.selectionBackground", BLUE);
        UIManager.put("Tree.selectionForeground", Color.WHITE);
        // A compound border combines the outer outline with inner space around the text.
        Border inputBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(6, 8, 6, 8));
        UIManager.put("TextField.border", inputBorder);
        UIManager.put("TextArea.border", inputBorder);
        UIManager.put("ScrollPane.border", BorderFactory.createLineBorder(BORDER));
    }

    /** Applies the shared button drawing; primary selects the filled blue appearance. */
    static void button(JButton button, boolean primary) {
        button.setBackground(primary ? BLUE : Color.WHITE);
        button.setForeground(primary ? Color.WHITE : BLUE);
        button.setFocusPainted(false);
        // Override only painting, leaving Swing's existing button events and model in place.
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI() {
            @Override
            public void paint(Graphics graphics, JComponent component) {
                ((RoundedBorder) component.getBorder()).paintBackground(component, graphics);
                super.paint(graphics, component);
            }

            @Override
            protected void paintText(Graphics graphics, JComponent component, Rectangle textRect, String text) {
                if (component.isEnabled()) {
                    super.paintText(graphics, component, textRect, text);
                } else {
                    graphics.setColor(new Color(0x94A3B8));
                    graphics.drawString(text, textRect.x, textRect.y + graphics.getFontMetrics().getAscent());
                }
            }
        });
        // RoundedBorder supplies the fill, so Swing should not add a rectangular background.
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorder(new RoundedBorder(primary ? BLUE : Color.WHITE,
                primary ? BLUE : BORDER, 10));
    }

    /** Adds shared outer padding and spacing to a frame or dialog's content pane. */
    static void window(JRootPane root) {
        root.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        root.getContentPane().setBackground(Color.WHITE);
        if (root.getContentPane().getLayout() instanceof BorderLayout) {
            BorderLayout layout = (BorderLayout) root.getContentPane().getLayout();
            layout.setHgap(12);
            layout.setVgap(16);
        }
    }
}



