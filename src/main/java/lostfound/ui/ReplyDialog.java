package lostfound.ui;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.util.List;

/** Shows a thread's replies and lets the user add a main-post or nested reply. */
final class ReplyDialog extends JDialog {
    private final ThreadService service;
    private final long threadID;
    private final JPanel history = new JPanel();
    private final JScrollPane historyScroll = new JScrollPane(history);
    private final JTextArea input = new JTextArea(4, 35);
    private final JLabel target = new JLabel();
    private final JLabel heading = new JLabel();
    private final JPanel targetRow = new JPanel(new BorderLayout(8, 0));
    private final JButton cancel = new JButton("Cancel");
    // null means the next reply targets the main post; clicking Reply selects a post ID.
    private Long parentPostID;

    ReplyDialog(MainWindow owner, ThreadService service, long threadID) {
        super(owner, "Replies", true);
        this.service = service;
        this.threadID = threadID;
        heading.setFont(new Font("SansSerif", Font.BOLD, 24));
        heading.setForeground(UiStyle.BLUE);
        heading.setBorder(BorderFactory.createEmptyBorder(4, 0, 18, 0));
        add(heading, BorderLayout.NORTH);

        // BoxLayout stacks reply panels vertically, allowing different natural heights.
        history.setLayout(new BoxLayout(history, BoxLayout.Y_AXIS));
        historyScroll.setBorder(BorderFactory.createEmptyBorder());
        historyScroll.getVerticalScrollBar().setUnitIncrement(20);
        add(historyScroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        targetRow.add(target, BorderLayout.CENTER);
        UiStyle.button(cancel, false);
        cancel.addActionListener(e -> resetTarget());
        targetRow.add(cancel, BorderLayout.EAST);
        bottom.add(targetRow, BorderLayout.NORTH);
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        // Paint the hint separately so it never becomes submitted text or blocks clicks.
        JLabel hint = new JLabel("Write a reply...") {
            @Override public boolean contains(int x, int y) { return false; }
        };
        hint.setForeground(new Color(0x9CA3AF));
        hint.setVerticalAlignment(SwingConstants.TOP);
        input.setLayout(new BorderLayout());
        input.add(hint);
        input.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { update(); }
            private void update() { hint.setVisible(input.getText().isEmpty()); }
        });
        bottom.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiStyle.BORDER));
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
        setSize(700, 720);
        setMinimumSize(new Dimension(620, 500));
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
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
        // The service returns posts in ID order.
        heading.setText("Replies (" + (posts.size() - 1) + ")");
        for (Post post : posts) {
            if (post.getPostID() == mainID || post.getParentPostID() != mainID) continue;
            JPanel group = new JPanel(new BorderLayout());
            group.setAlignmentX(Component.LEFT_ALIGNMENT);
            group.add(replyPanel(post, thread, mainID, Color.WHITE), BorderLayout.NORTH);
            JPanel nested = new JPanel();
            nested.setLayout(new BoxLayout(nested, BoxLayout.Y_AXIS));
            Color pale = new Color(0xF3F6FA);
            nested.setBackground(pale);
            nested.setBorder(BorderFactory.createEmptyBorder(0, 40, 0, 8));
            // Walk ancestors to group every descendant in one panel, with no extra indentation.
            for (Post child : posts) {
                if (child.getPostID() == mainID || child.getParentPostID() == mainID) continue;
                Post ancestor = child;
                while (ancestor.getParentPostID() != mainID) {
                    ancestor = thread.getPost(ancestor.getParentPostID());
                }
                if (ancestor.getPostID() == post.getPostID()) {
                    nested.add(replyPanel(child, thread, mainID, pale));
                }
            }
            group.add(nested, BorderLayout.CENTER);
            group.setMaximumSize(new Dimension(Integer.MAX_VALUE, group.getPreferredSize().height));
            history.add(group);
        }
        if (posts.size() == 1) {
            JPanel empty = new JPanel(new GridBagLayout());
            JPanel words = new JPanel(new GridLayout(2, 1, 0, 12));
            JLabel title = new JLabel("No replies yet", SwingConstants.CENTER);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
            title.setForeground(new Color(0x64748B));
            words.add(title);
            JLabel subtitle = new JLabel("Be the first to leave a reply.", SwingConstants.CENTER);
            subtitle.setForeground(new Color(0x9CA3AF));
            words.add(subtitle);
            empty.add(words);
            history.add(empty);
        }
        history.add(Box.createVerticalGlue());
        history.revalidate();
        history.repaint();
    }

    /** One comment row; nesting changes only its background, never its reply target. */
    private JPanel replyPanel(Post post, DiscussionThread thread, long mainID, Color background) {
        JPanel panel = new JPanel(new BorderLayout(12, 6));
        panel.setBackground(background);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                BorderFactory.createEmptyBorder(14, 8, 14, 8)));
        JLabel avatar = new JLabel(new Icon() {
            public int getIconWidth() { return 36; }
            public int getIconHeight() { return 36; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D draw = (Graphics2D) g.create();
                draw.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                draw.setColor(new Color(0xE8EDF2));
                draw.fillOval(x, y, 36, 36);
                draw.setColor(new Color(0x94A3B8));
                draw.drawOval(x + 14, y + 8, 8, 8);
                draw.drawArc(x + 10, y + 19, 16, 14, 0, 180);
                draw.dispose();
            }
        });
        avatar.setVerticalAlignment(SwingConstants.TOP);
        panel.add(avatar, BorderLayout.WEST);
        JPanel content = new JPanel(new BorderLayout(0, 6));
        content.setBackground(background);
        JPanel names = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        names.setBackground(background);
        JLabel author = new JLabel(post.getAuthorName());
        author.putClientProperty("html.disable", true);
        author.setFont(author.getFont().deriveFont(Font.BOLD, 17f));
        author.setForeground(UiStyle.BLUE);
        names.add(author);
        if (post.getAuthorID().equals(thread.getAuthorID())) {
            JLabel badge = new JLabel("  Author  ");
            badge.setForeground(UiStyle.BLUE);
            badge.setOpaque(true);
            badge.setBackground(new Color(0xE5ECFA));
            names.add(badge);
        }
        content.add(names, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(0, 4));
        body.setBackground(background);
        if (post.getParentPostID() != mainID) {
            JLabel reference = new JLabel("Replying to " + thread.getPost(post.getParentPostID()).getAuthorName());
            reference.putClientProperty("html.disable", true);
            reference.setForeground(new Color(0x64748B));
            body.add(reference, BorderLayout.NORTH);
        }
        JTextArea text = textArea(post.getPostContent());
        text.setBackground(background);
        text.setBorder(BorderFactory.createEmptyBorder());
        body.add(text, BorderLayout.CENTER);
        content.add(body, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        actions.setBackground(background);
        JButton reply = new JButton("Reply");
        reply.setForeground(UiStyle.BLUE);
        reply.setBorderPainted(false);
        reply.setContentAreaFilled(false);
        reply.setMargin(new Insets(0, 0, 0, 0));
        // Reply on a comment makes the next submitted post its child.
        reply.addActionListener(e -> selectTarget(post));
        actions.add(reply);
        content.add(actions, BorderLayout.SOUTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void selectTarget(Post post) {
        parentPostID = post.getPostID();
        // Keep the actual post ID; names and list positions are not unique identifiers.
        target.setText("Replying to " + post.getAuthorName());
        targetRow.setVisible(true);
        target.putClientProperty("html.disable", true);
        cancel.setVisible(true);
        input.requestFocusInWindow();
    }

    private void resetTarget() {
        parentPostID = null;
        target.setText("");
        targetRow.setVisible(false);
        cancel.setVisible(false);
    }

    private void postReply() {
        try {
            // No selected comment means a reply to the main post; otherwise keep its parent ID.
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

