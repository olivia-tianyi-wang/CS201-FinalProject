package lostfound.ui;

import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.service.ThreadService;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.List;
import java.util.Set;
import lostfound.enums.ItemTag;

/** Home window: starts a new thread, applies filters, and opens thread actions. */
public final class MainWindow extends JFrame {
    private final ThreadService service;
    private final JComboBox<String> type = new JComboBox<>(new String[]{"All", "Lost", "Found"});
    private final TagPanel tags = new TagPanel();
    private final JPanel cards = new JPanel(new GridLayout(0, 3, 18, 18));
    private final JLabel status = new JLabel();
    private final JScrollPane scroll;
    // Keep applied filters separate from controls the user is still changing.
    // null represents "All" types; an empty tag set imposes no tag restriction.
    private ThreadType appliedType;
    private Set<ItemTag> appliedTags = Set.of();

    public MainWindow(ThreadService service) {
        super("DKU Lost & Found");
        this.service = service;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        Color background = new Color(0xF5F7FA);
        // BorderLayout divides a container into NORTH, CENTER, SOUTH, EAST and WEST.
        // Nested panels let each part use the layout best suited to its controls.
        JPanel header = new JPanel(new BorderLayout(0, 18));
        JLabel banner = new JLabel("DKU | Lost & Found");
        banner.setOpaque(true);
        banner.setBackground(UiStyle.BLUE);
        banner.setForeground(Color.WHITE);
        banner.setFont(new Font("SansSerif", Font.BOLD, 20));
        banner.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        header.add(banner, BorderLayout.NORTH);
        JPanel introduction = new JPanel(new BorderLayout());
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 6));
        JLabel heading = new JLabel("Campus Lost & Found");
        heading.setFont(new Font("SansSerif", Font.BOLD, 26));
        titles.add(heading);
        JLabel subtitle = new JLabel("Find what you lost. Return what you found.");
        subtitle.setForeground(new Color(0x64748B));
        subtitle.setText(service.getCurrentUser() + " | Find what you lost. Return what you found.");
        titles.add(subtitle);
        introduction.add(titles, BorderLayout.CENTER);
        JButton create = new JButton("New Thread");
        // A lambda supplies the callback Swing runs when the button is clicked.
        create.addActionListener(e -> openCreateDialog());
        UiStyle.button(create, true);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 8));
        actions.add(create);
        JButton logout = new JButton("Log Out");
        UiStyle.button(logout, false);
        logout.addActionListener(e -> {
            // Dispose owned dialogs so no old identity or reply target can be reused.
            for (Window window : getOwnedWindows()) window.dispose();
            dispose();
            lostfound.Main.showLogin();
        });
        actions.add(logout);
        introduction.add(actions, BorderLayout.EAST);
        header.add(introduction, BorderLayout.CENTER);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        filters.add(new JLabel("Type"));
        filters.add(type);
        filters.add(tags);
        JButton apply = new JButton("Apply Filters");
        apply.addActionListener(e -> applyFilters());
        UiStyle.button(apply, true);
        filters.add(apply);
        header.add(filters, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        cards.setBackground(background);
        // FlowLayout keeps a short final row from stretching to fill the window.
        JPanel cardArea = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        cardArea.setBackground(background);
        cardArea.add(cards);
        scroll = new JScrollPane(cardArea);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                updateCardColumns();
            }
        });
        add(scroll, BorderLayout.CENTER);
        status.setForeground(new Color(0x64748B));
        add(status, BorderLayout.SOUTH);
        UiStyle.window(getRootPane());
        getContentPane().setBackground(background);
        setSize(1030, 800);
        setMinimumSize(new Dimension(800, 550));
        setLocationRelativeTo(null);
        refreshThreadList();
    }

    private void applyFilters() {
        // Filter controls take effect only after Apply Filters is clicked.
        appliedType = type.getSelectedIndex() == 0 ? null
                : type.getSelectedIndex() == 1 ? ThreadType.LOST : ThreadType.FOUND;
        appliedTags = tags.selectedTags();
        refreshThreadList();
    }

    /** Rebuilds cards from current snapshots after a save, filter change or timer tick. */
    void refreshThreadList() {
        cards.removeAll();
        List<DiscussionThread> matches = service.searchThreads(appliedType, appliedTags);
        // Completed threads stay saved but are not shown in the home list.
        matches.removeIf(thread -> thread.getStatus() != lostfound.enums.ThreadStatus.OPEN);
        for (DiscussionThread thread : matches) {
            // Pass actions to each card so the window remains responsible for dialogs.
            cards.add(new ThreadCard(thread, service, () -> showThread(thread.getThreadID()),
                    () -> openReplyDialog(thread.getThreadID())));
        }
        status.setText(matches.isEmpty() ? "0 threads | No threads match the current filters."
                : matches.size() + " thread(s)");
        updateCardColumns();
    }

    private void updateCardColumns() {
        int available = scroll.getViewport().getWidth();
        // One card needs 290 pixels plus an 18-pixel gap; clamp to 1 through 3 columns.
        int columns = Math.max(1, Math.min(3, (available + 18) / 308));
        // Fixed columns leave unused space in a short final row.
        int count = cards.getComponentCount();
        // Integer division rounds down; adding columns - 1 rounds the row count up.
        int rows = Math.max(1, (count + columns - 1) / columns);
        int cardHeight = ThreadCard.CARD_MIN_HEIGHT;
        for (Component card : cards.getComponents()) {
            cardHeight = Math.max(cardHeight, card.getPreferredSize().height);
        }
        cards.setLayout(new GridLayout(0, columns, 18, 18));
        cards.setPreferredSize(new Dimension(columns * 290 + (columns - 1) * 18,
                count == 0 ? 0 : rows * cardHeight + (rows - 1) * 18));
        // revalidate recalculates layout; repaint schedules drawing of the new contents.
        cards.revalidate();
        cards.repaint();
    }

    private void openCreateDialog() {
        new CreateThreadDialog(this, service).setVisible(true);
    }

    private void openReplyDialog(long threadID) {
        new ReplyDialog(this, service, threadID).setVisible(true);
    }

    private void showThread(long threadID) {
        new ThreadDetailsDialog(this, service, threadID).setVisible(true);
    }
}
