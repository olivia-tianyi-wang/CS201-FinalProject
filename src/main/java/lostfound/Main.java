package lostfound;

import lostfound.model.User;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;
import javax.swing.*;
import java.nio.file.Path;

/** Startup shell for the planned Swing frontend. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            lostfound.ui.UiStyle.install();
            String netID = JOptionPane.showInputDialog(null,
                    "Administrator NetID (use the same NetID when reopening data):");
            if (netID == null) return;
            try {
                ThreadService service = new ThreadService(new User(netID),
                        new StorageService(Path.of("data")));
                new lostfound.ui.MainWindow(service).setVisible(true);
            } catch (Exception error) {
                JOptionPane.showMessageDialog(null, error.getMessage(), "Startup failed",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
