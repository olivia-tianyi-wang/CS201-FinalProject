package lostfound.enums;

/** The predefined tags manually selected when publishing a thread. */
public enum ItemTag {
    // Enum constants restrict tags to known categories and provide stable saved names.
    // Add options here, separated by commas; only the last constant ends with a semicolon.
    ELECTRONICS("Electronics"),
    STUDENT_ID_CARD("Student ID Card"),
    DAILY_ITEM("Daily Item"),
    STATIONARY("Stationary");

    private final String displayName;

    ItemTag(String displayName) {
        this.displayName = displayName;
    }

    /** Shared UI label; name() still provides the stable constant saved to disk. */
    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
