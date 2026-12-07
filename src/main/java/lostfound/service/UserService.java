package lostfound.service;

import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Owns registered users. Privileges are data, with no special admin behavior yet. */
public final class UserService {
    private final StorageService storage;
    // The NetID is the unique key; display names may belong to multiple users.
    private final HashMap<String, User> users = new HashMap<>();

    /** Loads saved identities; a fresh application has no users until someone logs in. */
    public UserService(StorageService storage) throws IOException {
        if (storage == null) {
            throw new IllegalArgumentException("Storage is required.");
        }
        this.storage = storage;
        for (User user : storage.loadUsers()) {
            users.put(user.getNetID(), user);
        }
    }

    /** Registers a user; validation or a failed save leaves the map unchanged. */
    public User createUser(String netID, String username) throws IOException {
        User user = new User(netID, username);
        if (users.containsKey(user.getNetID())) {
            throw new IllegalArgumentException("NetID already exists: " + netID);
        }
        // Save first so the running app never advertises an unsaved registration.
        storage.saveUser(user);
        users.put(user.getNetID(), user);
        return user;
    }

    /** First login registers the identity; later logins must supply its original name. */
    public User login(String netID, String username) throws IOException {
        // Reuse model validation and normalization for both new and existing users.
        User entered = new User(netID == null ? null : netID.strip(), username);
        User saved = users.get(entered.getNetID());
        if (saved == null) {
            return createUser(entered.getNetID(), entered.getUsername());
        }
        // equals is case-sensitive. A mismatch never changes the saved name.
        if (!saved.getUsername().equals(entered.getUsername())) {
            throw new IllegalArgumentException("Name does not match the saved user for this NetID.");
        }
        return saved;
    }

    /** Looks up the same identity regardless of the supplied NetID's capitalization. */
    public User getUser(String netID) {
        User user = users.get(netID == null ? null : netID.toLowerCase(Locale.ROOT));
        if (user == null) {
            throw new IllegalArgumentException("Unknown user NetID: " + netID);
        }
        return user;
    }

    /** Returns a separate, sorted list because HashMap has no guaranteed order. */
    public List<User> listUsers() {
        List<User> result = new ArrayList<>(users.values());
        result.sort(Comparator.comparing(User::getNetID));
        return result;
    }
}
