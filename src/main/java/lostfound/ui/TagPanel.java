package lostfound.ui;

import lostfound.enums.ItemTag;
import javax.swing.*;
import java.util.HashSet;
import java.util.Set;
import java.awt.FlowLayout;

/** Shared tag checkboxes used by both the search filters and the creation form. */
final class TagPanel extends JPanel {
    // These parallel arrays must stay in the same order: each box selects tags[i].
    private final JCheckBox[] boxes = {
        new JCheckBox("Electronics"), new JCheckBox("Student ID Card"),
        new JCheckBox("Daily Item")
    };
    private final ItemTag[] tags = {
        ItemTag.ELECTRONICS, ItemTag.STUDENT_ID_CARD, ItemTag.DAILY_ITEM
    };

    TagPanel() {
        this(true);
    }

    TagPanel(boolean showLabel) {
        super(new FlowLayout(FlowLayout.LEFT));
        if (showLabel) add(new JLabel("Tags"));
        for (JCheckBox box : boxes) add(box);
    }

    /** Returns a new set; no checked boxes produces an empty set. */
    Set<ItemTag> selectedTags() {
        Set<ItemTag> selected = new HashSet<>();
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i].isSelected()) selected.add(tags[i]);
        }
        return selected;
    }
}
