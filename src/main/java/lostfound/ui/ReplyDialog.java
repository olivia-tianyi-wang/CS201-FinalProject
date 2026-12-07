package lostfound.ui;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/** Shows replies in a flat history while retaining the ID of each reply's parent. */
final class ReplyDialog extends JDialog {
    private final ThreadService service;
    private final long threadID;
    private final JPanel history = new JPanel();
    private final JScrollPane historyScroll = new JScrollPane(history);
    private final JTextArea input = new JTextArea(4, 35);
    private final JLabel target = new JLabel("Replying to the original thread");
    private final JButton cancel = new JButton("Cancel");
    // null means the next reply targets the main post; clicking Reply selects a post ID.
    private Long parentPostID;

    ReplyDialog(MainWindow owner, ThreadService service, long threadID) {
        super(owner, "Replies", true);
        this.service = service;
        this.threadID = threadID;
        DiscussionThread thread = service.getThread(threadID);
        JPanel top = new JPanel(new BorderLayout(0, 8));
        JLabel heading = new JLabel("Replies - " + thread.getTitle());
        // Show user text literally, even when it starts with Swing's special "<html>" marker.
        heading.putClientProperty("html.disable", true);
        heading.setFont(new Font("SansSerif", Font.BOLD, 20));
        heading.setForeground(UiStyle.BLUE);
        top.add(heading, BorderLayout.NORTH);
        JTextArea description = textArea(thread.getMainPost().getPostContent());
        description.setRows(4);
        top.add(new JScrollPane(description), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        // BoxLayout stacks reply panels vertically, allowing different natural heights.
        history.setLayout(new BoxLayout(history, BoxLayout.Y_AXIS));
        historyScroll.getVerticalScrollBar().setUnitIncrement(20);
        add(historyScroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        JPanel targetRow = new JPanel(new BorderLayout(8, 0));
        targetRow.add(target, BorderLayout.CENTER);
        UiStyle.button(cancel, false);
        cancel.addActionListener(e -> resetTarget());
        targetRow.add(cancel, BorderLayout.EAST);
        JPanel labels = new JPanel(new GridLayout(2, 1, 0, 6));
        labels.add(targetRow);
        labels.add(new JLabel("Write your reply here..."));
        bottom.add(labels, BorderLayout.NORTH);
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        bottom.add(new JScrollPane(input), BorderLayout.CENTER);
        JButton submit = new JButton("Post Reply");
        UiStyle.button(submit, true);
        submit.addActionListener(e -> postReply());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(submit);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        UiStyle.window(getRootPane());
        resetTarget();
        refreshHistory();
        setSize(640, 720);
        setLocationRelativeTo(owner);
    }

    /** Reuses the same read-only, word-wrapped presentation for descriptions and replies. */
    private JTextArea textArea(String text) {
        JTextArea area = new JTextArea(text, 0, 36);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private void refreshHistory() {
        history.removeAll();
        DiscussionThread thread = service.getThread(threadID);
        long mainID = thread.getMainPost().getPostID();
        List<Post> posts = service.getPosts(threadID);
        // IDs break timestamp ties so replies posted in the same second have stable order.
        posts.sort(Comparator.comparing(Post::getCreationTime).thenComparingLong(Post::getPostID));
        int count = 0;
        for (Post post : posts) {
            if (post.getPostID() == mainID) continue;
            history.add(replyPanel(post, thread, mainID));
            count++;
        }
        if (count == 0) history.add(new JLabel("No replies yet. Be the first to reply."));
        history.add(Box.createVerticalGlue());
        history.revalidate();
        history.repaint();
    }

    /** Builds one history entry, including a parent reference for replies to other replies. */
    private JPanel replyPanel(Post post, DiscussionThread thread, long mainID) {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(12, 8, 12, 8)));
        JPanel metadata = new JPanel(new BorderLayout(8, 0));
        JLabel author = new JLabel(service.getUser(post.getAuthorID()).toString());
        author.putClientProperty("html.disable", true);
        author.setFont(author.getFont().deriveFont(Font.BOLD));
        author.setForeground(UiStyle.BLUE);
        metadata.add(author, BorderLayout.WEST);
        JLabel time = new JLabel(post.getCreationTime().format(
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        time.setFont(time.getFont().deriveFont(12f));
        time.setForeground(new Color(0x64748B));
        metadata.add(time, BorderLayout.EAST);
        JPanel header = new JPanel(new GridLayout(0, 1, 0, 4));
        header.add(metadata);
        if (post.getParentPostID() != null && post.getParentPostID() != mainID) {
            Post parent = thread.getPost(post.getParentPostID());
            JLabel reference = new JLabel("In reply to " + parent.getAuthorID()
                    + " (reply #" + parent.getPostID() + ")");
            reference.putClientProperty("html.disable", true);
            reference.setForeground(new Color(0x64748B));
            header.add(reference);
        }
        panel.add(header, BorderLayout.NORTH);
        panel.add(textArea(post.getPostContent()), BorderLayout.CENTER);
        JButton reply = new JButton("Reply");
        UiStyle.button(reply, false);
        reply.addActionListener(e -> selectTarget(post));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        actions.add(reply);
        panel.add(actions, BorderLayout.SOUTH);
        // The scroll pane sets the width; keep each reply at its natural height.
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, panel.getPreferredSize().height));
        return panel;
    }

    private void selectTarget(Post post) {
        parentPostID = post.getPostID();
        target.setText("Replying to " + post.getAuthorID() + " (reply #" + post.getPostID() + ")");
        target.putClientProperty("html.disable", true);
        cancel.setVisible(true);
        input.requestFocusInWindow();
    }

    private void resetTarget() {
        parentPostID = null;
        target.setText("Replying to the original thread");
        cancel.setVisible(false);
    }

    private void postReply() {
        try {
            // The backend maps null to the main post and rejects blank content.
            service.createPost(threadID, parentPostID, input.getText());
            input.setText("");
            resetTarget();
            refreshHistory();
            // Wait until Swing has laid out the rebuilt history before scrolling to its end.
            SwingUtilities.invokeLater(() -> historyScroll.getVerticalScrollBar().setValue(
                    historyScroll.getVerticalScrollBar().getMaximum()));
        } catch (Exception error) {
            JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot post reply",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}

