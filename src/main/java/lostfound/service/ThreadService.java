package lostfound.service;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Coordinates operations for a registered current user on the Swing event thread.
 * Models enforce user-input and reply rules. This service assumes app-generated saved data
 * and publishes new snapshots only after storage succeeds.
 */
public final class ThreadService {
    private static final ZoneId BEIJING_ZONE = ZoneId.of("Asia/Shanghai");
    private final User currentUser;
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

    /**
     * Uses the shared registry to select the registered identity, then reloads saved threads.
     * The UI supplies non-null dependencies; loaded authors and paths are trusted.
     *
     * @param clock supplies publication times; its zone is changed to Beijing time
     * @throws IOException if saved data cannot be read
     */
    public ThreadService(User currentUser, UserService users, StorageService storage, Clock clock)
            throws IOException {
        // Use the registered identity, including its saved privileges and display name.
        this.currentUser = users.getUser(currentUser.getNetID());
        this.storage = storage;
        // Always generate publication times in Beijing, including with a test clock.
        this.clock = clock.withZone(BEIJING_ZONE);
        this.threadMap = new HashMap<>();

        long largestThreadID = 0;
        long largestPostID = 0;
        for (DiscussionThread thread : storage.loadThreads()) {
            threadMap.put(thread.getThreadID(), thread);
            largestThreadID = Math.max(largestThreadID, thread.getThreadID());
            for (Post post : thread.getPosts()) {
                largestPostID = Math.max(largestPostID, post.getPostID());
            }
        }
        // Size is not a safe ID counter because deleting records creates gaps.
        nextThreadID = largestThreadID + 1;
        nextPostID = largestPostID + 1;
    }

    /** Creates a thread without a reward. */
    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location,
                                         List<Path> attachments, Set<ItemTag> tags) throws IOException {
        return createThread(title, mainPostText, threadType, location, attachments, tags, false);
    }

    /**
     * Creates the thread and its main post with a shared publication time.
     * The main post stores the description and the author's name at publication.
     *
     * @param attachments selected source files, in display order; may be empty
     * @param tags one or more categories selected in the creation form
     * @param rewardOffered the fixed reward choice, valid only for LOST threads
     * @return the saved thread snapshot
     * @throws IllegalArgumentException if a model rejects the supplied fields
     * @throws IOException if copying attachments or saving the record fails
     */
    public DiscussionThread createThread(String title, String mainPostText,
                                         ThreadType threadType, String location,
                                         List<Path> attachments, Set<ItemTag> tags, boolean rewardOffered)
            throws IOException {
        // Keep original source files separate from the relative paths saved in metadata.
        List<Path> sources = new ArrayList<>(attachments);
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            Path source = sources.get(i);
            String name = source.getFileName().toString();
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
            // Numbered names avoid collisions when sources have identical filenames.
            // Locale.ROOT keeps generated names independent of the computer's locale.
            paths.add("threads/" + nextThreadID + "/attachment-"
                    + String.format(Locale.ROOT, "%03d", i + 1) + extension);
        }
        LocalDateTime createdAt = now();
        // The thread and its main post share one timestamp and have separate IDs.
        Post mainPost = new Post(nextPostID, nextThreadID, currentUser.getNetID(), null,
                mainPostText, createdAt, currentUser.getUsername());
        List<Post> posts = new ArrayList<>();
        posts.add(mainPost);
        DiscussionThread thread = new DiscussionThread(nextThreadID, currentUser.getNetID(),
                title, createdAt, nextPostID, posts, threadType, location, paths, tags,
                rewardOffered);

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

    /** Returns matching snapshots in thread ID order. */
    public List<DiscussionThread> listThreadsByType(ThreadType threadType) {
        List<DiscussionThread> threads = new ArrayList<>();
        for (DiscussionThread thread : threadMap.values()) {
            if (thread.getThreadType() == threadType) {
                threads.add(thread);
            }
        }
        threads.sort(Comparator.comparingLong(DiscussionThread::getThreadID));
        return threads;
    }

    /**
     * Returns threads matching the type and every selected tag, in increasing ID order.
     *
     * @param threadType null means all thread types
     * @param selectedTags null or an empty set means no tag restriction
     * @return a separate list that callers may modify
     */
    public List<DiscussionThread> searchThreads(ThreadType threadType, Set<ItemTag> selectedTags) {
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

    /** Returns an existing snapshot; a missing ID may come from an outdated UI reference. */
    public DiscussionThread getThread(long threadID) {
        DiscussionThread thread = threadMap.get(threadID);
        if (thread == null) {
            throw new IllegalArgumentException("Thread does not exist: " + threadID);
        }
        return thread;
    }

    public List<Post> getPosts(long threadID) {
        return getThread(threadID).getPosts();
    }

    /**
     * Adds a reply using the current user's identity and publication-name snapshot.
     * Models check nonblank content and the same-thread parent relationship.
     *
     * @param parentPostID null targets the main post; otherwise targets an existing post
     * @return the saved reply
     * @throws IllegalArgumentException if the thread is missing or the reply is invalid
     * @throws IOException if saving fails; the previous in-memory snapshot stays unchanged
     */
    public Post createPost(long threadID, Long parentPostID, String postContent) throws IOException {
        DiscussionThread currentThread = getThread(threadID);
        // null in the form means "reply to the main post", not a second root post.
        long targetID = parentPostID == null
                ? currentThread.getMainPost().getPostID() : parentPostID;

        Post post = new Post(nextPostID, threadID, currentUser.getNetID(),
                targetID, postContent, now(), currentUser.getUsername());
        DiscussionThread updatedThread = currentThread.withPost(post);
        storage.saveThread(updatedThread);
        // If saveThread throws, the original snapshot remains in threadMap.
        threadMap.put(threadID, updatedThread);
        nextPostID++;
        return post;
    }

    /**
     * Removes the whole thread, its posts and its copied attachments for any signed-in user.
     *
     * @throws IllegalArgumentException if the thread no longer exists
     * @throws IOException if a file operation fails; the map entry is retained
     */
    public void deleteThread(long threadID) throws IOException {
        getThread(threadID); // Check existence; deletion is available to every signed-in user.
        storage.deleteThread(threadID);
        // A failed file deletion must not make the thread disappear from memory.
        threadMap.remove(threadID);
    }

    public User getCurrentUser() {
        return currentUser;
    }

    /** Uses Beijing time to whole seconds for publication timestamps. */
    public LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }

    public Path resolveAttachment(String relativePath) {
        return storage.resolveAttachment(relativePath);
    }

    /**
     * Uses the same permanent deletion as Delete; no completed state or credited user is saved.
     *
     * @throws IllegalArgumentException if the thread no longer exists
     * @throws IOException if the thread's files cannot be removed
     */
    public void completeThread(long threadID) throws IOException {
        deleteThread(threadID);
    }

}
