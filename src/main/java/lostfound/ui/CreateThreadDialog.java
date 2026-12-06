package lostfound.ui;

import lostfound.enums.ThreadType;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;


final class CreateThreadDialog extends JDialog {
    private final MainWindow owner;
    private final ThreadService service;
    private final JComboBox<String> type = new JComboBox<>(new String[]{"Lost", "Found"});
    private final TagPanel tags = new TagPanel();
    private final JTextField title = new JTextField();
    private final JTextField location = new JTextField();
    private final EventDatePanel date = new EventDatePanel();
    private final JTextField image = new JTextField();
    private final JTextArea description = new JTextArea(6, 40);

    CreateThreadDialog(MainWindow owner, ThreadService service) {
        super(owner, "New Thread", true);
        this.owner = owner;
        this.service = service;
        JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
        fields.add(new JLabel("Type")); fields.add(type);
        fields.add(new JLabel("Title")); fields.add(title);
        fields.add(new JLabel("Location")); fields.add(location);
        fields.add(new JLabel("Event Date (Beijing)")); fields.add(date);
        fields.add(new JLabel("Image (required: JPG/JPEG/PNG)")); fields.add(image);
        JButton choose = new JButton("Choose Image");
        choose.addActionListener(e -> chooseImage());
        fields.add(choose); fields.add(tags);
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
        UiStyle.button(submit, true);
        UiStyle.window(getRootPane());
        pack();
        setLocationRelativeTo(owner);
    }

    private void chooseImage() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            image.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void submitThread() {
        try {
            service.createThread(title.getText(), description.getText(),
                    type.getSelectedIndex() == 0 ? ThreadType.LOST : ThreadType.FOUND,
                    location.getText(), date.selectedDateTime(),
                    image.getText(), tags.selectedTags());
            owner.refreshThreadList();
            dispose();
        } catch (Exception error) {
            JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot create thread",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}

