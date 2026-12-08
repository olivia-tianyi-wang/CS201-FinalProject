package lostfound.ui;

import lostfound.enums.ItemTag;
import javax.swing.*;
import java.util.HashSet;
import java.util.Set;
import java.awt.FlowLayout;

/** Shared tag checkboxes used by both the search filters and the creation form. */
final class TagPanel extends JPanel {
    // values() includes every enum constant in declaration order, including new options.
    private final ItemTag[] tags = ItemTag.values();
    private final JCheckBox[] boxes = new JCheckBox[tags.length];

    TagPanel() {
        this(true);
    }

    TagPanel(boolean showLabel) {
        super(new FlowLayout(FlowLayout.LEFT));
        if (showLabel) add(new JLabel("Tags"));
        for (int i = 0; i < tags.length; i++) {
            // Each checkbox uses the enum's display label and selects the same array index.
            boxes[i] = new JCheckBox(tags[i].getDisplayName());
            add(boxes[i]);
        }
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
