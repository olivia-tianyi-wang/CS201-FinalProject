package lostfound.ui;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadStatus;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.service.ThreadService;
import lostfound.service.UserService;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Exercises Swing bindings on the event dispatch thread using temporary data. */
class SwingIntegrationTest {
    // Each test uses disposable records; it never opens the application's saved data.
    @TempDir
    Path directory;

    @Test
    void creationPreviewDetailsAndCompletionUseTheNewBackend() throws Exception {
        // A failed assumption skips this case on machines without a graphical display.
        assumeFalse(GraphicsEnvironment.isHeadless(), "Swing needs a desktop display");
        StorageService storage = new StorageService(directory.resolve("data"));
        ThreadService service = new ThreadService(new UserService(storage).signIn("demo123", "Test Admin"), storage,
                Clock.fixed(Instant.parse("2026-12-06T08:30:00Z"), ZoneOffset.UTC));
        Path image = directory.resolve("photo.png");
        BufferedImage sample = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sample.createGraphics();
        graphics.setColor(java.awt.Color.BLUE);
        graphics.fillRect(0, 0, 200, 100);
        graphics.dispose();
        ImageIO.write(sample, "png", image.toFile());
        service.createThread("Lost umbrella", "Blue umbrella near the library", ThreadType.LOST,
                "Library", List.of(image), Set.of(ItemTag.DAILY_ITEM));
        Files.delete(image);

        // Execute UI operations on the EDT and wait so assertions finish before the test returns.
        SwingUtilities.invokeAndWait(() -> {
            UiStyle.install();
            MainWindow owner = new MainWindow(service);
            try {
                owner.addNotify();
                owner.validate();
                owner.refreshThreadList();
                render(owner.getRootPane(), "browser");
                CreateThreadDialog form = new CreateThreadDialog(owner, service);
                try {
                    List<JTextField> fields = controls(form, JTextField.class).stream()
                            .filter(field -> field.getClass() == JTextField.class).toList();
                    fields.get(0).setText("Lost student card");
                    fields.get(1).setText("Dining hall");
                    controls(form, JTextArea.class).get(0).setText("Please contact me if found.");
                    List<JComboBox> choices = controls(form, JComboBox.class);
                    JCheckBox reward = controls(form, JCheckBox.class).stream()
                            .filter(box -> box.getText().startsWith("Reward offered")).findFirst().orElseThrow();
                    reward.setSelected(true);
                    choices.get(0).setSelectedIndex(1);
                    assertFalse(reward.isSelected());
                    assertFalse(reward.isEnabled());
                    choices.get(0).setSelectedIndex(0);
                    reward.setSelected(true);
                    controls(form, JCheckBox.class).stream().filter(box -> box.getText().equals("Student ID Card"))
                            .findFirst().orElseThrow().setSelected(true);
                    form.addNotify();
                    form.validate();
                    render(form.getRootPane(), "creation");
                    button(form, "Submit").doClick();
                    assertEquals(2, service.listThreads().size());
                    DiscussionThread created = service.getThread(2);
                    assertTrue(created.isRewardOffered());
                    assertTrue(created.getAttachmentPaths().isEmpty());
                    assertEquals(Set.of(ItemTag.STUDENT_ID_CARD), created.getTags());
                } finally {
                    form.dispose();
                }

                ThreadDetailsDialog details = new ThreadDetailsDialog(owner, service, 1);
                try {
                    details.addNotify();
                    details.validate();
                    render(details.getRootPane(), "details");
                    assertTrue(button(details, "Mark Completed").isEnabled());
                    button(details, "Mark Completed").doClick();
                    assertEquals(ThreadStatus.COMPLETED, service.getStatus(1));
                    assertEquals("demo123", service.getThread(1).getCompletedBy());
                    render(details.getRootPane(), "completed");
                } finally {
                    details.dispose();
                }
                new ReplyDialog(owner, service, 1).dispose();
                ThreadDetailsDialog second = new ThreadDetailsDialog(owner, service, 2);
                assertEquals("Please contact me if found.", controls(second, JTextArea.class).get(0).getText());
                for (int answer : new int[]{JOptionPane.NO_OPTION, JOptionPane.YES_OPTION}) {
                    SwingUtilities.invokeLater(() -> {
                        for (Window window : Window.getWindows()) {
                            if (window.isVisible()) {
                                for (JOptionPane pane : controls(window, JOptionPane.class)) pane.setValue(answer);
                            }
                        }
                    });
                    button(second, "Delete").doClick();
                    if (answer == JOptionPane.NO_OPTION) assertNotNull(service.getThread(2));
                }
                assertThrows(IllegalArgumentException.class, () -> service.getThread(2));
                second.dispose();
            } finally {
                owner.dispose();
            }
        });
        assertEquals(ThreadStatus.COMPLETED,
                new ThreadService(new UserService(storage).getUser("demo123"), storage).getStatus(1));
    }

