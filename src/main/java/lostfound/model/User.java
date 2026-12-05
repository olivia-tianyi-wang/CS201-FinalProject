package lostfound.model;

/** The one administrator configured when the application starts. */
public final class User {
    private final String netID;

    public User(String netID) {
        if (netID == null || netID.isBlank()) {
            throw new IllegalArgumentException("NetID must not be blank.");
        }
        this.netID = netID;
    }

    public String getNetID() {
        return netID;
    }
}
