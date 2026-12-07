package lostfound;

import lostfound.service.UserService;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;
import javax.swing.*;
import java.nio.file.Path;

/** Starts the Swing app with a demo identity. */
public final class Main {
    // This class only starts the app; no Main objects need to be created.
    private Main() { }

    /** Connects storage, services and the window in that order. */
    public static void main(String[] args) {
        // Swing's Event Dispatch Thread (EDT) handles both drawing and user events.
        // invokeLater schedules window creation on that thread.
        SwingUtilities.invokeLater(() -> {
            lostfound.ui.UiStyle.install();
            showLogin();
        });
    }

    /** Rebuild services for each identity while sharing the same local data directory. */
    public static void showLogin() {
        String[] identity = lostfound.ui.LoginDialog.showLogin();
        if (identity == null) return;
        try {
            StorageService storage = new StorageService(Path.of("data"));
            UserService users = new UserService(storage);
            // Pass the signed-in user to all posting and permission operations.
            ThreadService service = new ThreadService(users.signIn(identity[0], identity[1]), users, storage);
            new lostfound.ui.MainWindow(service).setVisible(true);
        } catch (Exception error) {
            JOptionPane.showMessageDialog(null, error.getMessage(), "Startup failed", JOptionPane.ERROR_MESSAGE);
            showLogin();
        }
    }
}
