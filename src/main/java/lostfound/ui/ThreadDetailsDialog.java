package lostfound.ui;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.enums.ThreadStatus;
import lostfound.enums.ThreadType;
import lostfound.service.ThreadService;
import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.util.HashMap;

/** Displays full metadata, a reply tree and creator actions for one thread ID. */
final class ThreadDetailsDialog extends JDialog {
    private final MainWindow owner;
    private final ThreadService service;
    private final long threadID;
    // Five visible rows keep metadata compact; the scroll pane exposes the remaining lines.
    private final JTextArea information = new JTextArea(5, 50);
    private final JTextArea postText = new JTextArea(5, 50);
    private final JTextArea reply = new JTextArea(4, 50);
    private final JTree posts = new JTree();
    // Index tree nodes by post ID so each reply can find its parent in average O(1) time.
    private final HashMap<Long, DefaultMutableTreeNode> nodes = new HashMap<>();
    private final JList<String> attachments = new JList<>();
    private final JButton expiration = new JButton("Edit Expiration");
    private final JButton reward = new JButton("Edit Reward");
    private final JButton complete = new JButton("Mark Completed");

    ThreadDetailsDialog(MainWindow owner, ThreadService service, long threadID) {
        super(owner, "Thread Details", true);
        this.owner = owner;
        this.service = service;
        this.threadID = threadID;
        information.setEditable(false);
        postText.setEditable(false);
        information.setLineWrap(true);
        information.setWrapStyleWord(true);
        postText.setLineWrap(true);
        reply.setLineWrap(true);
        postText.setWrapStyleWord(true);
        reply.setWrapStyleWord(true);
        JPanel details = new JPanel(new BorderLayout(0, 6));
        details.add(new JScrollPane(information), BorderLayout.CENTER);
        JPanel attachmentPanel = new JPanel(new BorderLayout(6, 0));
        attachments.setVisibleRowCount(2);
        attachmentPanel.add(new JScrollPane(attachments), BorderLayout.CENTER);
        JButton open = new JButton("Open Attachment");
        open.addActionListener(e -> openAttachment());
        UiStyle.button(open, false);
        attachmentPanel.add(open, BorderLayout.EAST);
        details.add(attachmentPanel, BorderLayout.SOUTH);
        add(details, BorderLayout.NORTH);
        JPanel center = new JPanel(new GridLayout(2, 1));
        center.add(new JScrollPane(posts));
        center.add(new JScrollPane(postText));
        add(center, BorderLayout.CENTER);
        posts.addTreeSelectionListener(e -> showPost());
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(new JLabel("Reply to selected post (select the root for the main post)"), BorderLayout.NORTH);
        bottom.add(new JScrollPane(reply), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new GridLayout(0, 3, 8, 8));
        JButton send = new JButton("Reply");
        send.addActionListener(e -> sendReply());
        JButton delete = new JButton("Delete Thread");
        delete.setEnabled(service.isCreator(threadID));
        delete.addActionListener(e -> deleteThread());
        buttons.add(send);
        buttons.add(delete);
        expiration.addActionListener(e -> editExpiration());
        reward.addActionListener(e -> editReward());
        complete.addActionListener(e -> completeThread());
        buttons.add(expiration);
        buttons.add(reward);
        buttons.add(complete);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        refreshDetails();
        UiStyle.button(send, true);
        UiStyle.button(delete, false);
        UiStyle.button(expiration, false);
        UiStyle.button(reward, false);
        UiStyle.button(complete, true);
        UiStyle.window(getRootPane());
        setSize(800, 850);
        setLocationRelativeTo(owner);
    }

