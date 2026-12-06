package lostfound.ui;

import lostfound.enums.ThreadType;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;


final class CreateThreadDialog extends JDialog {
    private final MainWindow owner;
    private final ThreadService service;
    private final JComboBox<String> type = new JComboBox<>(new String[]{"Lost", "Found"});
    private final TagPanel tags = new TagPanel(false);
    private final JTextField title = new JTextField();
    private final JTextField location = new JTextField();
    private final List<Path> attachmentPaths = new ArrayList<>();
    private final JLabel attachments = new JLabel("No attachments");
    private final JCheckBox reward = new JCheckBox("Reward offered (LOST only)");
    private final JComboBox<String> expiration = new JComboBox<>(
            new String[]{"One month from creation", "Never expires", "Custom expiration"});
    private final DateTimePanel expirationTime;
    private final JTextArea description = new JTextArea(6, 40);

    CreateThreadDialog(MainWindow owner, ThreadService service) {
        super(owner, "New Thread", true);
        this.owner = owner;
        this.service = service;
        expirationTime = new DateTimePanel(service.now().plusMonths(1));
        JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
        fields.add(new JLabel("Type")); fields.add(type);
        fields.add(new JLabel("Title")); fields.add(title);
        fields.add(new JLabel("Location")); fields.add(location);
        fields.add(new JLabel("Expiration")); fields.add(expiration);
        JLabel customTime = new JLabel("Custom time (Beijing)");
        fields.add(customTime); fields.add(expirationTime);
        customTime.setVisible(false);
        expirationTime.setVisible(false);
        expiration.addActionListener(e -> {
            expirationTime.setVisible(expiration.getSelectedIndex() == 2);
            customTime.setVisible(expiration.getSelectedIndex() == 2);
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
        type.addActionListener(e -> {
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

    private void submitThread() {
        try {
            ThreadType threadType = type.getSelectedIndex() == 0 ? ThreadType.LOST : ThreadType.FOUND;
            if (expiration.getSelectedIndex() == 0) {
                service.createThread(title.getText(), description.getText(), threadType,
                        location.getText(), attachmentPaths, tags.selectedTags(), reward.isSelected());
            } else {
                java.time.LocalDateTime expires = expiration.getSelectedIndex() == 1
                        ? null : expirationTime.selectedTime();
                service.createThread(title.getText(), description.getText(), threadType,
                        location.getText(), attachmentPaths, tags.selectedTags(), expires, reward.isSelected());
            }
            owner.refreshThreadList();
            dispose();
        } catch (Exception error) {
            JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot create thread",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}

