package lostfound.ui;

import javax.swing.border.AbstractBorder;
import javax.swing.*;
import java.awt.*;

/** Buttons and labels draw their background before Swing draws their text. */
final class RoundedBorder extends AbstractBorder {
    private final Color background;
    private final Color outline;
    private final int padding;

    RoundedBorder(Color background, Color outline, int padding) {
        this.background = background;
        this.outline = outline;
        this.padding = padding;
    }

    /** Insets reserve space between the outline and the component's contents. */
    @Override
    public Insets getBorderInsets(Component component) {
        return new Insets(padding, padding, padding, padding);
    }

    @Override
    public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
        // Work on a copy so colors and rendering hints do not affect other Swing painting.
        Graphics2D drawing = (Graphics2D) graphics.create();
        drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        drawing.setColor(background);
        // Buttons and badges already fill before drawing text; filling here would cover it.
        if (!(component instanceof JButton) && !(component instanceof JLabel)) {
            drawing.fillRoundRect(x, y, width - 1, height - 1, 10, 10);
        }
        drawing.setColor(outline);
        drawing.drawRoundRect(x, y, width - 1, height - 1, 10, 10);
        drawing.dispose();
    }
    /** Called by custom button/label painters before they draw their text. */
    void paintBackground(Component component, Graphics graphics) {
        Graphics2D drawing = (Graphics2D) graphics.create();
        drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        drawing.setColor(background);
        drawing.fillRoundRect(0, 0, component.getWidth() - 1, component.getHeight() - 1, 10, 10);
        drawing.dispose();
    }
}


