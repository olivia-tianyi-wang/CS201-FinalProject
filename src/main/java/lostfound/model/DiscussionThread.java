package lostfound.model;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.enums.ThreadStatus;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A read-only snapshot of one thread. Services replace it after a successful save. */
public final class DiscussionThread {
    private final long threadID;
    private final String authorID;
    private final String title;
    private final ThreadType threadType;
    private final String location;
    private final List<String> attachmentPaths;
    private final LocalDateTime expirationTime;
    private final boolean rewardOffered;
    private final ThreadStatus status;
    private final String completedBy;
    private final LocalDateTime completionTime;
    private final Set<ItemTag> tags;
    private final LocalDateTime creationTime;
    // HashMap links an ID (key) to a Post (value), giving average O(1) lookup.
    // It stores the reply relationships without needing a separate tree in the model.
    private final HashMap<Long, Post> postMap;
    private final Post mainPost;

    /**
     * Validates the complete record, including relationships between its posts.
     * Copies incoming collections so callers cannot alter this snapshot later.
     *
     * @param mainPostID the original post, which must have no parent
     * @param location may be empty for LOST threads; FOUND threads require a location
     * @param expirationTime null means the thread never expires
     * @param status the stored state, either OPEN or COMPLETED
     */
    public DiscussionThread(long threadID, String authorID, String title,
                            LocalDateTime creationTime, long mainPostID, List<Post> posts,
                            ThreadType threadType, String location, List<String> attachmentPaths,
                            Set<ItemTag> tags, LocalDateTime expirationTime, boolean rewardOffered,
                            ThreadStatus status, String completedBy, LocalDateTime completionTime) {
        if (tags == null || tags.isEmpty() || new HashSet<>(tags).contains(null)) {
            throw new IllegalArgumentException("Select at least one tag; tags must not contain null.");
        }
        // A lost item's location may be unknown; a found item needs a location.
        if (location == null || (threadType == ThreadType.FOUND && location.isBlank())) {
            throw new IllegalArgumentException("Location is required for FOUND threads.");
        }
        if (attachmentPaths == null) {
            throw new IllegalArgumentException("Attachment list is required; it may be empty.");
        }
        // A HashSet rejects duplicates; add returns false for an existing value.
        Set<String> uniquePaths = new HashSet<>();
        for (String attachment : attachmentPaths) {
            if (attachment == null || attachment.isBlank()) {
                throw new IllegalArgumentException("Attachment paths must not be blank.");
            }
            Path path = Path.of(attachment);
            Path folder = Path.of("threads", Long.toString(threadID));
            // Keep every attachment directly inside this thread's data folder.
            // normalize detects paths containing redundant segments such as "..".
            if (path.isAbsolute() || !path.normalize().equals(path)
                    || !folder.equals(path.getParent()) || attachment.contains("\\")
                    || !uniquePaths.add(attachment)) {
                throw new IllegalArgumentException("Each attachment must use a unique relative path inside its thread folder.");
            }
        }
        if (threadType == null) {
            throw new IllegalArgumentException("Thread type is required.");
        }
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
        if (expirationTime != null && !expirationTime.isAfter(creationTime)) {
            throw new IllegalArgumentException("Expiration must be after thread creation.");
        }
        if (rewardOffered && threadType != ThreadType.LOST) {
            throw new IllegalArgumentException("Only LOST threads can offer a reward.");
        }
        if (status == null || status == ThreadStatus.OVERDUE) {
            throw new IllegalArgumentException("Saved status must be OPEN or COMPLETED.");
        }
        if (status == ThreadStatus.COMPLETED) {
            if (completedBy == null || completedBy.isBlank() || completionTime == null
                    || completionTime.isBefore(creationTime)) {
                throw new IllegalArgumentException("A completed thread needs a completing user and a valid completion time.");
            }
        } else if (completedBy != null || completionTime != null) {
            throw new IllegalArgumentException("An open thread cannot have completion details.");
        }

        this.threadID = threadID;
        this.authorID = authorID;
        this.title = title;
        this.threadType = threadType;
        this.location = location.strip();
        // ArrayList preserves attachment order; HashSet keeps tags unique.
        this.attachmentPaths = new ArrayList<>(attachmentPaths);
        this.expirationTime = expirationTime;
        this.rewardOffered = rewardOffered;
        this.status = status;
        this.completedBy = completedBy;
        this.completionTime = completionTime;
        this.tags = new HashSet<>(tags);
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
            if (post.getThreadID() != threadID) {
                throw new IllegalArgumentException("Every post must belong to this thread.");
            }
            if (post == mainPost) {
                if (!authorID.equals(post.getAuthorID())) {
                    throw new IllegalArgumentException("The main post must belong to the thread creator.");
                }
                continue;
            }
            // Smaller parent IDs guarantee that following parents cannot form a cycle.
            // Since only the main post has no parent, every reply leads back to it.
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

    public ThreadType getThreadType() {
        return threadType;
    }

    public String getLocation() {
        return location;
    }

    /** Relative to the storage data root, using portable forward slashes. */
    public String getDirectory() {
        return "threads/" + threadID;
    }

    /** Returns a copy so changing this list cannot change the stored snapshot. */
    public List<String> getAttachmentPaths() {
        return new ArrayList<>(attachmentPaths);
    }

    public LocalDateTime getExpirationTime() {
        return expirationTime;
    }

    public boolean isRewardOffered() {
        return rewardOffered;
    }

    /** Returns the saved state, which does not include calculated expiration. */
    public ThreadStatus getStatus() {
        return status;
    }

    /** Returns the display state; expiration takes effect at the exact deadline. */
    public ThreadStatus getStatus(LocalDateTime now) {
        if (status == ThreadStatus.COMPLETED) {
            return status;
        }
        return expirationTime != null && !now.isBefore(expirationTime)
                ? ThreadStatus.OVERDUE : ThreadStatus.OPEN;
    }

    public String getCompletedBy() {
        return completedBy;
    }

    public LocalDateTime getCompletionTime() {
        return completionTime;
    }

    public LocalDateTime getCreationTime() {
        return creationTime;
    }

    /** Returns a copy to preserve encapsulation of the internal set. */
    public Set<ItemTag> getTags() {
        return new HashSet<>(tags);
    }

    public Post getMainPost() {
        return mainPost;
    }

    /** Finds a post by ID and reports a missing reference instead of returning null. */
    public Post getPost(long postID) {
        Post post = postMap.get(postID);
        if (post == null) {
            throw new IllegalArgumentException("Post does not exist in this thread: " + postID);
        }
        return post;
    }

    /** Returns a new list in creation-ID order, with parents before replies. */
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
                mainPost.getPostID(), posts, threadType, location, attachmentPaths, tags,
                expirationTime, rewardOffered, status, completedBy, completionTime);
    }

    /** Creates a replacement snapshot; the service must still save it. */
    public DiscussionThread withExpirationTime(LocalDateTime expiration) {
        return new DiscussionThread(threadID, authorID, title, creationTime,
                mainPost.getPostID(), getPosts(), threadType, location, attachmentPaths, tags,
                expiration, rewardOffered, status, completedBy, completionTime);
    }

    /** Reuses constructor validation, including the rule that only LOST offers rewards. */
    public DiscussionThread withRewardOffered(boolean offered) {
        return new DiscussionThread(threadID, authorID, title, creationTime,
                mainPost.getPostID(), getPosts(), threadType, location, attachmentPaths, tags,
                expirationTime, offered, status, completedBy, completionTime);
    }

    /** Creates the permanent COMPLETED state with the completing user's ID and time. */
    public DiscussionThread withCompletion(String userID, LocalDateTime time) {
        if (status == ThreadStatus.COMPLETED) {
            throw new IllegalStateException("A completed thread cannot be completed again.");
        }
        return new DiscussionThread(threadID, authorID, title, creationTime,
                mainPost.getPostID(), getPosts(), threadType, location, attachmentPaths, tags,
                expirationTime, rewardOffered, ThreadStatus.COMPLETED, userID, time);
    }
}
