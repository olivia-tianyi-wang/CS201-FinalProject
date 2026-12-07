package lostfound.enums;

/** OVERDUE is calculated from the clock; only OPEN and COMPLETED are saved. */
public enum ThreadStatus {
    /** Saved unresolved state; the display may show OVERDUE when its deadline passes. */
    OPEN,
    /** Display state for an open thread whose deadline has been reached. */
    OVERDUE,
    /** Permanently resolved; completion details are stored with the thread. */
    COMPLETED
}
