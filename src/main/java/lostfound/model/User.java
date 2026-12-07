package lostfound.model;

import java.util.Locale;

/** A persistent user identity. Display names need not be unique. */
public final class User {
    // final fields and no setters keep an identity unchanged after construction.
    // netID identifies the record; username is only its display name.
    private final String netID;
    private final String username;
    private final boolean admin;

    /** New users are admins; this release gives admins no additional permissions. */
    public User(String netID, String username) {
        this(netID == null ? null : netID.toLowerCase(Locale.ROOT),
                username == null ? null : username.strip(), true);
    }

    /** Validates the identity before any fields are assigned. */
    public User(String netID, String username, boolean admin) {
        // NetIDs also name user files, so allow only letters, digits, underscores and hyphens.
        if (netID == null || !netID.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("NetID must contain only letters, digits, underscores or hyphens.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username must not be blank.");
        }
        // Preserve the spelling and filename of an existing saved identity.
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

    // @Override lets the compiler check that this replaces Object.toString().
    // Swing lists and combo boxes use this text when displaying a User object.
    @Override
    public String toString() {
        return username + " (" + netID + ")";
    }
}
