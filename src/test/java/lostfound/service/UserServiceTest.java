package lostfound.service;

import lostfound.model.User;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Checks login rules, persistence and whether failed writes preserve identities. */
class UserServiceTest {
    // JUnit supplies and cleans up a fresh directory so tests do not touch app data.
    @TempDir
    Path directory;

    // @Test marks a method for JUnit to run; assertions describe its expected results.
    @Test
    void freshStartupHasNoUsersAndFirstLoginPersistsAnAdmin() throws IOException {
        StorageService storage = new StorageService(directory);
        UserService users = new UserService(storage);
        assertTrue(users.listUsers().isEmpty());
        assertFalse(Files.exists(directory.resolve("users")));
        User admin = users.login(" Demo123 ", " Test Admin ");
        assertEquals("Test Admin", admin.getUsername());
        assertTrue(admin.isAdmin());
        assertTrue(Files.exists(directory.resolve("users/demo123.properties")));
        assertEquals("Test Admin", new UserService(storage).getUser("demo123").getUsername());
    }

    @Test
    void newUsersDefaultToAdminAndDisplayNamesMayRepeat() throws IOException {
        UserService users = new UserService(new StorageService(directory));
        User first = users.createUser("student1", "同学");
        User second = users.createUser("student2", "同学");
        assertTrue(first.isAdmin());
        assertTrue(second.isAdmin());
        assertTrue(new User("student3", "Test Admin").isAdmin());
        assertEquals("同学", new UserService(new StorageService(directory)).getUser("student2").getUsername());
        users.listUsers().clear();
        assertEquals(2, users.listUsers().size());
    }

    @Test
    void duplicateNetIDsDoNotOverwriteAUser() throws IOException {
        UserService users = new UserService(new StorageService(directory));
        users.createUser("student1", "Original");
        assertThrows(IllegalArgumentException.class, () -> users.createUser("student1", "Replacement"));
        assertThrows(IllegalArgumentException.class, () -> users.createUser("STUDENT1", "Replacement"));
        assertEquals("Original", new UserService(new StorageService(directory)).getUser("student1").getUsername());
    }

    // Run the same validation test once for each string supplied by @ValueSource.
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "../student", "student/name", "student\\name"})
    void rejectsInvalidUserIDs(String id) throws IOException {
        UserService users = new UserService(new StorageService(directory));
        assertThrows(IllegalArgumentException.class, () -> users.createUser(id, "Name"));
        assertTrue(users.listUsers().isEmpty());
    }

    @Test
    void rejectsBlankNamesAndUnknownUsers() throws IOException {
        UserService users = new UserService(new StorageService(directory));
        assertThrows(IllegalArgumentException.class, () -> users.createUser("student", " "));
        assertThrows(IllegalArgumentException.class, () -> users.getUser("missing"));
    }

    @Test
    void loadingNeverPromotesASavedNormalUser() throws IOException {
        StorageService storage = new StorageService(directory);
        storage.saveUser(new User("demo123", "Custom name", false));
        User restored = new UserService(storage).getUser("demo123");
        assertFalse(restored.isAdmin());
        assertEquals("Custom name", restored.getUsername());
    }

    @Test
    void invalidPrivilegeDataIsRejectedWithoutBeingOverwritten() throws IOException {
        Path users = Files.createDirectories(directory.resolve("users"));
        Path file = users.resolve("student.properties");
        Files.writeString(file, "netID=student\nusername=Name\nisAdmin=maybe\n");
        byte[] before = Files.readAllBytes(file);
        assertThrows(IOException.class, () -> new UserService(new StorageService(directory)));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    void failedUserSaveDoesNotPublishTheUser() throws IOException {
        // Override one operation to simulate a disk failure without depending on real failures.
        StorageService storage = new StorageService(directory) {
            @Override
            public void saveUser(User user) throws IOException {
                throw new IOException("Disk failure");
            }
        };
        UserService users = new UserService(storage);
        assertThrows(IOException.class, () -> users.login("student", "Name"));
        assertThrows(IllegalArgumentException.class, () -> users.getUser("student"));
        assertFalse(Files.exists(directory.resolve("users/student.properties")));
    }

    @Test
    void returningLoginIgnoresNetIDCaseAndTrimsNamesWithoutRewriting() throws IOException {
        StorageService storage = new StorageService(directory);
        UserService users = new UserService(storage);
        User first = users.login("STUDENT1", "Alice");
        Path file = directory.resolve("users/student1.properties");
        byte[] before = Files.readAllBytes(file);
        assertSame(first, users.login("student1", " Alice "));
        assertEquals("Alice", new UserService(storage).login("Student1", "Alice").getUsername());
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals(1, users.listUsers().size());
        assertSame(first, users.getUser("STUDENT1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice", "Another name", "", " ", "\t\n"})
    void wrongOrBlankNameCannotLogInOrChangeSavedIdentity(String name) throws IOException {
        StorageService storage = new StorageService(directory);
        UserService users = new UserService(storage);
        users.login("student1", "Alice");
        Path file = directory.resolve("users/student1.properties");
        byte[] before = Files.readAllBytes(file);
        assertThrows(IllegalArgumentException.class, () -> users.login("STUDENT1", name));
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals("Alice", users.getUser("student1").getUsername());
    }

    @Test
    void firstLoginRejectsBlankNameAndNullInputsWithoutSaving() throws IOException {
        UserService users = new UserService(new StorageService(directory));
        assertThrows(IllegalArgumentException.class, () -> users.login("student1", " "));
        assertThrows(IllegalArgumentException.class, () -> users.login("student1", null));
        assertThrows(IllegalArgumentException.class, () -> users.login(null, "Alice"));
        assertTrue(users.listUsers().isEmpty());
    }
}
