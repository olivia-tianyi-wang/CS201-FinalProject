package lostfound.ui;

import lostfound.model.User;
import lostfound.service.UserService;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;

/** Collects an identity on every launch, before the main window is created. */
public final class LoginDialog extends JDialog {
    private final UserService users;
    private final JTextField username = new JTextField(24);
    private final JTextField netID = new JTextField(24);
    private final JTextArea error = new JTextArea(2, 36);
    // null means the user closed the dialog without logging in.
    private User loggedInUser;

    public LoginDialog(UserService users) {
        // A modal dialog waits for login or cancellation while Swing still handles events.
        super((Frame) null, "Lost & Found v1.0.0 | Login", true);
        this.users = users;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Name"));
        fields.add(username);
        fields.add(new JLabel("NetID"));
        fields.add(netID);
        add(fields, BorderLayout.CENTER);
        add(new JLabel("Enter your name and NetID to log in or create a user."), BorderLayout.NORTH);

        error.setEditable(false);
        error.setLineWrap(true);
        error.setWrapStyleWord(true);
        error.setOpaque(false);
        error.setForeground(new Color(0xB91C1C));
        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(error, BorderLayout.CENTER);
        JButton login = new JButton("Log In");
        login.addActionListener(e -> login());
        UiStyle.button(login, true);
        bottom.add(login, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        // Enter submits either text field through the root pane's default button.
        getRootPane().setDefaultButton(login);
        UiStyle.window(getRootPane());
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private void login() {
        try {
            loggedInUser = users.login(netID.getText(), username.getText());
            dispose();
        } catch (IllegalArgumentException | IOException exception) {
            // Keep both fields available so the user can correct a failed login.
            error.setText(exception.getMessage());
        }
    }

    /** Read after the modal dialog closes; cancellation returns null. */
    public User getLoggedInUser() {
        return loggedInUser;
    }
}
