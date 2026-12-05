package lostfound.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** A read-only snapshot of one thread. Services replace it after a successful save. */
public final class DiscussionThread {
    private final long threadID;
    private final String authorID;
    private final String title;
    private final Instant creationTime;
    private final HashMap<Long, Post> postMap;
    private final Post mainPost;

    public DiscussionThread(long threadID, String authorID, String title,
                            Instant creationTime, long mainPostID, List<Post> posts) {
        if (threadID <= 0 || mainPostID <= 0) {
            throw new IllegalArgumentException("Thread and main post IDs must be positive.");
        }
        if (authorID == null || authorID.isBlank()) {
            throw new IllegalArgumentException("Author ID must not be blank.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Thread title must not be blank.");
        }
        if (creationTime == null || posts == null || posts.isEmpty()) {
            throw new IllegalArgumentException("A thread needs a creation time and posts.");
        }

        this.threadID = threadID;
        this.authorID = authorID;
        this.title = title;
        this.creationTime = creationTime;
        this.postMap = new HashMap<>();

        // Copy the input so changing the caller's list cannot change this thread.
        for (Post post : posts) {
            if (post == null) {
                throw new IllegalArgumentException("Posts must not contain null.");
            }
            if (postMap.putIfAbsent(post.getPostID(), post) != null) {
                throw new IllegalArgumentException("Duplicate post ID: " + post.getPostID());
            }
        }

        this.mainPost = postMap.get(mainPostID);
        if (mainPost == null || mainPost.getParentPostID() != null) {
            throw new IllegalArgumentException("The main post must exist and have no parent.");
        }
        if (!creationTime.equals(mainPost.getCreationTime())) {
            throw new IllegalArgumentException("Thread and main post must share a creation time.");
        }

        // The same validation protects constructed threads and records loaded from disk.
        for (Post post : postMap.values()) {
            if (post.getThreadID() != threadID || !authorID.equals(post.getAuthorID())) {
                throw new IllegalArgumentException("Every post must belong to this thread and author.");
            }
            if (post == mainPost) {
                continue;
            }
            Long parentID = post.getParentPostID();
            if (parentID == null || !postMap.containsKey(parentID)
                    || parentID >= post.getPostID()) {
                throw new IllegalArgumentException("A reply must target an earlier post in this thread.");
            }
        }
    }

    public long getThreadID() {
        return threadID;
    }

    public String getAuthorID() {
        return authorID;
    }

    public String getTitle() {
        return title;
    }

    public Instant getCreationTime() {
        return creationTime;
    }

    public Post getMainPost() {
        return mainPost;
    }

    public Post getPost(long postID) {
        Post post = postMap.get(postID);
        if (post == null) {
            throw new IllegalArgumentException("Post does not exist in this thread: " + postID);
        }
        return post;
    }

    public List<Post> getPosts() {
        List<Post> posts = new ArrayList<>(postMap.values());
        // HashMap has no display order. IDs record creation order, including time ties.
        posts.sort(Comparator.comparingLong(Post::getPostID));
        return posts;
    }

    /** Build the candidate saved state without modifying the current thread. */
    public DiscussionThread withPost(Post post) {
        List<Post> posts = getPosts();
        posts.add(post);
        return new DiscussionThread(threadID, authorID, title, creationTime,
                mainPost.getPostID(), posts);
    }
}
