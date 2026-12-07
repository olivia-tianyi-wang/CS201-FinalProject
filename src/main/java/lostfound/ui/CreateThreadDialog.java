package lostfound.ui;

import lostfound.enums.ThreadType;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;


/** Collects a new thread's fields; ThreadService validates and persists the result. */
final class CreateThreadDialog extends JDialog {
    private final MainWindow owner;
    private final ThreadService service;
    private final JComboBox<String> type = new JComboBox<>(new String[]{"Lost", "Found"});
    private final TagPanel tags = new TagPanel(false);
    private final JTextField title = new JTextField();
    private final JTextField location = new JTextField();
    // These are source files chosen by the user; storage copies them on submission.
    private final List<Path> attachmentPaths = new ArrayList<>();
    private final JLabel attachments = new JLabel("No attachments");
    private final JCheckBox reward = new JCheckBox("Reward offered (LOST only)");
    private final JComboBox<String> expiration = new JComboBox<>(
            new String[]{"One month from creation", "Never expires", "Custom expiration"});
    private final DateTimePanel expirationTime;
    private final JTextArea description = new JTextArea(6, 40);

    CreateThreadDialog(MainWindow owner, ThreadService service) {
        // true makes the dialog modal: its owner waits for the user to finish or close it.
        super(owner, "New Thread", true);
        this.owner = owner;
        this.service = service;
        expirationTime = new DateTimePanel(service.now().plusMonths(1));
        // Zero rows tells GridLayout to calculate rows for two label/control columns.
        JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
        fields.add(new JLabel("Type")); fields.add(type);
        fields.add(new JLabel("Title")); fields.add(title);
        JLabel locationLabel = new JLabel("Location (optional for LOST)");
        fields.add(locationLabel); fields.add(location);
        fields.add(new JLabel("Expiration")); fields.add(expiration);
        JLabel customTime = new JLabel("Custom time (Beijing)");
        fields.add(customTime); fields.add(expirationTime);
        customTime.setVisible(false);
        expirationTime.setVisible(false);
        expiration.addActionListener(e -> {
            expirationTime.setVisible(expiration.getSelectedIndex() == 2);
            customTime.setVisible(expiration.getSelectedIndex() == 2);
            // Recalculate the dialog size when the custom date controls appear or disappear.
            pack();
        });
        fields.add(new JLabel("Attachments (optional)")); fields.add(attachments);
        JButton choose = new JButton("Choose Attachments");
        choose.addActionListener(e -> chooseAttachments());
        JButton clear = new JButton("Clear Attachments");
        clear.addActionListener(e -> {
            attachmentPaths.clear();
            attachments.setText("No attachments");
        });
        fields.add(choose); fields.add(clear);
        fields.add(new JLabel("Tags")); fields.add(tags);
        fields.add(new JLabel("Reward")); fields.add(reward);
        // Clear a LOST-only choice when switching to FOUND; the model checks this too.
        type.addActionListener(e -> {
            locationLabel.setText(type.getSelectedIndex() == 0
                    ? "Location (optional for LOST)" : "Location (required for FOUND)");
            reward.setEnabled(type.getSelectedIndex() == 0);
            if (!reward.isEnabled()) reward.setSelected(false);
        });
        add(fields, BorderLayout.NORTH);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        JPanel content = new JPanel(new BorderLayout());
        content.add(new JLabel("Description"), BorderLayout.NORTH);
        content.add(new JScrollPane(description), BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);
        JButton submit = new JButton("Submit");
        submit.addActionListener(e -> submitThread());
        add(submit, BorderLayout.SOUTH);
        UiStyle.button(choose, false);
        UiStyle.button(clear, false);
        UiStyle.button(submit, true);
        UiStyle.window(getRootPane());
        pack();
        setLocationRelativeTo(owner);
    }

    /** Adds unique choices while retaining files selected during earlier chooser visits. */
    private void chooseAttachments() {
        JFileChooser chooser = new JFileChooser();
        chooser.setMultiSelectionEnabled(true);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            for (java.io.File file : chooser.getSelectedFiles()) {
                Path path = file.toPath();
                if (!attachmentPaths.contains(path)) attachmentPaths.add(path);
            }
            attachments.setText(attachmentPaths.size() + " attachment(s) selected");
        }
    }

    /** Translates UI selections into model values and keeps the form open on failure. */
    private void submitThread() {
        try {
            ThreadType threadType = type.getSelectedIndex() == 0 ? ThreadType.LOST : ThreadType.FOUND;
            // The default overload computes one month from the actual creation timestamp.
            if (expiration.getSelectedIndex() == 0) {
                service.createThread(title.getText(), description.getText(), threadType,
                        location.getText(), attachmentPaths, tags.selectedTags(), reward.isSelected());
            } else {
                java.time.LocalDateTime expires = expiration.getSelectedIndex() == 1
                        ? null : expirationTime.selectedTime();
                service.createThread(title.getText(), description.getText(), threadType,
                        location.getText(), attachmentPaths, tags.selectedTags(), expires, reward.isSelected());
            }
            // Refresh and close only after the service has successfully saved the thread.
            owner.refreshThreadList();
            dispose();
        } catch (Exception error) {
            JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot create thread",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}

