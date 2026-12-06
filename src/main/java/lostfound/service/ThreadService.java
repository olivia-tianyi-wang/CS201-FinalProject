package lostfound.service;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Coordinates the single-user backend. Call it from one application thread. */
public final class ThreadService {
    private static final ZoneId BEIJING_ZONE = ZoneId.of("Asia/Shanghai");
    private final User administrator;
    private final StorageService storage;
    private final Clock clock;
    private final HashMap<Long, DiscussionThread> threadMap;
    private long nextThreadID;
    private long nextPostID;

    public ThreadService(User administrator, StorageService storage) throws IOException {
        this(administrator, storage, Clock.system(BEIJING_ZONE));
    }

    /** A supplied Clock lets tests reproduce equal timestamps without waiting. */
    public ThreadService(User administrator, StorageService storage, Clock clock) throws IOException {
        if (administrator == null || storage == null || clock == null) {
            throw new IllegalArgumentException("Administrator, storage and clock are required.");
        }
        this.administrator = administrator;
        this.storage = storage;
        // Always generate publication times in Beijing, including with a test clock.
        this.clock = clock.withZone(BEIJING_ZONE);
        this.threadMap = new HashMap<>();

        long largestThreadID = 0;
        long largestPostID = 0;
        for (DiscussionThread thread : storage.loadThreads()) {
            if (!administrator.getNetID().equals(thread.getAuthorID())) {
                throw new IOException("Saved data belongs to a different administrator: "
                        + thread.getAuthorID());
            }
            threadMap.put(thread.getThreadID(), thread);
            largestThreadID = Math.max(largestThreadID, thread.getThreadID());
            for (Post post : thread.getPosts()) {
                largestPostID = Math.max(largestPostID, post.getPostID());
            }
        }
        if (largestThreadID == Long.MAX_VALUE || largestPostID == Long.MAX_VALUE) {
            throw new IOException("Saved IDs have exhausted the numeric ID range.");
        }
        // Size is not a safe ID counter: deleting records creates gaps.
        nextThreadID = largestThreadID + 1;
        nextPostID = largestPostID + 1;
    }

    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location, LocalDateTime eventTime,
                                         String imagePath, Set<ItemTag> tags) throws IOException {
        if (tags == null || tags.isEmpty() || new HashSet<>(tags).contains(null)) {
            throw new IllegalArgumentException("Select at least one tag; tags must not contain null.");
        }
        if (threadType == null) {
            throw new IllegalArgumentException("Thread type is required.");
        }
        requireText(title, "Thread title");
        requireText(mainPostText, "Post content");
        requireText(location, "Location");
        if (eventTime == null) {
            throw new IllegalArgumentException("Event time is required.");
        }
        String absoluteImagePath = requireImagePath(imagePath);
        long threadID = allocateThreadID();
        long postID = allocatePostID();
        LocalDateTime createdAt = LocalDateTime.now(clock);
        Post mainPost = new Post(postID, threadID, administrator.getNetID(), null,
                mainPostText, createdAt);
        List<Post> posts = new ArrayList<>();
        posts.add(mainPost);
        DiscussionThread thread = new DiscussionThread(threadID, administrator.getNetID(),
                title, createdAt, postID, posts, threadType, location, eventTime, absoluteImagePath, tags);

        storage.saveThread(thread);
        // Publish only after the complete thread has reached disk.
        threadMap.put(threadID, thread);
        return thread;
    }

    public List<DiscussionThread> listThreads() {
        List<DiscussionThread> threads = new ArrayList<>(threadMap.values());
        threads.sort(Comparator.comparingLong(DiscussionThread::getThreadID));
        return threads;
    }

    /** Returns matching snapshots in thread ID order; null is not an All filter. */
    public List<DiscussionThread> listThreadsByType(ThreadType threadType) {
        if (threadType == null) {
            throw new IllegalArgumentException("Thread type is required.");
        }
        List<DiscussionThread> threads = new ArrayList<>();
        for (DiscussionThread thread : threadMap.values()) {
            if (thread.getThreadType() == threadType) {
                threads.add(thread);
            }
        }
        threads.sort(Comparator.comparingLong(DiscussionThread::getThreadID));
        return threads;
    }

    /** Each call filters all threads. Null type and absent tags mean no restriction. */
    public List<DiscussionThread> searchThreads(ThreadType threadType, Set<ItemTag> selectedTags) {
        if (selectedTags != null && new HashSet<>(selectedTags).contains(null)) {
            throw new IllegalArgumentException("Selected tags must not contain null.");
        }
        List<DiscussionThread> threads = new ArrayList<>();
        for (DiscussionThread thread : threadMap.values()) {
            boolean typeMatches = threadType == null || thread.getThreadType() == threadType;
            boolean tagsMatch = selectedTags == null || thread.getTags().containsAll(selectedTags);
            if (typeMatches && tagsMatch) {
                threads.add(thread);
            }
        }
        threads.sort(Comparator.comparingLong(DiscussionThread::getThreadID));
        return threads;
    }

    public DiscussionThread getThread(long threadID) {
        if (threadID <= 0) {
            throw new IllegalArgumentException("Thread ID must be positive.");
        }
        DiscussionThread thread = threadMap.get(threadID);
        if (thread == null) {
            throw new IllegalArgumentException("Thread does not exist: " + threadID);
        }
        return thread;
    }

    public List<Post> getPosts(long threadID) {
        return getThread(threadID).getPosts();
    }

    public Post createPost(long threadID, Long parentPostID, String postContent) throws IOException {
        DiscussionThread currentThread = getThread(threadID);
        requireText(postContent, "Post content");
        // null in the form means "reply to the main post", not a second root post.
        long targetID = parentPostID == null
                ? currentThread.getMainPost().getPostID() : parentPostID;
        currentThread.getPost(targetID);

        Post post = new Post(allocatePostID(), threadID, administrator.getNetID(),
                targetID, postContent, LocalDateTime.now(clock));
        DiscussionThread updatedThread = currentThread.withPost(post);
        storage.saveThread(updatedThread);
        // If saveThread throws, the original snapshot remains in threadMap.
        threadMap.put(threadID, updatedThread);
        return post;
    }

    public void deleteThread(long threadID) throws IOException {
        getThread(threadID);
        storage.deleteThread(threadID);
        // A failed file deletion must not make the thread disappear from memory.
        threadMap.remove(threadID);
    }

    private String requireImagePath(String imagePath) {
        requireText(imagePath, "Image path");
        Path image;
        try {
            image = Path.of(imagePath).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException("Invalid image path: " + imagePath, exception);
        }
        String name = image.getFileName() == null ? ""
                : image.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".jpg") && !name.endsWith(".jpeg") && !name.endsWith(".png")) {
            throw new IllegalArgumentException("Image must have a JPG, JPEG or PNG extension.");
        }
        if (!Files.isRegularFile(image) || !Files.isReadable(image)) {
            throw new IllegalArgumentException("Image must be an existing readable regular file: " + image);
        }
        return image.toString();
    }

    private void requireText(String text, String fieldName) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank.");
        }
    }

    private long allocateThreadID() {
        if (nextThreadID == Long.MAX_VALUE) {
            throw new IllegalStateException("No more thread IDs are available.");
        }
        return nextThreadID++;
    }

    private long allocatePostID() {
        if (nextPostID == Long.MAX_VALUE) {
            throw new IllegalStateException("No more post IDs are available.");
        }
        return nextPostID++;
    }
}
