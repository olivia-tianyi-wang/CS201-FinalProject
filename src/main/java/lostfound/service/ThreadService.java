package lostfound.service;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Coordinates the single-user backend. Call it from one application thread. */
public final class ThreadService {
    private final User administrator;
    private final StorageService storage;
    private final Clock clock;
    private final HashMap<Long, DiscussionThread> threadMap;
    private long nextThreadID;
    private long nextPostID;

    public ThreadService(User administrator, StorageService storage) throws IOException {
        this(administrator, storage, Clock.systemUTC());
    }

    /** A supplied Clock lets tests reproduce equal timestamps without waiting. */
    public ThreadService(User administrator, StorageService storage, Clock clock) throws IOException {
        if (administrator == null || storage == null || clock == null) {
            throw new IllegalArgumentException("Administrator, storage and clock are required.");
        }
        this.administrator = administrator;
        this.storage = storage;
        this.clock = clock;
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

    public DiscussionThread createThread(String title, String mainPostText) throws IOException {
        requireText(title, "Thread title");
        requireText(mainPostText, "Post content");
        long threadID = allocateThreadID();
        long postID = allocatePostID();
        Instant createdAt = clock.instant();
        Post mainPost = new Post(postID, threadID, administrator.getNetID(), null,
                mainPostText, createdAt);
        List<Post> posts = new ArrayList<>();
        posts.add(mainPost);
        DiscussionThread thread = new DiscussionThread(threadID, administrator.getNetID(),
                title, createdAt, postID, posts);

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
                targetID, postContent, clock.instant());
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
