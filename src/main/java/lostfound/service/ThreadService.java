package lostfound.service;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.enums.ThreadStatus;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.nio.file.Files;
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

/** Coordinates operations for a registered current user. Call from one application thread. */
public final class ThreadService {
    private static final ZoneId BEIJING_ZONE = ZoneId.of("Asia/Shanghai");
    private final User currentUser;
    private final UserService users;
    private final StorageService storage;
    private final Clock clock;
    // The map is the current in-memory view; StorageService owns the files.
    // Calls are sequential on the Swing EDT, so these maps need no locking here.
    private final HashMap<Long, DiscussionThread> threadMap;
    private long nextThreadID;
    private long nextPostID;

    public ThreadService(User currentUser, StorageService storage) throws IOException {
        this(currentUser, storage, Clock.system(BEIJING_ZONE));
    }

    /** A supplied Clock lets tests reproduce equal timestamps without waiting. */
    public ThreadService(User currentUser, StorageService storage, Clock clock) throws IOException {
        this(currentUser, new UserService(storage), storage, clock);
    }

    public ThreadService(User currentUser, UserService users, StorageService storage) throws IOException {
        this(currentUser, users, storage, Clock.system(BEIJING_ZONE));
    }

    /** Sharing UserService makes newly registered users available in the same session. */
    public ThreadService(User currentUser, UserService users, StorageService storage, Clock clock)
            throws IOException {
        if (currentUser == null || users == null || storage == null || clock == null) {
            throw new IllegalArgumentException("Current user, user service, storage and clock are required.");
        }
        this.users = users;
        // Use the registered identity, including its saved privileges and display name.
        this.currentUser = users.getUser(currentUser.getNetID());
        this.storage = storage;
        // Always generate publication times in Beijing, including with a test clock.
        this.clock = clock.withZone(BEIJING_ZONE);
        this.threadMap = new HashMap<>();

        long largestThreadID = 0;
        long largestPostID = 0;
        for (DiscussionThread thread : storage.loadThreads()) {
            requireSavedUser(thread.getAuthorID());
            if (thread.getCompletedBy() != null) {
                requireSavedUser(thread.getCompletedBy());
            }
            threadMap.put(thread.getThreadID(), thread);
            largestThreadID = Math.max(largestThreadID, thread.getThreadID());
            for (Post post : thread.getPosts()) {
                requireSavedUser(post.getAuthorID());
                largestPostID = Math.max(largestPostID, post.getPostID());
            }
        }
        // Size is not a safe ID counter: deleting records creates gaps.
        nextThreadID = largestThreadID + 1;
        nextPostID = largestPostID + 1;
    }

