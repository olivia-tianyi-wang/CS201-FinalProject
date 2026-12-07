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
import javax.swing.JViewport;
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
        ThreadService service = new ThreadService(new UserService(storage).login("demo123", "Test Admin"), storage,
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
                    fields.get(1).setText("");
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
                    choices.get(1).setSelectedIndex(1);
                    controls(form, JCheckBox.class).stream().filter(box -> box.getText().equals("Student ID Card"))
                            .findFirst().orElseThrow().setSelected(true);
                    form.addNotify();
                    form.validate();
                    render(form.getRootPane(), "creation");
                    button(form, "Submit").doClick();
                    assertEquals(2, service.listThreads().size());
                    DiscussionThread created = service.getThread(2);
                    assertNull(created.getExpirationTime());
                    assertTrue(created.isRewardOffered());
                    assertTrue(created.getAttachmentPaths().isEmpty());
                    assertEquals(Set.of(ItemTag.STUDENT_ID_CARD), created.getTags());
                    assertEquals("", created.getLocation());
                } finally {
                    form.dispose();
                }

                ThreadDetailsDialog details = new ThreadDetailsDialog(owner, service, 1);
                try {
                    details.addNotify();
                    details.validate();
                    render(details.getRootPane(), "details");
                    JTextArea information = controls(details, JTextArea.class).get(0);
                    assertEquals(5, information.getRows());
                    assertTrue(information.getParent() instanceof JViewport);
                    assertTrue(information.getHeight() > information.getParent().getHeight());
                    assertTrue(button(details, "Mark Completed").isEnabled());
                    // Answer the confirmation inside Swing's modal event loop.
                    SwingUtilities.invokeLater(() -> {
                        for (Window window : Window.getWindows()) {
                            if (window.isVisible()) {
                                for (JOptionPane pane : controls(window, JOptionPane.class)) {
                                    pane.setValue(JOptionPane.OK_OPTION);
                                }
                            }
                        }
                    });
                    button(details, "Mark Completed").doClick();
                    assertEquals(ThreadStatus.COMPLETED, service.getStatus(1));
                    assertEquals("demo123", service.getThread(1).getCompletedBy());
                    assertFalse(button(details, "Mark Completed").isEnabled());
                    assertFalse(button(details, "Edit Expiration").isEnabled());
                    render(details.getRootPane(), "completed");
                } finally {
                    details.dispose();
                }
                new ReplyDialog(owner, service, 1).dispose();
            } finally {
                owner.dispose();
            }
        });
        assertEquals(ThreadStatus.COMPLETED,
                new ThreadService(new UserService(storage).getUser("demo123"), storage).getStatus(1));
    }

    @Test
    void loginValidatesNamesAndLogoutClosesTheSessionAndUnsubmittedForms() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Swing needs a desktop display");
        StorageService storage = new StorageService(directory.resolve("data"));
        UserService users = new UserService(storage);
        SwingUtilities.invokeAndWait(() -> {
            UiStyle.install();
            LoginDialog login = new LoginDialog(users);
            try {
                List<JTextField> fields = controls(login, JTextField.class);
                assertNull(login.getLoggedInUser());
                fields.get(0).setText(" Alice ");
                fields.get(1).setText(" STUDENT1 ");
                login.addNotify();
                login.validate();
                render(login.getRootPane(), "login");
                // A modal dialog handles this queued click before setVisible returns.
                SwingUtilities.invokeLater(() -> button(login, "Log In").doClick());
                login.setVisible(true);
                assertEquals("student1", login.getLoggedInUser().getNetID());
                assertEquals("Alice", login.getLoggedInUser().getUsername());

                ThreadService service = new ThreadService(login.getLoggedInUser(), users, storage);
                MainWindow owner = new MainWindow(service);
                CreateThreadDialog draft = new CreateThreadDialog(owner, service);
                try {
                    owner.setVisible(true);
                    draft.addNotify();
                    controls(draft, JTextField.class).get(0).setText("Unsubmitted draft");
                    button(owner, "Log Out").doClick();
                    assertFalse(owner.isDisplayable());
                    assertFalse(draft.isDisplayable());
                    assertTrue(storage.loadThreads().isEmpty());
                } finally {
                    draft.dispose();
                    owner.dispose();
                }

                LoginDialog returning = new LoginDialog(new UserService(storage));
                try {
                    List<JTextField> returningFields = controls(returning, JTextField.class);
                    assertTrue(returningFields.stream().allMatch(field -> field.getText().isEmpty()));
                    assertNull(returning.getLoggedInUser());
                    returningFields.get(0).setText("alice");
                    returningFields.get(1).setText("STUDENT1");
                    button(returning, "Log In").doClick();
                    assertNull(returning.getLoggedInUser());
                    assertTrue(controls(returning, JTextArea.class).get(0).getText().contains("does not match"));
                    returningFields.get(0).setText("Alice");
                    button(returning, "Log In").doClick();
                    assertEquals("Alice", returning.getLoggedInUser().getUsername());
                } finally {
                    returning.dispose();
                }

                LoginDialog cancelled = new LoginDialog(users);
                SwingUtilities.invokeLater(cancelled::dispose);
                cancelled.setVisible(true);
                assertNull(cancelled.getLoggedInUser());
            } catch (IOException error) {
                throw new IllegalStateException(error);
            } finally {
                login.dispose();
            }
        });
    }

    @Test
    void tagPanelUsesEveryEnumConstantAndItsSharedLabel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TagPanel panel = new TagPanel();
            List<JCheckBox> boxes = controls(panel, JCheckBox.class);
            ItemTag[] tags = ItemTag.values();
            assertEquals(tags.length, boxes.size());
            for (int i = 0; i < tags.length; i++) {
                assertEquals(tags[i].getDisplayName(), boxes.get(i).getText());
                boxes.get(i).setSelected(true);
                assertTrue(panel.selectedTags().contains(tags[i]));
            }
            assertEquals(Set.of(tags), panel.selectedTags());
        });
    }

    @Test
    void dateTimeEditorUsesBeijingWhenHostUsesAnotherTimezone() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Swing needs a desktop display");
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            SwingUtilities.invokeAndWait(() -> {
                LocalDateTime time = LocalDateTime.of(2026, 12, 6, 16, 30, 15);
                assertEquals(time, new DateTimePanel(time).selectedTime());
            });
        } finally {
            TimeZone.setDefault(original);
        }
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
