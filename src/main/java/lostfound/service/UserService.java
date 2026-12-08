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
        this.storage = storage;
        for (User user : storage.loadUsers()) {
            users.put(user.getNetID(), user);
        }
    }

    /**
     * Registers a new NetID with the default admin flag, which grants no extra actions.
     *
     * @throws IllegalArgumentException if the identity is invalid or the NetID already exists
     * @throws IOException if saving fails; the registration is not added to the map
     */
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

    /**
     * First sign-in registers a user; returning users may change their display name.
     * The UI supplies filled text fields. User validates the name and allowed NetID characters.
     *
     * @return the registered identity, preserving an existing NetID and admin flag
     * @throws IllegalArgumentException if the supplied identity is invalid
     * @throws IOException if a new identity or changed display name cannot be saved
     */
    public User signIn(String netID, String name) throws IOException {
        User entered = new User(netID.strip(), name);
        User saved = users.get(entered.getNetID());
        if (saved == null) {
            return createUser(entered.getNetID(), entered.getUsername());
        }
        if (saved.getUsername().equals(entered.getUsername())) {
            return saved;
        }
        User updated = new User(saved.getNetID(), entered.getUsername(), saved.isAdmin());
        storage.saveUser(updated);
        users.put(entered.getNetID(), updated);
        return updated;
    }

    /**
     * Looks up the same identity regardless of the supplied NetID's capitalization.
     *
     * @throws IllegalArgumentException if no registered identity matches
     */
    public User getUser(String netID) {
        User user = users.get(netID.toLowerCase(Locale.ROOT));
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
