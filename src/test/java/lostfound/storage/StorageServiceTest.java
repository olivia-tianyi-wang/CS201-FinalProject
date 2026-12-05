package lostfound.storage;

import lostfound.model.DiscussionThread;
import lostfound.model.User;
import lostfound.service.ThreadService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class StorageServiceTest {
    @TempDir
    Path dataDirectory;

    @ParameterizedTest
    @CsvSource({
            "threadID, 2",
            "threadID, 0",
            "threadID, 9223372036854775808",
            "mainPostID, 99",
            "posts.1.postID, 2",
            "posts.1.threadID, 9",
            "posts.1.parentPostID, 1",
            "posts.2.parentPostID, 999",
            "posts.2.parentPostID, 2",
            "posts.2.parentPostID, 0",
            "posts.2.threadID, 2",
            "posts.2.authorID, other",
            "posts.2.creationTime, invalid-time",
            "creationTime, 2020-01-01T00:00:00Z"
    })
    void rejectsDamagedRecordsWithoutRewritingThem(String key, String value) throws IOException {
        Path file = createThreadWithReply();
        Properties properties = read(file);
        properties.setProperty(key, value);
        write(file, properties);
        byte[] damaged = Files.readAllBytes(file);

        IOException exception = assertThrows(IOException.class,
                () -> new StorageService(dataDirectory).loadThreads());
        assertTrue(exception.getMessage().contains(file.toString()));
        assertArrayEquals(damaged, Files.readAllBytes(file));
    }

    @Test
    void rejectsMissingFieldsInsteadOfInventingDefaults() throws IOException {
        Path file = createThreadWithReply();
        Properties properties = read(file);
        properties.remove("posts.1.parentPostID");
        write(file, properties);

        assertThrows(IOException.class, () -> new StorageService(dataDirectory).loadThreads());
    }

    @Test
    void rejectsDuplicatePostIDsAcrossThreads() throws IOException {
        ThreadService service = new ThreadService(new User("xb1145"), new StorageService(dataDirectory));
        DiscussionThread first = service.createThread("One", "Main one");
        DiscussionThread second = service.createThread("Two", "Main two");
        Path file = dataDirectory.resolve("threads/" + second.getThreadID() + ".properties");
        Properties properties = read(file);
        long duplicateID = first.getMainPost().getPostID();
        String oldPrefix = "posts." + second.getMainPost().getPostID() + ".";
        String newPrefix = "posts." + duplicateID + ".";
        for (String suffix : new String[]{"postID", "threadID", "authorID", "parentPostID", "postContent", "creationTime"}) {
            String value = properties.getProperty(oldPrefix + suffix);
            properties.remove(oldPrefix + suffix);
            properties.setProperty(newPrefix + suffix, value);
        }
        properties.setProperty(newPrefix + "postID", Long.toString(duplicateID));
        properties.setProperty("mainPostID", Long.toString(duplicateID));
        write(file, properties);

        IOException exception = assertThrows(IOException.class,
                () -> new StorageService(dataDirectory).loadThreads());
        assertTrue(exception.getMessage().contains("Duplicate post ID"));
    }

    @Test
    void rejectsMalformedPropertiesEscapes() throws IOException {
        Files.createDirectories(dataDirectory.resolve("threads"));
        Path file = dataDirectory.resolve("threads/1.properties");
        Files.writeString(file, "title=\\uZZZZ", StandardCharsets.UTF_8);

        assertThrows(IOException.class, () -> new StorageService(dataDirectory).loadThreads());
    }

    @Test
    void ignoresPlaceholdersAndTemporaryFiles() throws IOException {
        Path directory = dataDirectory.resolve("threads");
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(".gitkeep"), "");
        Files.writeString(directory.resolve("unfinished.tmp"), "Not a complete record");
        assertTrue(new StorageService(dataDirectory).loadThreads().isEmpty());
    }

    @Test
    void writeFailureDoesNotPublishAThreadOrLeaveTemporaryFiles() throws IOException {
        Path directory = dataDirectory.resolve("threads");
        Path blockedTarget = directory.resolve("1.properties");
        Files.createDirectories(blockedTarget);
        Files.writeString(blockedTarget.resolve("blocker.txt"), "Block replacement");
        // Build a valid candidate in a different temporary data root.
        Path otherRoot = dataDirectory.resolve("candidate-data");
        ThreadService service = new ThreadService(new User("xb1145"), new StorageService(otherRoot));
        DiscussionThread candidate = service.createThread("Title", "Main");

        assertThrows(IOException.class, () -> new StorageService(dataDirectory).saveThread(candidate));
        assertEquals("Block replacement", Files.readString(blockedTarget.resolve("blocker.txt")));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.tmp")) {
            assertFalse(files.iterator().hasNext());
        }
    }

    @Test
    void savingToAFileInsteadOfADirectoryReportsIOException() throws IOException {
        Path candidateRoot = dataDirectory.resolve("candidate-data");
        ThreadService service = new ThreadService(new User("xb1145"), new StorageService(candidateRoot));
        DiscussionThread candidate = service.createThread("Title", "Main");
        Path invalidRoot = dataDirectory.resolve("not-a-directory");
        Files.writeString(invalidRoot, "File blocks the data directory");

        assertThrows(IOException.class, () -> new StorageService(invalidRoot).saveThread(candidate));
        assertEquals("File blocks the data directory", Files.readString(invalidRoot));
    }

    private Path createThreadWithReply() throws IOException {
        ThreadService service = new ThreadService(new User("xb1145"), new StorageService(dataDirectory));
        DiscussionThread thread = service.createThread("Title", "Main");
        service.createPost(thread.getThreadID(), null, "Reply");
        return dataDirectory.resolve("threads/" + thread.getThreadID() + ".properties");
    }

    private Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private void write(Path file, Properties properties) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "Test data");
        }
    }
}
