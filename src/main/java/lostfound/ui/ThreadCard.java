package lostfound.ui;

import lostfound.enums.ItemTag;
import lostfound.model.DiscussionThread;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Displays one backend snapshot; the window supplies the details action. */
final class ThreadCard extends JPanel {
    static final int CARD_MIN_HEIGHT = 370;

    ThreadCard(DiscussionThread thread, Runnable openDetails, Runnable openReplies) {
        super(new BorderLayout(0, 12));
        setOpaque(false);
        setBorder(new RoundedBorder(Color.WHITE, UiStyle.BORDER, 14));
        add(imageLabel(thread.getImagePath()), BorderLayout.NORTH);

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        boolean lost = thread.getThreadType() == lostfound.enums.ThreadType.LOST;
        JLabel type = badge(thread.getThreadType().name(),
                new Color(lost ? 0xFCE8D8 : 0xDCFCE7),
                new Color(lost ? 0x9A3412 : 0x166534));
        text.add(type);
        text.add(Box.createVerticalStrut(8));
        JLabel title = label(thread.getTitle());
        title.setFont(new Font("SansSerif", Font.BOLD, 19));
        title.setForeground(UiStyle.BLUE);
        text.add(title);
        text.add(Box.createVerticalStrut(10));
        JLabel location = label("Location: " + thread.getLocation());
        location.setForeground(new Color(0x64748B));
        text.add(location);
        text.add(Box.createVerticalStrut(6));
        JLabel date = label("Date: " + thread.getEventTime().toLocalDate());
        date.setForeground(new Color(0x64748B));
        text.add(date);
        text.add(Box.createVerticalStrut(8));
        JPanel tagLabels = new JPanel(new GridLayout(0, 1, 0, 4));
        for (ItemTag tag : ItemTag.values()) {
            if (thread.getTags().contains(tag)) {
                String name;
                if (tag == ItemTag.ELECTRONICS) name = "Electronics";
                else if (tag == ItemTag.STUDENT_ID_CARD) name = "Student ID Card";
                else name = "Daily Item";
                JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                row.add(badge(name, new Color(0xEDF2F7), UiStyle.BLUE));
                tagLabels.add(row);
            }
        }
        tagLabels.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(tagLabels);
        add(text, BorderLayout.CENTER);

        JButton details = new JButton("View Details");
        UiStyle.button(details, true);
        details.addActionListener(e -> openDetails.run());
        JPanel footer = new JPanel(new BorderLayout(0, 10));
        JSeparator divider = new JSeparator();
        divider.setForeground(UiStyle.BORDER);
        footer.add(divider, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new GridLayout(1, 2, 8, 0));
        buttons.add(details);
        JButton reply = new JButton("Reply");
        UiStyle.button(reply, true);
        reply.addActionListener(e -> openReplies.run());
        buttons.add(reply);
        footer.add(buttons, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);

        int contentHeight = super.getPreferredSize().height;
        setPreferredSize(new Dimension(290, Math.max(CARD_MIN_HEIGHT, contentHeight)));
    }

    private JLabel label(String text) {
        JLabel label = new JLabel();
        label.setText(text);
        label.putClientProperty("html.disable", true);
        label.setToolTipText(text);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JLabel badge(String text, Color background, Color foreground) {
        JLabel badge = label(text);
        badge.setUI(new javax.swing.plaf.basic.BasicLabelUI() {
            @Override
            public void paint(Graphics graphics, JComponent component) {
                ((RoundedBorder) component.getBorder()).paintBackground(component, graphics);
                super.paint(graphics, component);
            }
        });
        badge.setHorizontalAlignment(SwingConstants.CENTER);
        badge.setForeground(foreground);
        badge.setBorder(new RoundedBorder(background, background, 4));
        badge.setMaximumSize(badge.getPreferredSize());
        return badge;
    }

    private JLabel imageLabel(String path) {
        JLabel label = new JLabel("No image available", SwingConstants.CENTER);
        label.setPreferredSize(new Dimension(260, 145));
        label.setOpaque(true);
        label.setBackground(new Color(0xF5F7FA));
        label.setForeground(new Color(0x64748B));
        try {
            BufferedImage image = ImageIO.read(new File(path));
            if (image != null) {
                double scale = Math.min(260.0 / image.getWidth(), 145.0 / image.getHeight());
                label.setIcon(new ImageIcon(image.getScaledInstance(
                        Math.max(1, (int) (image.getWidth() * scale)),
                        Math.max(1, (int) (image.getHeight() * scale)), Image.SCALE_SMOOTH)));
                label.setText("");
            }
        } catch (IOException | SecurityException error) {
            // Saved image paths may point to files that have since been moved.
        }
        return label;
    }
}




