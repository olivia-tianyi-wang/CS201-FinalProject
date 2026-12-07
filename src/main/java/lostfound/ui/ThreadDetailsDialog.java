package lostfound.ui;

import lostfound.enums.ThreadStatus;
import lostfound.model.DiscussionThread;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;

/** Shows the original description and actions available while a thread is OPEN. */
final class ThreadDetailsDialog extends JDialog {
    ThreadDetailsDialog(MainWindow owner, ThreadService service, long threadID) {
        super(owner, "Description", true);
        DiscussionThread thread = service.getThread(threadID);
        JPanel authorInfo = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JLabel author = new JLabel("By: " + thread.getMainPost().getAuthorName() + "   ");
        author.putClientProperty("html.disable", true);
        authorInfo.add(author);
        authorInfo.add(UiStyle.postedTime(thread.getCreationTime()));
        add(authorInfo, BorderLayout.NORTH);
        // The creation form saves the description in the root post.
        JTextArea description = new JTextArea(thread.getMainPost().getPostContent(), 10, 36);
        description.setEditable(false);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setCaretPosition(0);
        add(new JScrollPane(description), BorderLayout.CENTER);
        // Every signed-in user may complete or delete an OPEN thread.
        if (thread.getStatus() == ThreadStatus.OPEN) {
            JPanel actions = new JPanel(new GridLayout(1, 2, 12, 0));
            JButton complete = new JButton("Mark Completed");
            JButton delete = new JButton("Delete");
            // Completion records the signed-in user and closes this dialog after saving.
            complete.addActionListener(e -> {
                try {
                    service.completeThread(threadID, service.getCurrentUser().getNetID(), service.now());
                    owner.refreshThreadList();
                    dispose();
                } catch (Exception error) {
                    JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot complete thread", JOptionPane.ERROR_MESSAGE);
                }
            });
            delete.addActionListener(e -> {
                // Choosing No leaves both the saved thread and this dialog unchanged.
                if (JOptionPane.showConfirmDialog(this, "Delete this thread?", "Delete",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                try {
                    service.deleteThread(threadID);
                    owner.refreshThreadList();
                    dispose();
                } catch (Exception error) {
                    JOptionPane.showMessageDialog(this, error.getMessage(), "Cannot delete thread", JOptionPane.ERROR_MESSAGE);
                }
            });
            UiStyle.button(complete, true);
            UiStyle.button(delete, false);
            actions.add(complete);
            actions.add(delete);
            add(actions, BorderLayout.SOUTH);
        }
        UiStyle.window(getRootPane());
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setLocationRelativeTo(owner);
    }
}
