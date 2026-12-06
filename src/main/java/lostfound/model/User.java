package lostfound.model;

/** A persistent user identity. Display names need not be unique. */
public final class User {
    private final String netID;
    private final String username;
    private final boolean admin;

    public User(String netID, String username) {
        this(netID, username, false);
    }

    public User(String netID, String username, boolean admin) {
        // NetIDs also name user files, so reject path separators and special names.
        if (netID == null || !netID.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("NetID must contain only letters, digits, underscores or hyphens.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username must not be blank.");
        }
        this.netID = netID;
        this.username = username;
        this.admin = admin;
    }

    public String getNetID() {
        return netID;
    }

    public String getUsername() {
        return username;
    }

    public boolean isAdmin() {
        return admin;
    }

    @Override
    public String toString() {
        return username + " (" + netID + ")";
    }
}
