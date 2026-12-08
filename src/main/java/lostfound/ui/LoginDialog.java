package lostfound.ui;

import javax.swing.*;
import java.awt.*;

/** Collects a NetID and display name for UserService.signIn; no password is stored. */
public final class LoginDialog {
    private LoginDialog() { }

    /** Returns filled NetID/name fields, or null when the user cancels or closes the dialog. */
    public static String[] showLogin() {
        JDialog dialog = new JDialog((Frame) null, "DKU | Lost & Found", true);
        String[] identity = new String[2];
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(32, 28, 20, 28));
        JLabel title = new JLabel("DKU | Lost & Found");
        title.setFont(new Font("SansSerif", Font.BOLD, 29));
        title.setForeground(UiStyle.BLUE);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel subtitle = new JLabel("Sign in with your NetID");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 18));
        subtitle.setForeground(Color.GRAY);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(title);
        panel.add(Box.createVerticalStrut(12));
        panel.add(subtitle);
        panel.add(Box.createVerticalStrut(48));
        JPanel form = new JPanel(new BorderLayout(0, 12));
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 10));
        JTextField input = inputField("Enter your NetID");
        JTextField name = inputField("Enter your name");
        for (String label : new String[]{"NetID", "Name"}) {
            JLabel heading = new JLabel(label);
            heading.setFont(new Font("SansSerif", Font.BOLD, 18));
            fields.add(heading);
            fields.add(label.equals("NetID") ? input : name);
        }
        form.add(fields, BorderLayout.CENTER);
        JButton login = new JButton("Log In");
        UiStyle.button(login, true);
        login.setFont(new Font("SansSerif", Font.BOLD, 18));
        login.addActionListener(e -> {
            // Log In returns trimmed values only when both fields are filled.
            if (input.getText().strip().isEmpty() || name.getText().strip().isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Please enter your NetID and Name.", "DKU | Lost & Found", JOptionPane.WARNING_MESSAGE);
            } else {
                identity[0] = input.getText().strip();
                identity[1] = name.getText().strip();
                dialog.dispose();
            }
        });
        form.add(login, BorderLayout.SOUTH);
        panel.add(form);
        panel.add(Box.createVerticalStrut(20));
        JButton cancel = new JButton("Cancel");
        cancel.setFont(new Font("SansSerif", Font.PLAIN, 18));
        cancel.setForeground(Color.GRAY);
        cancel.setBorderPainted(false);
        cancel.setContentAreaFilled(false);
        cancel.setAlignmentX(Component.CENTER_ALIGNMENT);
        // Cancel or closing the dialog leaves the identity empty, so the caller can stop.
        cancel.addActionListener(e -> dialog.dispose());
        panel.add(cancel);
        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(login);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        // A successful login returns both fields; Cancel or close returns null.
        return identity[0] == null ? null : identity;
    }
    private static JTextField inputField(String placeholder) {
        JTextField input = new JTextField(28);
        input.setFont(new Font("SansSerif", Font.PLAIN, 18));
        input.setBorder(BorderFactory.createCompoundBorder(
                new javax.swing.border.LineBorder(UiStyle.BORDER, 1, true),
                BorderFactory.createEmptyBorder(11, 11, 11, 11)));
        JLabel hint = new JLabel(placeholder) {
            @Override public boolean contains(int x, int y) { return false; }
        };
        hint.setForeground(Color.LIGHT_GRAY);
        hint.setFont(input.getFont());
        input.setLayout(new BorderLayout());
        input.add(hint);
        input.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) { update(); }
            private void update() { hint.setVisible(input.getText().isEmpty()); }
        });
        return input;
    }

}