    /** Fetches the latest snapshot and rebuilds both metadata and the Swing tree. */
    private void refreshDetails() {
        DiscussionThread thread = service.getThread(threadID);
        information.setText("Title: " + thread.getTitle() + "\nType: " + thread.getThreadType()
                + "\nCreator: " + service.getUser(thread.getAuthorID()) + "\nCreated (Beijing): " + thread.getCreationTime()
                + "\nLocation: " + thread.getLocation() + "\nStatus: " + service.getStatus(threadID)
                + "\nExpires (Beijing): " + (thread.getExpirationTime() == null ? "Never" : thread.getExpirationTime())
                + "\nTags: " + thread.getTags()
                + (thread.getThreadType() == ThreadType.LOST ? "\nReward offered: " + thread.isRewardOffered() : "")
                + (thread.getCompletedBy() == null ? "" : "\nCompleted by: "
                        + service.getUser(thread.getCompletedBy()) + "\nCompleted (Beijing): " + thread.getCompletionTime()));
        information.setCaretPosition(0);
        attachments.setListData(thread.getAttachmentPaths().toArray(new String[0]));
        // Disable invalid actions for clarity; the service also enforces these permissions.
        boolean editable = service.isCreator(threadID) && thread.getStatus() != ThreadStatus.COMPLETED;
        expiration.setEnabled(editable);
        reward.setEnabled(editable && thread.getThreadType() == ThreadType.LOST);
        complete.setEnabled(editable);
        nodes.clear();
        DefaultMutableTreeNode root = null;
        // The backend returns posts in ID order, with parents before their children.
        for (Post post : service.getPosts(threadID)) {
            DefaultMutableTreeNode node = new DefaultMutableTreeNode(new PostLabel(post));
            nodes.put(post.getPostID(), node);
            // The main post is the root. Earlier parent IDs mean its node already exists.
            if (post.getParentPostID() == null) root = node;
            else nodes.get(post.getParentPostID()).add(node);
        }
        // JTree renders the Swing tree model; it does not modify the backend's posts.
        posts.setModel(new DefaultTreeModel(root));
        for (int i = 0; i < posts.getRowCount(); i++) posts.expandRow(i);
        posts.setSelectionRow(0);
    }

    private void openAttachment() {
        String path = attachments.getSelectedValue();
        if (path == null) {
            JOptionPane.showMessageDialog(this, "Select an attachment first.");
            return;
        }
        try {
            // Resolve the stored relative path and use the operating system's default app.
            Desktop.getDesktop().open(service.resolveAttachment(path).toFile());
        } catch (Exception error) {
            showError(error);
        }
    }

    private void editExpiration() {
        DiscussionThread thread = service.getThread(threadID);
        JCheckBox never = new JCheckBox("Never expires", thread.getExpirationTime() == null);
        // Start with a future date when the old deadline has passed or is absent.
        DateTimePanel time = new DateTimePanel(thread.getExpirationTime() == null
                || !thread.getExpirationTime().isAfter(service.now())
                ? service.now().plusMonths(1) : thread.getExpirationTime());
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 8));
        fields.add(never);
        fields.add(new JLabel("Expiration time (Beijing)"));
        fields.add(time);
        if (JOptionPane.showConfirmDialog(this, fields, "Edit Expiration",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            service.updateExpiration(threadID, never.isSelected() ? null : time.selectedTime());
            refreshDetails();
            owner.refreshThreadList();
        } catch (Exception error) {
            showError(error);
        }
    }

    private void editReward() {
        JCheckBox offered = new JCheckBox("Reward offered", service.getThread(threadID).isRewardOffered());
        if (JOptionPane.showConfirmDialog(this, offered, "Edit Reward",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            service.updateRewardOffered(threadID, offered.isSelected());
            refreshDetails();
            owner.refreshThreadList();
        } catch (Exception error) {
            showError(error);
        }
    }

    private void completeThread() {
        JComboBox<User> user = new JComboBox<>(service.listUsers().toArray(new User[0]));
        user.setSelectedItem(service.getCurrentUser());
        DateTimePanel time = new DateTimePanel(service.now());
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 8));
        fields.add(new JLabel("User who completed this thread"));
        fields.add(user);
        fields.add(new JLabel("Completion time (Beijing)"));
        fields.add(time);
        fields.add(new JLabel("Completion is permanent. This thread cannot be reopened."));
        if (JOptionPane.showConfirmDialog(this, fields, "Mark Completed",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            User selected = (User) user.getSelectedItem();
            service.completeThread(threadID, selected.getNetID(), time.selectedTime());
            refreshDetails();
            owner.refreshThreadList();
        } catch (Exception error) {
            showError(error);
        }
    }

    /** Retrieves the original Post kept inside the selected node's display wrapper. */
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

    // A wrapper gives JTree a short label while keeping the complete Post for selection.
    // static means the wrapper does not require a reference to its enclosing dialog.
    private static final class PostLabel {
        private final Post post;
        PostLabel(Post post) { this.post = post; }
        @Override
        public String toString() {
            // Shorten only the tree label; the stored content and full text remain intact.
            String text = post.getPostContent().replace('\n', ' ').replace('\r', ' ');
            if (text.length() > 80) text = text.substring(0, 80) + "...";
            return "#" + post.getPostID() + " " + text;
        }
    }
}


