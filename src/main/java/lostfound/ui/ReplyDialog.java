package lostfound.ui;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shows a thread's replies and lets the user add a main-post or nested reply. */
final class ReplyDialog extends JDialog {
    private final ThreadService service;
    private final long threadID;
    private final Map<Long, JLabel> avatars = new HashMap<>();
    private final Map<Long, JPanel> replyRows = new HashMap<>();
    private final Map<JPanel, JTextArea> replyTexts = new HashMap<>();
    private final List<Post> displayedReplies = new ArrayList<>();
    private final JPanel history = new JPanel() {
        @Override protected void paintChildren(Graphics graphics) {
            super.paintChildren(graphics);
            drawConnections(graphics);
        }
    };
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
        history.setBackground(Color.WHITE);
        historyScroll.setBorder(BorderFactory.createEmptyBorder());
        historyScroll.getVerticalScrollBar().setUnitIncrement(20);
        historyScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                updateReplyWidths();
            }
        });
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
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            @Override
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
        avatars.clear();
        replyRows.clear();
        replyTexts.clear();
        displayedReplies.clear();
        DiscussionThread thread = service.getThread(threadID);
        long mainID = thread.getMainPost().getPostID();
        List<Post> posts = service.getPosts(threadID);
        // Group direct children in service order so siblings keep their original order.
        Map<Long, List<Post>> children = new HashMap<>();
        for (Post post : posts) {
            if (post.getParentPostID() != null) {
                children.computeIfAbsent(post.getParentPostID(), key -> new ArrayList<>()).add(post);
            }
        }
        heading.setText("Replies (" + (posts.size() - 1) + ")");
        addReplies(children, mainID, 0, thread, mainID);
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
        updateReplyWidths();
        history.revalidate();
        history.repaint();
    }

    private void addReplies(Map<Long, List<Post>> children, long parentID, int depth,
                            DiscussionThread thread, long mainID) {
        // Show each reply before its children, one level further right for each parent.
        for (Post post : children.getOrDefault(parentID, List.of())) {
            JPanel row = replyPanel(post, thread, mainID, depth);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            history.add(row);
            replyRows.put(post.getPostID(), row);
            displayedReplies.add(post);
            addReplies(children, post.getPostID(), depth + 1, thread, mainID);
        }
    }

    /** Size each wrapped text using the current viewport width, then fit its row to it. */
    private void updateReplyWidths() {
        int width = historyScroll.getViewport().getWidth();
        if (width <= 0) width = 620;
        for (Map.Entry<JPanel, JTextArea> entry : replyTexts.entrySet()) {
            JPanel row = entry.getKey();
            JTextArea text = entry.getValue();
            Insets padding = row.getInsets();
            int textWidth = Math.max(140, width - padding.left - padding.right - 36 - 12);
            text.setPreferredSize(null);
            text.setSize(textWidth, Short.MAX_VALUE);
            text.setPreferredSize(new Dimension(textWidth, text.getPreferredSize().height));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        }
        history.revalidate();
        history.repaint();
    }

    private void drawConnections(Graphics graphics) {
        Graphics2D drawing = (Graphics2D) graphics.create();
        drawing.setColor(new Color(0xACBED0));
        drawing.setStroke(new BasicStroke(1.5f));
        for (Post post : displayedReplies) {
            JLabel parent = avatars.get(post.getParentPostID());
            JLabel child = avatars.get(post.getPostID());
            if (parent == null || child == null) continue; // Root replies have no visible parent.
            // Use actual avatar positions so lines stay aligned when text wraps or the window resizes.
            Point start = SwingUtilities.convertPoint(parent, parent.getWidth() / 2, 36, history);
            Point end = SwingUtilities.convertPoint(child, 0, 18, history);
            drawing.drawLine(start.x, start.y, start.x, end.y);
            drawing.drawLine(start.x, end.y, end.x - 4, end.y);
        }
        drawing.dispose();
    }

    /** One comment row; the post ID, not its position, determines its reply target. */
    private JPanel replyPanel(Post post, DiscussionThread thread, long mainID, int depth) {
        JPanel panel = new JPanel(new BorderLayout(12, 6));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(14, 8 + depth * 48, 14, 8));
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
        avatars.put(post.getPostID(), avatar);
        panel.add(avatar, BorderLayout.WEST);
        JPanel content = new JPanel(new BorderLayout(0, 6));
        content.setBackground(Color.WHITE);
        JPanel names = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        names.setBackground(Color.WHITE);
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
        JLabel posted = UiStyle.postedTime(post.getCreationTime());
        names.add(Box.createHorizontalStrut(12));
        names.add(posted);
        content.add(names, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(0, 4));
        body.setBackground(Color.WHITE);
        if (post.getParentPostID() != mainID) {
            JLabel reference = new JLabel("Replying to " + thread.getPost(post.getParentPostID()).getAuthorName());
            reference.putClientProperty("html.disable", true);
            reference.setForeground(new Color(0x64748B));
            body.add(reference, BorderLayout.NORTH);
        }
        JTextArea text = textArea(post.getPostContent());
        text.setBackground(Color.WHITE);
        text.setBorder(BorderFactory.createEmptyBorder());
        replyTexts.put(panel, text);
        body.add(text, BorderLayout.CENTER);
        content.add(body, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        actions.setBackground(Color.WHITE);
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
            Post created = service.createPost(threadID, parentPostID, input.getText());
            input.setText("");
            resetTarget();
            refreshHistory();
            // Wait for layout, then reveal the new reply wherever its parent appears in the tree.
            SwingUtilities.invokeLater(() -> {
                JPanel row = replyRows.get(created.getPostID());
                if (row != null) {
                    historyScroll.validate();
                    int height = Math.min(row.getHeight(), historyScroll.getViewport().getHeight());
                    history.scrollRectToVisible(new Rectangle(0, row.getY(), 1, height));
                }
            });
        } catch (Exception error) {
            JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot post reply",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}

