package lostfound;

import lostfound.service.UserService;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;
import javax.swing.*;
import java.nio.file.Path;

/** Starts the Swing app as the explicitly configured Test Admin user. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            lostfound.ui.UiStyle.install();
            try {
                StorageService storage = new StorageService(Path.of("data"));
                UserService users = new UserService(storage);
                ThreadService service = new ThreadService(users.getUser("demo123"), users, storage);
                new lostfound.ui.MainWindow(service).setVisible(true);
            } catch (Exception error) {
                JOptionPane.showMessageDialog(null, error.getMessage(), "Startup failed",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
