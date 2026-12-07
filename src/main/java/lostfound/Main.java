package lostfound;

import lostfound.service.UserService;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;
import javax.swing.*;
import java.nio.file.Path;

/** Starts the Swing app as the explicitly configured Test Admin user. */
public final class Main {
    // This class only starts the app; no Main objects need to be created.
    private Main() { }

    /** Connects storage, services and the window in that order. */
    public static void main(String[] args) {
        // Swing's Event Dispatch Thread (EDT) handles both drawing and user events.
        // invokeLater schedules window creation on that thread.
        SwingUtilities.invokeLater(() -> {
            lostfound.ui.UiStyle.install();
            try {
                // Relative paths start at the directory from which Java was launched.
                StorageService storage = new StorageService(Path.of("data"));
                UserService users = new UserService(storage);
                // Share these services so every window sees the same in-memory records.
                ThreadService service = new ThreadService(users.getUser("demo123"), users, storage);
                new lostfound.ui.MainWindow(service).setVisible(true);
            } catch (Exception error) {
                JOptionPane.showMessageDialog(null, error.getMessage(), "Startup failed",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