    /** Creates a thread with a one-month deadline and no reward. */
    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location,
                                         List<Path> attachments, Set<ItemTag> tags) throws IOException {
        return createThread(title, mainPostText, threadType, location, attachments, tags, false);
    }

    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location,
                                         List<Path> attachments, Set<ItemTag> tags, boolean rewardOffered)
            throws IOException {
        return createThread(title, mainPostText, threadType, location, attachments, tags,
                null, rewardOffered, true);
    }

    /** A null expiration explicitly means never expires; attachments may be empty. */
    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location, List<Path> attachments,
                                         Set<ItemTag> tags, LocalDateTime expirationTime,
                                         boolean rewardOffered) throws IOException {
        return createThread(title, mainPostText, threadType, location, attachments, tags,
                expirationTime, rewardOffered, false);
    }

    private DiscussionThread createThread(String title, String mainPostText,
                                          ThreadType threadType, String location, List<Path> attachments,
                                          Set<ItemTag> tags, LocalDateTime expirationTime,
                                          boolean rewardOffered, boolean defaultExpiration) throws IOException {
        if (attachments == null) {
            throw new IllegalArgumentException("Attachment list is required; it may be empty.");
        }
        // Keep original source files separate from the relative paths saved in metadata.
        List<Path> sources = new ArrayList<>(attachments);
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            Path source = sources.get(i);
            if (source == null || !Files.isRegularFile(source) || !Files.isReadable(source)) {
                throw new IllegalArgumentException("Each attachment must be an existing readable file.");
            }
            String name = source.getFileName().toString();
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
            // Numbered names avoid collisions when sources have identical filenames.
            // Locale.ROOT keeps generated names independent of the computer's locale.
            paths.add("threads/" + nextThreadID + "/attachment-"
                    + String.format(Locale.ROOT, "%03d", i + 1) + extension);
        }
        LocalDateTime createdAt = now();
        if (defaultExpiration) {
            expirationTime = createdAt.plusMonths(1);
        }
        if (expirationTime != null && !expirationTime.isAfter(createdAt)) {
            throw new IllegalArgumentException("Expiration must be in the future, or choose never expires.");
        }
        // The thread and its main post share one timestamp and have separate IDs.
        Post mainPost = new Post(nextPostID, nextThreadID, currentUser.getNetID(), null,
                mainPostText, createdAt);
        List<Post> posts = new ArrayList<>();
        posts.add(mainPost);
        DiscussionThread thread = new DiscussionThread(nextThreadID, currentUser.getNetID(),
                title, createdAt, nextPostID, posts, threadType, location, paths, tags,
                expirationTime, rewardOffered, ThreadStatus.OPEN, null, null);

        storage.createThread(thread, sources);
        // Publish only after the complete thread has reached disk.
        threadMap.put(nextThreadID, thread);
        nextThreadID++;
        nextPostID++;
        return thread;
    }

    /** Returns a sorted copy; callers may change the list without changing the map. */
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
            // containsAll implements AND filtering: every selected tag must be present.
            // An empty set matches every thread; || skips the check for a null set.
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

    /** Validates the reply target, builds a replacement thread and saves before publishing. */
    public Post createPost(long threadID, Long parentPostID, String postContent) throws IOException {
        DiscussionThread currentThread = getThread(threadID);
        requireText(postContent, "Post content");
        // null in the form means "reply to the main post", not a second root post.
        long targetID = parentPostID == null
                ? currentThread.getMainPost().getPostID() : parentPostID;
        currentThread.getPost(targetID);

        Post post = new Post(nextPostID, threadID, currentUser.getNetID(),
                targetID, postContent, now());
        DiscussionThread updatedThread = currentThread.withPost(post);
        storage.saveThread(updatedThread);
        // If saveThread throws, the original snapshot remains in threadMap.
        threadMap.put(threadID, updatedThread);
        nextPostID++;
        return post;
    }

    public void deleteThread(long threadID) throws IOException {
        requireCreator(getThread(threadID));
        storage.deleteThread(threadID);
        // A failed file deletion must not make the thread disappear from memory.
        threadMap.remove(threadID);
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public List<User> listUsers() {
        return users.listUsers();
    }

    public User getUser(String netID) {
        return users.getUser(netID);
    }

    /** Uses Beijing time to whole seconds, matching the date editor's precision. */
    public LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }

    public ThreadStatus getStatus(long threadID) {
        return getThread(threadID).getStatus(now());
    }

    public Path resolveAttachment(String relativePath) {
        return storage.resolveAttachment(relativePath);
    }

    public boolean isCreator(long threadID) {
        return currentUser.getNetID().equals(getThread(threadID).getAuthorID());
    }

    public DiscussionThread updateExpiration(long threadID, LocalDateTime expirationTime) throws IOException {
        DiscussionThread thread = getEditableThread(threadID);
        if (expirationTime != null && !expirationTime.isAfter(now())) {
            throw new IllegalArgumentException("New expiration must be in the future, or choose never expires.");
        }
        return saveReplacement(thread.withExpirationTime(expirationTime));
    }

    public DiscussionThread updateRewardOffered(long threadID, boolean offered) throws IOException {
        return saveReplacement(getEditableThread(threadID).withRewardOffered(offered));
    }

    /** Only the creator can record completion, including who helped and when. */
    public DiscussionThread completeThread(long threadID, String completedBy, LocalDateTime completionTime)
            throws IOException {
        DiscussionThread thread = getEditableThread(threadID);
        User completingUser = users.getUser(completedBy);
        if (completionTime == null || completionTime.isAfter(now())) {
            throw new IllegalArgumentException("Completion time is required and cannot be in the future.");
        }
        return saveReplacement(thread.withCompletion(completingUser.getNetID(), completionTime));
    }

    // Enforce permissions in the service even when the UI disables the same buttons.
    private DiscussionThread getEditableThread(long threadID) {
        DiscussionThread thread = getThread(threadID);
        requireCreator(thread);
        if (thread.getStatus() == ThreadStatus.COMPLETED) {
            throw new IllegalStateException("A completed thread cannot be reopened or edited.");
        }
        return thread;
    }

    private void requireCreator(DiscussionThread thread) {
        if (!currentUser.getNetID().equals(thread.getAuthorID())) {
            throw new IllegalArgumentException("Only the thread creator can change this thread.");
        }
    }

    /** Centralizes the save-first rule used by expiration, reward and completion edits. */
    private DiscussionThread saveReplacement(DiscussionThread candidate) throws IOException {
        storage.saveThread(candidate);
        threadMap.put(candidate.getThreadID(), candidate);
        return candidate;
    }

    // A missing author in loaded data is a storage problem, not a user input error.
    private void requireSavedUser(String netID) throws IOException {
        try {
            users.getUser(netID);
        } catch (IllegalArgumentException error) {
            throw new IOException("Thread references an unknown user: " + netID, error);
        }
    }

    private void requireText(String text, String fieldName) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank.");
        }
    }

}
