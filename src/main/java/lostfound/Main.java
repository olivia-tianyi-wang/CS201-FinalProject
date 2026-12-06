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
            String netID = JOptionPane.showInputDialog(null,
                    "Administrator NetID (use the same NetID when reopening data):");
            if (netID == null) return;
            try {
                ThreadService service = new ThreadService(new User(netID),
                        new StorageService(Path.of("data")));
                JFrame frame = new JFrame("Lost and Found - CS201");
                frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                frame.add(new JLabel("Backend connected: " + service.listThreads().size()
                        + " saved threads. Swing screens are under development.", SwingConstants.CENTER));
                frame.setSize(650, 180);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);
            } catch (Exception error) {
                JOptionPane.showMessageDialog(null, error.getMessage(), "Startup failed",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