    @Test
    void demoLoginRejectsWhitespaceAndAcceptsText() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            UiStyle.install();
            int[] step = {0};
            javax.swing.Timer timer = new javax.swing.Timer(150, null);
            timer.addActionListener(e -> {
                for (Window window : Window.getWindows()) {
                    if (!window.isVisible()) continue;
                    List<JTextField> fields = controls(window, JTextField.class);
                    if (step[0] == 1) {
                        for (JOptionPane pane : controls(window, JOptionPane.class)) {
                            assertEquals("Please enter your NetID and Name.", pane.getMessage());
                            step[0] = 2;
                            pane.setValue(JOptionPane.OK_OPTION);
                            return;
                        }
                    }
                    if (fields.isEmpty()) continue;
                    if (step[0] == 0) {
                        fields.get(0).setText("   ");
                        step[0] = 1;
                        SwingUtilities.invokeLater(() -> button((Container) window, "Log In").doClick());
                        return;
                    }
                    if (step[0] == 2) {
                        fields.get(0).setText(" any NetID ");
                        fields.get(1).setText(" Amy ");
                        step[0] = 3;
                        SwingUtilities.invokeLater(() -> button((Container) window, "Log In").doClick());
                        return;
                    }
                }
            });
            timer.start();
            try {
                assertArrayEquals(new String[]{"any NetID", "Amy"}, LoginDialog.showLogin());
                assertEquals(3, step[0]);
            } finally {
                timer.stop();
            }
        });
    }

    @Test
    void repliesKeepNestedParentsAndResetToRootAfterPosting() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        StorageService storage = new StorageService(directory);
        ThreadService service = new ThreadService(new UserService(storage).signIn("demo123", "Test Admin"), storage);
        DiscussionThread thread = service.createThread("Title", "Description", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        SwingUtilities.invokeAndWait(() -> {
            UiStyle.install();
            MainWindow owner = new MainWindow(service);
            ReplyDialog dialog = new ReplyDialog(owner, service, thread.getThreadID());
            try {
                assertTrue(controls(dialog, javax.swing.JLabel.class).stream()
                        .anyMatch(label -> "Replies (0)".equals(label.getText())));
                JTextArea input = controls(dialog, JTextArea.class).stream()
                        .filter(JTextArea::isEditable).findFirst().orElseThrow();
                input.setText("A");
                button(dialog, "Post Reply").doClick();
                button(dialog, "Reply").doClick();
                input.setText("B");
                button(dialog, "Post Reply").doClick();
                controls(dialog, JButton.class).stream().filter(b -> "Reply".equals(b.getText()))
                        .toList().get(1).doClick();
                input.setText("C");
                button(dialog, "Post Reply").doClick();
                button(dialog, "Reply").doClick();
                input.setText("D");
                button(dialog, "Cancel").doClick();
                assertEquals("D", input.getText());
                button(dialog, "Post Reply").doClick();
                assertEquals("", input.getText());
                assertTrue(controls(dialog, javax.swing.JLabel.class).stream()
                        .anyMatch(label -> "Replies (4)".equals(label.getText())));
            } finally {
                dialog.dispose();
                owner.dispose();
            }
        });
        ThreadService reopened = new ThreadService(new UserService(storage).getUser("demo123"), storage);
        List<lostfound.model.Post> posts = reopened.getPosts(thread.getThreadID());
        assertEquals(5, posts.size());
        assertEquals(posts.get(0).getPostID(), posts.get(1).getParentPostID());
        assertEquals(posts.get(1).getPostID(), posts.get(2).getParentPostID());
        assertEquals(posts.get(2).getPostID(), posts.get(3).getParentPostID());
        assertEquals(posts.get(0).getPostID(), posts.get(4).getParentPostID());
    }

    private JButton button(Container root, String text) {
        return controls(root, JButton.class).stream().filter(button -> button.getText().equals(text))
                .findFirst().orElseThrow();
    }

    private static <T extends Component> List<T> controls(Container root, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Component component : root.getComponents()) {
            if (type.isInstance(component)) result.add(type.cast(component));
            if (component instanceof Container) result.addAll(controls((Container) component, type));
        }
        return result;
    }

    private void render(JComponent root, String name) {
        layoutTree(root);
        BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        root.printAll(graphics);
        graphics.dispose();
        try {
            Path output = Files.createDirectories(Path.of("target", "ui-check"));
            ImageIO.write(image, "png", output.resolve(name + ".png").toFile());
        } catch (IOException error) {
            throw new IllegalStateException("Cannot save Swing verification image", error);
        }
    }

    private void layoutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container) layoutTree((Container) child);
        }
    }
}
