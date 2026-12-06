package lostfound.storage;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/** Stores one complete thread per UTF-8 Properties file. */
public class StorageService {
    private final Path threadDirectory;

    /** dataDirectory is the data root; thread files go in its threads subdirectory. */
    public StorageService(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new IllegalArgumentException("Data directory is required.");
        }
        this.threadDirectory = dataDirectory.toAbsolutePath().normalize().resolve("threads");
    }

    public List<DiscussionThread> loadThreads() throws IOException {
        List<DiscussionThread> threads = new ArrayList<>();
        if (Files.notExists(threadDirectory)) {
            return threads;
        }

        Set<Long> threadIDs = new HashSet<>();
        Set<Long> postIDs = new HashSet<>();
        // The filter ignores .gitkeep and incomplete temporary files.
        try (DirectoryStream<Path> files = Files.newDirectoryStream(threadDirectory, "*.properties")) {
            for (Path file : files) {
                DiscussionThread thread = readThread(file);
                if (!threadIDs.add(thread.getThreadID())) {
                    throw new IOException("Duplicate thread ID in saved data: " + thread.getThreadID());
                }
                for (Post post : thread.getPosts()) {
                    if (!postIDs.add(post.getPostID())) {
                        throw new IOException("Duplicate post ID in saved data: " + post.getPostID());
                    }
                }
                threads.add(thread);
            }
        }
        threads.sort(Comparator.comparingLong(DiscussionThread::getThreadID));
        return threads;
    }

    public void saveThread(DiscussionThread thread) throws IOException {
        if (thread == null) {
            throw new IllegalArgumentException("Thread is required.");
        }
        Properties properties = toProperties(thread);
        Files.createDirectories(threadDirectory);
        Path target = threadFile(thread.getThreadID());
        Path temporary = Files.createTempFile(threadDirectory, thread.getThreadID() + "-", ".tmp");

        try {
            // Closing the writer completes the temporary file before replacement.
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "Lost-and-found thread " + thread.getThreadID());
            }
            // Atomic replacement exposes either the old complete file or the new one.
            // If the filesystem cannot do this, IOException reaches the caller.
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public void deleteThread(long threadID) throws IOException {
        Files.deleteIfExists(threadFile(threadID));
    }

    private Path threadFile(long threadID) {
        if (threadID <= 0) {
            throw new IllegalArgumentException("Thread ID must be positive.");
        }
        return threadDirectory.resolve(threadID + ".properties");
    }

    private Properties toProperties(DiscussionThread thread) {
        Properties properties = new Properties();
        properties.setProperty("threadID", Long.toString(thread.getThreadID()));
        properties.setProperty("authorID", thread.getAuthorID());
        properties.setProperty("title", thread.getTitle());
        properties.setProperty("threadType", thread.getThreadType().name());
        properties.setProperty("location", thread.getLocation());
        properties.setProperty("eventTime", thread.getEventTime().toString());
        properties.setProperty("imagePath", thread.getImagePath());
        List<String> tagNames = new ArrayList<>();
        Set<ItemTag> tags = thread.getTags();
        for (ItemTag tag : ItemTag.values()) {
            if (tags.contains(tag)) {
                tagNames.add(tag.name());
            }
        }
        properties.setProperty("tags", String.join(",", tagNames));
        properties.setProperty("creationTime", thread.getCreationTime().toString());
        properties.setProperty("mainPostID", Long.toString(thread.getMainPost().getPostID()));

        for (Post post : thread.getPosts()) {
            String prefix = "posts." + post.getPostID() + ".";
            properties.setProperty(prefix + "postID", Long.toString(post.getPostID()));
            properties.setProperty(prefix + "threadID", Long.toString(post.getThreadID()));
            properties.setProperty(prefix + "authorID", post.getAuthorID());
            // An empty value represents null only for the main post.
            String parentID = post.getParentPostID() == null
                    ? "" : Long.toString(post.getParentPostID());
            properties.setProperty(prefix + "parentPostID", parentID);
            properties.setProperty(prefix + "postContent", post.getPostContent());
            properties.setProperty(prefix + "creationTime", post.getCreationTime().toString());
        }
        return properties;
    }

    private DiscussionThread readThread(Path file) throws IOException {
        Properties properties = new Properties();
        try {
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }

            long threadID = positiveID(required(properties, "threadID"));
            if (!file.getFileName().toString().equals(threadID + ".properties")) {
                throw new IllegalArgumentException("Filename must match the thread ID.");
            }
            String authorID = required(properties, "authorID");
            String title = required(properties, "title");
            ThreadType threadType = ThreadType.valueOf(required(properties, "threadType"));
            String location = required(properties, "location");
            LocalDateTime eventTime = LocalDateTime.parse(required(properties, "eventTime"));
            String imagePath = required(properties, "imagePath");
            Set<ItemTag> tags = new HashSet<>();
            for (String name : required(properties, "tags").split(",", -1)) {
                tags.add(ItemTag.valueOf(name));
            }
            LocalDateTime creationTime = LocalDateTime.parse(required(properties, "creationTime"));
            long mainPostID = positiveID(required(properties, "mainPostID"));
            List<Post> posts = new ArrayList<>();

            // Discover post groups from their keys; map/file iteration is not display order.
            for (long groupID : savedPostIDs(properties)) {
                String prefix = "posts." + groupID + ".";
                long postID = positiveID(required(properties, prefix + "postID"));
                if (postID != groupID) {
                    throw new IllegalArgumentException("Post ID must match its property prefix.");
                }
                long postThreadID = positiveID(required(properties, prefix + "threadID"));
                String postAuthorID = required(properties, prefix + "authorID");
                String parentText = required(properties, prefix + "parentPostID");
                Long parentID = parentText.isEmpty() ? null : positiveID(parentText);
                String content = required(properties, prefix + "postContent");
                LocalDateTime postTime = LocalDateTime.parse(required(properties, prefix + "creationTime"));
                posts.add(new Post(postID, postThreadID, postAuthorID, parentID, content, postTime));
            }

            // The model also checks main-post, author and reply-reference integrity.
            return new DiscussionThread(threadID, authorID, title, creationTime,
                    mainPostID, posts, threadType, location, eventTime, imagePath, tags);
        } catch (IllegalArgumentException | DateTimeException exception) {
            // Damaged files are storage errors. Never silently return an empty replacement.
            throw new IOException("Invalid saved thread: " + file + ". " + exception.getMessage(), exception);
        }
    }

    private Set<Long> savedPostIDs(Properties properties) {
        Set<Long> ids = new HashSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("posts.")) {
                continue;
            }
            String[] parts = key.split("\\.", 3);
            if (parts.length != 3 || parts[2].isEmpty()) {
                throw new IllegalArgumentException("Invalid post property: " + key);
            }
            long postID = positiveID(parts[1]);
            if (!parts[1].equals(Long.toString(postID))) {
                throw new IllegalArgumentException("Post prefixes must use plain decimal IDs.");
            }
            ids.add(postID);
        }
        return ids;
    }

    private String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing property: " + key);
        }
        return value;
    }

    private long positiveID(String value) {
        long id = Long.parseLong(value);
        if (id <= 0) {
            throw new IllegalArgumentException("Saved IDs must be positive.");
        }
        return id;
    }
}
