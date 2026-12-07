package lostfound.storage;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.enums.ThreadStatus;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;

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
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

/**
 * Stores users and complete thread folders under one movable data root.
 * Java Properties provides key/value text storage and escapes multiline content.
 * Services decide when to save; this class converts records to and from files.
 */
public class StorageService {
    private final Path dataDirectory;
    private final Path threadDirectory;
    private final Path userDirectory;

    /** dataDirectory is the data root; thread files go in its threads subdirectory. */
    public StorageService(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new IllegalArgumentException("Data directory is required.");
        }
        this.dataDirectory = dataDirectory.normalize();
        this.threadDirectory = this.dataDirectory.resolve("threads");
        this.userDirectory = this.dataDirectory.resolve("users");
    }

    /** Resolve a stored reference only when reading or opening an attachment. */
    public Path resolveAttachment(String relativePath) {
        Path path = Path.of(relativePath);
        if (path.isAbsolute() || !path.normalize().equals(path)
                || path.getNameCount() != 3 || !path.getName(0).toString().equals("threads")
                || !path.getName(1).toString().matches("[1-9][0-9]*")
                || relativePath.contains("\\")) {
            throw new IllegalArgumentException("Invalid relative attachment path.");
        }
        return dataDirectory.resolve(path);
    }

    /** Loads users in directory order; UserService sorts them when preparing a display list. */
    public List<User> loadUsers() throws IOException {
        List<User> users = new ArrayList<>();
        if (Files.notExists(userDirectory)) {
            return users;
        }
        // try-with-resources closes the directory stream even when loading throws.
        try (DirectoryStream<Path> files = Files.newDirectoryStream(userDirectory, "*.properties")) {
            for (Path file : files) {
                try {
                    Properties properties = readProperties(file);
                    String admin = required(properties, "isAdmin");
                    if (!admin.equals("true") && !admin.equals("false")) {
                        throw new IllegalArgumentException("isAdmin must be true or false.");
                    }
                    // Constructors validate loaded records just like newly entered data.
                    User user = new User(required(properties, "netID"),
                            required(properties, "username"), Boolean.parseBoolean(admin));
                    users.add(user);
                } catch (IllegalArgumentException error) {
                    throw new IOException("Invalid saved user: " + file + ". " + error.getMessage(), error);
                }
            }
        }
        return users;
    }

    public void saveUser(User user) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("netID", user.getNetID());
        properties.setProperty("username", user.getUsername());
        properties.setProperty("isAdmin", Boolean.toString(user.isAdmin()));
        saveProperties(userDirectory.resolve(user.getNetID() + ".properties"), properties);
    }

    /** Create the folder, copy attachments, then save metadata. Roll back failed creation. */
    public void createThread(DiscussionThread thread, List<Path> sources) throws IOException {
        if (sources.size() != thread.getAttachmentPaths().size()) {
            throw new IllegalArgumentException("Each attachment needs a source file.");
        }
        Files.createDirectories(threadDirectory);
        Path folder = threadDirectory.resolve(Long.toString(thread.getThreadID()));
        Files.createDirectory(folder);
        try {
            List<String> paths = thread.getAttachmentPaths();
            for (int i = 0; i < sources.size(); i++) {
                Files.copy(sources.get(i), resolveAttachment(paths.get(i)));
            }
            saveThread(thread);
        } catch (IOException | RuntimeException error) {
            try {
                removeFolder(folder);
            } catch (IOException cleanupError) {
                // Preserve the original failure and attach the cleanup failure for diagnosis.
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    /** Loads threads in directory order; ThreadService handles display ordering. */
    public List<DiscussionThread> loadThreads() throws IOException {
        List<DiscussionThread> threads = new ArrayList<>();
        if (Files.notExists(threadDirectory)) {
            return threads;
        }

        // Only numeric thread folders are records; ignore placeholders and temporary files.
        try (DirectoryStream<Path> folders = Files.newDirectoryStream(threadDirectory)) {
            for (Path folder : folders) {
                if (!Files.isDirectory(folder) || !folder.getFileName().toString().matches("[1-9][0-9]*")) {
                    continue;
                }
                Path file = folder.resolve("thread.properties");
                threads.add(readThread(file));
            }
        }
        return threads;
    }

    public void saveThread(DiscussionThread thread) throws IOException {
        saveProperties(threadFile(thread.getThreadID()), toProperties(thread));
    }

    /** Writes beside the target so the final atomic move stays on the same filesystem. */
    private void saveProperties(Path target, Properties properties) throws IOException {
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "record-", ".tmp");

        try {
            // Closing the writer completes the temporary file before replacement.
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "Lost-and-found v1.1.0");
            }
            // Atomic replacement exposes either the old complete file or the new one.
            // If the filesystem cannot do this, IOException reaches the caller.
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            // On success the move consumed the temp file; on failure remove the leftover.
            Files.deleteIfExists(temporary);
        }
    }

    public void deleteThread(long threadID) throws IOException {
        Path folder = threadFile(threadID).getParent();
        // Rename first so a failed cleanup cannot leave a half-deleted visible record.
        Path deleted = threadDirectory.resolve(".deleted-" + threadID + "-" + UUID.randomUUID());
        Files.move(folder, deleted, StandardCopyOption.ATOMIC_MOVE);
        try {
            removeFolder(deleted);
        } catch (IOException error) {
            // Logical deletion succeeded. A locked file may leave an ignored cleanup folder.
        }
    }

    /** Thread folders contain metadata and attachments directly, with no nested folders. */
    private void removeFolder(Path folder) throws IOException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                Files.delete(file);
            }
        }
        // A directory can be deleted only after its files have been removed.
        Files.delete(folder);
    }

    private Path threadFile(long threadID) {
        return threadDirectory.resolve(Long.toString(threadID)).resolve("thread.properties");
    }

    /** Converts objects to strings using the same keys that readThread expects. */
    private Properties toProperties(DiscussionThread thread) {
        Properties properties = new Properties();
        properties.setProperty("formatVersion", "1.1.0");
        properties.setProperty("threadID", Long.toString(thread.getThreadID()));
        properties.setProperty("authorID", thread.getAuthorID());
        properties.setProperty("title", thread.getTitle());
        properties.setProperty("threadType", thread.getThreadType().name());
        properties.setProperty("location", thread.getLocation());
        properties.setProperty("rewardOffered", Boolean.toString(thread.isRewardOffered()));
        properties.setProperty("status", thread.getStatus().name());
        properties.setProperty("completedBy", thread.getCompletedBy() == null ? "" : thread.getCompletedBy());
        properties.setProperty("completionTime", optionalTime(thread.getCompletionTime()));
        List<String> attachments = thread.getAttachmentPaths();
        properties.setProperty("attachmentCount", Integer.toString(attachments.size()));
        for (int i = 0; i < attachments.size(); i++) {
            properties.setProperty("attachments." + i, attachments.get(i));
        }
        List<String> tagNames = new ArrayList<>();
        Set<ItemTag> tags = thread.getTags();
        // Enum declaration order makes tag output consistent despite HashSet iteration order.
        for (ItemTag tag : ItemTag.values()) {
            if (tags.contains(tag)) {
                tagNames.add(tag.name());
            }
        }
        properties.setProperty("tags", String.join(",", tagNames));
        properties.setProperty("creationTime", thread.getCreationTime().toString());
        properties.setProperty("mainPostID", Long.toString(thread.getMainPost().getPostID()));

        for (Post post : thread.getPosts()) {
            // Prefixes group fields, for example posts.12.authorID and posts.12.postContent.
            String prefix = "posts." + post.getPostID() + ".";
            properties.setProperty(prefix + "postID", Long.toString(post.getPostID()));
            properties.setProperty(prefix + "threadID", Long.toString(post.getThreadID()));
            properties.setProperty(prefix + "authorID", post.getAuthorID());
            properties.setProperty(prefix + "authorName", post.getAuthorName());
            // An empty value represents null only for the main post.
            String parentID = post.getParentPostID() == null
                    ? "" : Long.toString(post.getParentPostID());
            properties.setProperty(prefix + "parentPostID", parentID);
            properties.setProperty(prefix + "postContent", post.getPostContent());
            properties.setProperty(prefix + "creationTime", post.getCreationTime().toString());
        }
        return properties;
    }

    /** Parses saved strings, then lets the model validate the reconstructed record. */
    private DiscussionThread readThread(Path file) throws IOException {
        try {
            Properties properties = readProperties(file);
            String version = required(properties, "formatVersion");
            if (!Set.of("0.3.0", "1.0.0", "1.1.0").contains(version)) {
                throw new IllegalArgumentException("Unsupported thread format: " + version);
            }

            long threadID = Long.parseLong(required(properties, "threadID"));
            if (!file.getParent().getFileName().toString().equals(Long.toString(threadID))) {
                throw new IllegalArgumentException("Folder name must match the thread ID.");
            }
            String authorID = required(properties, "authorID");
            String title = required(properties, "title");
            // valueOf converts a saved enum name back to its constant and rejects unknown names.
            ThreadType threadType = ThreadType.valueOf(required(properties, "threadType"));
            String location = required(properties, "location");
            String reward = required(properties, "rewardOffered");
            if (!reward.equals("true") && !reward.equals("false")) {
                throw new IllegalArgumentException("rewardOffered must be true or false.");
            }
            ThreadStatus status = ThreadStatus.valueOf(required(properties, "status"));
            String completedBy = required(properties, "completedBy");
            LocalDateTime completionTime = parseOptionalTime(required(properties, "completionTime"));
            int count = Integer.parseInt(required(properties, "attachmentCount"));
            if (count < 0) {
                throw new IllegalArgumentException("Attachment count cannot be negative.");
            }
            List<String> attachments = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                attachments.add(required(properties, "attachments." + i));
            }
            Set<ItemTag> tags = new HashSet<>();
            for (String name : required(properties, "tags").split(",", -1)) {
                tags.add(ItemTag.valueOf(name));
            }
            LocalDateTime creationTime = LocalDateTime.parse(required(properties, "creationTime"));
            long mainPostID = Long.parseLong(required(properties, "mainPostID"));
            List<Post> posts = new ArrayList<>();

            // Read each post directly from its posts.<ID>.postID key in one pass.
            for (String key : properties.stringPropertyNames()) {
                if (!key.startsWith("posts.") || !key.endsWith(".postID")) {
                    continue;
                }
                // Remove just "postID", leaving the shared prefix such as "posts.12.".
                String prefix = key.substring(0, key.length() - "postID".length());
                long postID = Long.parseLong(required(properties, key));
                if (!prefix.equals("posts." + postID + ".")) {
                    throw new IllegalArgumentException("Post ID must match its property prefix.");
                }
                long postThreadID = Long.parseLong(required(properties, prefix + "threadID"));
                String postAuthorID = required(properties, prefix + "authorID");
                String parentText = required(properties, prefix + "parentPostID");
                Long parentID = parentText.isEmpty() ? null : Long.parseLong(parentText);
                String content = required(properties, prefix + "postContent");
                LocalDateTime postTime = LocalDateTime.parse(required(properties, prefix + "creationTime"));
                posts.add(new Post(postID, postThreadID, postAuthorID, parentID, content, postTime,
                        properties.getProperty(prefix + "authorName")));
            }

            // Legacy expirationTime properties are ignored; old records remain readable.
            // The model also checks main-post, author and reply-reference integrity.
            return new DiscussionThread(threadID, authorID, title, creationTime,
                    mainPostID, posts, threadType, location, attachments, tags,
                    Boolean.parseBoolean(reward), status, completedBy.isEmpty() ? null : completedBy,
                    completionTime);
        } catch (IllegalArgumentException | DateTimeException exception) {
            // Damaged files are storage errors. Never silently return an empty replacement.
            throw new IOException("Invalid saved thread: " + file + ". " + exception.getMessage(), exception);
        }
    }

    private Properties readProperties(Path file) throws IOException {
        Properties properties = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private String optionalTime(LocalDateTime time) {
        return time == null ? "" : time.toString();
    }

    private LocalDateTime parseOptionalTime(String value) {
        return value.isEmpty() ? null : LocalDateTime.parse(value);
    }

    // Empty values are valid for optional fields; only an absent key is rejected here.
    private String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing property: " + key);
        }
        return value;
    }

}
