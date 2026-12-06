package lostfound.ui;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.service.ThreadService;
import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.util.HashMap;

final class ThreadDetailsDialog extends JDialog {
    private final MainWindow owner;
    private final ThreadService service;
    private final long threadID;
    private final JTextArea information = new JTextArea(8, 50);
    private final JTextArea postText = new JTextArea(5, 50);
    private final JTextArea reply = new JTextArea(4, 50);
    private final JTree posts = new JTree();
    private final HashMap<Long, DefaultMutableTreeNode> nodes = new HashMap<>();

    ThreadDetailsDialog(MainWindow owner, ThreadService service, long threadID) {
        super(owner, "Thread Details", true);
        this.owner = owner;
        this.service = service;
        this.threadID = threadID;
        information.setEditable(false);
        postText.setEditable(false);
        information.setLineWrap(true);
        postText.setLineWrap(true);
        reply.setLineWrap(true);
        postText.setWrapStyleWord(true);
        reply.setWrapStyleWord(true);
        add(new JScrollPane(information), BorderLayout.NORTH);
        JPanel center = new JPanel(new GridLayout(2, 1));
        center.add(new JScrollPane(posts));
        center.add(new JScrollPane(postText));
        add(center, BorderLayout.CENTER);
        posts.addTreeSelectionListener(e -> showPost());
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(new JLabel("Reply to selected post (select the root for the main post)"), BorderLayout.NORTH);
        bottom.add(new JScrollPane(reply), BorderLayout.CENTER);
        JPanel buttons = new JPanel();
        JButton send = new JButton("Reply");
        send.addActionListener(e -> sendReply());
        JButton delete = new JButton("Delete Thread");
        delete.addActionListener(e -> deleteThread());
        buttons.add(send);
        buttons.add(delete);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        refreshDetails();
        UiStyle.button(send, true);
        UiStyle.button(delete, false);
        UiStyle.window(getRootPane());
        setSize(700, 700);
        setLocationRelativeTo(owner);
    }

    private void refreshDetails() {
        DiscussionThread thread = service.getThread(threadID);
        information.setText("Title: " + thread.getTitle() + "\nType: " + thread.getThreadType()
                + "\nAuthor: " + thread.getAuthorID() + "\nCreated: " + thread.getCreationTime()
                + "\nLocation: " + thread.getLocation() + "\nEvent Date (Beijing): " + thread.getEventTime().toLocalDate()
                + "\nTags: " + thread.getTags() + "\nImage: " + thread.getImagePath());
        information.setCaretPosition(0);
        nodes.clear();
        DefaultMutableTreeNode root = null;
        // The backend returns posts in ID order, with parents before their children.
        for (Post post : service.getPosts(threadID)) {
            DefaultMutableTreeNode node = new DefaultMutableTreeNode(new PostLabel(post));
            nodes.put(post.getPostID(), node);
            if (post.getParentPostID() == null) root = node;
            else nodes.get(post.getParentPostID()).add(node);
        }
        posts.setModel(new DefaultTreeModel(root));
        for (int i = 0; i < posts.getRowCount(); i++) posts.expandRow(i);
        posts.setSelectionRow(0);
    }

    private Post selectedPost() {
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) posts.getLastSelectedPathComponent();
        return node == null ? null : ((PostLabel) node.getUserObject()).post;
    }

    private void showPost() {
        Post post = selectedPost();
        postText.setText(post == null ? "" : "Post #" + post.getPostID()
                + " | " + post.getAuthorID() + " | " + post.getCreationTime()
                + "\n" + post.getPostContent());
        postText.setCaretPosition(0);
    }

    private void sendReply() {
        Post parent = selectedPost();
        if (parent == null) {
            JOptionPane.showMessageDialog(this, "Select a post to reply to.");
            return;
        }
        try {
            service.createPost(threadID, parent.getPostID(), reply.getText());
            reply.setText("");
            refreshDetails();
        } catch (Exception error) {
            showError(error);
        }
    }

    private void deleteThread() {
        if (JOptionPane.showConfirmDialog(this, "Delete this thread and all replies?",
                "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            service.deleteThread(threadID);
            owner.refreshThreadList();
            dispose();
        } catch (Exception error) {
            showError(error);
        }
    }

    private void showError(Exception error) {
        JOptionPane.showMessageDialog(this, error.getMessage(), "Operation failed", JOptionPane.ERROR_MESSAGE);
    }

    private static final class PostLabel {
        private final Post post;
        PostLabel(Post post) { this.post = post; }
        @Override
        public String toString() {
            String text = post.getPostContent().replace('\n', ' ').replace('\r', ' ');
            if (text.length() > 80) text = text.substring(0, 80) + "...";
            return "#" + post.getPostID() + " " + text;
        }
    }
}


