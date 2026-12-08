package lostfound.ui;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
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
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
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
    void everyEnumTagIsSelectableAndDisplayedWithItsOwnLabel() throws Exception {
        StorageService storage = new StorageService(directory);
        ThreadService service = new ThreadService(new UserService(storage).signIn("student", "Student"), storage);
        for (ItemTag tag : ItemTag.values()) {
            service.createThread("Item", "Description", ThreadType.LOST,
                    "Library", List.of(), Set.of(tag));
        }
        // Components can be checked on the EDT without opening a desktop window.
        SwingUtilities.invokeAndWait(() -> {
            for (boolean showLabel : new boolean[]{true, false}) {
                TagPanel panel = new TagPanel(showLabel);
                List<JCheckBox> boxes = controls(panel, JCheckBox.class);
                assertEquals(ItemTag.values().length, boxes.size());
                assertTrue(panel.selectedTags().isEmpty());
                for (int i = 0; i < boxes.size(); i++) {
                    ItemTag tag = ItemTag.values()[i];
                    assertEquals(tag.getDisplayName(), boxes.get(i).getText());
                    boxes.get(i).setSelected(true);
                    assertEquals(Set.of(tag), panel.selectedTags());
                    boxes.get(i).setSelected(false);
                }
            }
            for (DiscussionThread thread : service.listThreads()) {
                ItemTag tag = thread.getTags().iterator().next();
                ThreadCard card = new ThreadCard(thread, service, () -> {}, () -> {});
                assertTrue(controls(card, JLabel.class).stream()
                        .anyMatch(label -> tag.getDisplayName().equals(label.getText())));
            }
        });
    }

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
                JLabel posted = controls(owner, JLabel.class).stream()
                        .filter(label -> "Posted: 2026-12-06 16:30".equals(label.getText()))
                        .findFirst().orElseThrow();
                assertTrue(posted.getWidth() >= posted.getPreferredSize().width);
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
                    assertThrows(IllegalArgumentException.class, () -> service.getThread(1));
                    assertFalse(Files.exists(directory.resolve("data/threads/1")));
                    assertFalse(details.isDisplayable());
                    assertEquals(1, controls(owner, ThreadCard.class).size());
                } finally {
                    details.dispose();
                }
                new ReplyDialog(owner, service, 2).dispose();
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
        assertTrue(new ThreadService(new UserService(storage).getUser("demo123"), storage).listThreads().isEmpty());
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

    @Test
    void replyTreeShowsSavedTimesBranchesAndNewReplyAfterReload() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        StorageService storage = new StorageService(directory);
        ThreadService ownerService = serviceAt(storage, "owner", "Owner", "2026-12-07T08:30:00Z");
        DiscussionThread thread = ownerService.createThread("Water bottle", "Lost near the library",
                ThreadType.LOST, "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        Post amy = serviceAt(storage, "amy", "Amy", "2026-12-07T08:31:00Z")
                .createPost(thread.getThreadID(), null, "I saw your water bottle.");
        String longReply = "Where did you see it? ".repeat(18);
        Post bob = serviceAt(storage, "bob", "Bob", "2026-12-07T08:32:00Z")
                .createPost(thread.getThreadID(), amy.getPostID(), longReply);
        Post david = serviceAt(storage, "david", "David", "2026-12-07T08:33:00Z")
                .createPost(thread.getThreadID(), amy.getPostID(), "Was it blue?");
        Post cindy = serviceAt(storage, "cindy", "Cindy", "2026-12-07T08:34:00Z")
                .createPost(thread.getThreadID(), bob.getPostID(), "In the library.");
        ThreadService service = serviceAt(storage, "owner", "Owner", "2026-12-07T08:35:00Z");
        for (int i = 0; i < 8; i++) {
            service.createPost(thread.getThreadID(), null, "Later reply " + i);
        }

        MainWindow[] owner = new MainWindow[1];
        ReplyDialog[] dialog = new ReplyDialog[1];
        int[] narrowHeight = new int[1];
        Robot robot = new Robot();
        try {
            SwingUtilities.invokeAndWait(() -> {
                UiStyle.install();
                owner[0] = new MainWindow(service);
                owner[0].addNotify();
                owner[0].validate();
                ThreadCard card = controls(owner[0], ThreadCard.class).get(0);
                assertTrue(controls(card, JLabel.class).stream()
                        .anyMatch(label -> "Posted: 2026-12-07 16:30".equals(label.getText())));
                ThreadDetailsDialog details = new ThreadDetailsDialog(owner[0], service, thread.getThreadID());
                assertTrue(controls(details, JLabel.class).stream()
                        .anyMatch(label -> "Posted: 2026-12-07 16:30".equals(label.getText())));
                details.dispose();
                dialog[0] = new ReplyDialog(owner[0], service, thread.getThreadID());
                dialog[0].setModal(false);
                dialog[0].setVisible(true);
            });
            robot.waitForIdle();
            SwingUtilities.invokeAndWait(() -> {
                List<JTextArea> texts = controls(dialog[0], JTextArea.class).stream()
                        .filter(text -> !text.isEditable()).toList();
                assertEquals(List.of("I saw your water bottle.", longReply, "In the library.", "Was it blue?"),
                        texts.subList(0, 4).stream().map(JTextArea::getText).toList());
                List<JPanel> rows = texts.stream().map(this::replyRow).toList();
                assertEquals(rows.get(0).getInsets().left + 48, rows.get(1).getInsets().left);
                assertEquals(rows.get(1).getInsets().left + 48, rows.get(2).getInsets().left);
                assertEquals(rows.get(1).getInsets().left, rows.get(3).getInsets().left);
                JPanel history = (JPanel) rows.get(0).getParent();
                assertTrue(texts.get(1).getHeight() > texts.get(0).getHeight(),
                        "Bob " + texts.get(1).getSize() + " preferred " + texts.get(1).getPreferredSize()
                                + ", Amy " + texts.get(0).getSize() + ", history " + history.getSize());
                try {
                    assertTrue(texts.get(1).modelToView2D(longReply.length()).getMaxY() <= texts.get(1).getHeight());
                } catch (javax.swing.text.BadLocationException error) {
                    throw new IllegalStateException(error);
                }
                render(history, "reply-tree");
                for (int i = 0; i < 4; i++) {
                    String time = List.of("16:31", "16:32", "16:34", "16:33").get(i);
                    assertTrue(controls(rows.get(i), JLabel.class).stream()
                            .anyMatch(label -> ("Posted: 2026-12-07 " + time).equals(label.getText())));
                }

                BufferedImage image;
                try {
                    image = ImageIO.read(Path.of("target", "ui-check", "reply-tree.png").toFile());
                } catch (IOException error) {
                    throw new IllegalStateException(error);
                }
                Point amyAvatar = avatarPosition(rows.get(0), history);
                Point bobAvatar = avatarPosition(rows.get(1), history);
                Point cindyAvatar = avatarPosition(rows.get(2), history);
                Point davidAvatar = avatarPosition(rows.get(3), history);
                assertEquals(bobAvatar.x, davidAvatar.x);
                assertEquals(bobAvatar.x + 48, cindyAvatar.x);
                assertLineColor(image, amyAvatar.x + 18, davidAvatar.y + 18);
                assertLineColor(image, bobAvatar.x + 18, cindyAvatar.y + 18);
                assertLineColor(image, davidAvatar.x - 6, davidAvatar.y + 18);
                dialog[0].setSize(620, 720);
            });
            robot.waitForIdle();
            SwingUtilities.invokeAndWait(() -> {
                JTextArea text = controls(dialog[0], JTextArea.class).stream()
                        .filter(area -> longReply.equals(area.getText())).findFirst().orElseThrow();
                narrowHeight[0] = text.getHeight();
                JPanel history = (JPanel) replyRow(text).getParent();
                render(history, "reply-tree-narrow");
                dialog[0].setSize(900, 720);
            });
            robot.waitForIdle();
            SwingUtilities.invokeAndWait(() -> {
                JTextArea text = controls(dialog[0], JTextArea.class).stream()
                        .filter(area -> longReply.equals(area.getText())).findFirst().orElseThrow();
                assertTrue(text.getHeight() < narrowHeight[0], "A wider window should reduce wrapping");
                List<JTextArea> texts = controls(dialog[0], JTextArea.class).stream()
                        .filter(area -> !area.isEditable()).toList();
                List<JPanel> rows = texts.stream().map(this::replyRow).toList();
                button(rows.get(2), "Reply").doClick();
                JTextArea input = controls(dialog[0], JTextArea.class).stream()
                        .filter(JTextArea::isEditable).findFirst().orElseThrow();
                input.setText("Thanks, Cindy!");
                button(dialog[0], "Post Reply").doClick();
            });
            // The dialog schedules scrolling after Swing has rebuilt and laid out the tree.
            robot.waitForIdle();
            SwingUtilities.invokeAndWait(() -> {
                JTextArea added = controls(dialog[0], JTextArea.class).stream()
                        .filter(text -> "Thanks, Cindy!".equals(text.getText())).findFirst().orElseThrow();
                JPanel row = replyRow(added);
                JPanel history = (JPanel) row.getParent();
                JScrollPane scroll = (JScrollPane) history.getParent().getParent();
                Rectangle visible = scroll.getViewport().getViewRect();
                assertTrue(row.getY() >= visible.y && row.getY() + row.getHeight() <= visible.y + visible.height,
                        "The newly posted reply should be fully visible");
                assertTrue(visible.y + visible.height < history.getHeight(), "Do not scroll to the list end");
                assertTrue(row.getY() < replyRow(controls(dialog[0], JTextArea.class).stream()
                        .filter(text -> "Was it blue?".equals(text.getText())).findFirst().orElseThrow()).getY());
                JPanel cindyRow = replyRow(controls(dialog[0], JTextArea.class).stream()
                        .filter(text -> "In the library.".equals(text.getText())).findFirst().orElseThrow());
                assertEquals(cindyRow.getInsets().left + 48, row.getInsets().left);
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (dialog[0] != null) dialog[0].dispose();
                if (owner[0] != null) owner[0].dispose();
            });
        }
        StorageService reopenedStorage = new StorageService(directory);
        ThreadService reopened = serviceAt(reopenedStorage, "owner", "Owner", "2026-12-08T08:30:00Z");
        List<Post> saved = reopened.getPosts(thread.getThreadID());
        assertEquals(thread.getCreationTime(), reopened.getThread(thread.getThreadID()).getCreationTime());
        assertEquals(List.of(amy.getCreationTime(), bob.getCreationTime(), david.getCreationTime(),
                cindy.getCreationTime()), saved.subList(1, 5).stream().map(Post::getCreationTime).toList());
        assertEquals(cindy.getPostID(), saved.get(saved.size() - 1).getParentPostID());
        assertEquals(amy.getPostID(), saved.get(3).getParentPostID());
        SwingUtilities.invokeAndWait(() -> {
            MainWindow reopenedOwner = new MainWindow(reopened);
            ReplyDialog reopenedDialog = new ReplyDialog(reopenedOwner, reopened, thread.getThreadID());
            try {
                List<String> texts = controls(reopenedDialog, JTextArea.class).stream()
                        .filter(text -> !text.isEditable()).map(JTextArea::getText).toList();
                assertEquals(List.of("I saw your water bottle.", longReply, "In the library.",
                        "Thanks, Cindy!", "Was it blue?"), texts.subList(0, 5));
                assertTrue(controls(reopenedDialog, JLabel.class).stream()
                        .anyMatch(label -> "Posted: 2026-12-07 16:34".equals(label.getText())));
            } finally {
                reopenedDialog.dispose();
                reopenedOwner.dispose();
            }
        });
    }

    private ThreadService serviceAt(StorageService storage, String id, String name, String instant)
            throws IOException {
        UserService users = new UserService(storage);
        return new ThreadService(users.signIn(id, name), users, storage,
                Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    private JPanel replyRow(JTextArea text) {
        return (JPanel) text.getParent().getParent().getParent();
    }

    private Point avatarPosition(JPanel row, JPanel history) {
        JLabel avatar = controls(row, JLabel.class).stream()
                .filter(label -> label.getIcon() != null).findFirst().orElseThrow();
        return SwingUtilities.convertPoint(avatar, 0, 0, history);
    }

    private void assertLineColor(BufferedImage image, int x, int y) {
        assertEquals(0xACBED0, image.getRGB(x, y) & 0xFFFFFF, "Branch line at " + x + "," + y);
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
