package lostfound.service;

import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Owns registered users. Privileges are data, with no special admin behavior yet. */
public final class UserService {
    private final StorageService storage;
    private final HashMap<String, User> users = new HashMap<>();

    public UserService(StorageService storage) throws IOException {
        if (storage == null) {
            throw new IllegalArgumentException("Storage is required.");
        }
        this.storage = storage;
        for (User user : storage.loadUsers()) {
            users.put(user.getNetID(), user);
        }
        if (!users.containsKey("demo123")) {
            User testAdmin = new User("demo123", "Test Admin", true);
            storage.saveUser(testAdmin);
            users.put(testAdmin.getNetID(), testAdmin);
        }
    }

    public User createUser(String netID, String username) throws IOException {
        User user = new User(netID, username);
        // Windows filenames are case-insensitive. Prevent equivalent NetID filenames.
        for (String existing : users.keySet()) {
            if (existing.equalsIgnoreCase(netID)) {
                throw new IllegalArgumentException("NetID already exists: " + netID);
            }
        }
        storage.saveUser(user);
        users.put(netID, user);
        return user;
    }

    public User getUser(String netID) {
        User user = users.get(netID);
        if (user == null) {
            throw new IllegalArgumentException("Unknown user NetID: " + netID);
        }
        return user;
    }

    public List<User> listUsers() {
        List<User> result = new ArrayList<>(users.values());
        result.sort(Comparator.comparing(User::getNetID));
        return result;
    }
}
