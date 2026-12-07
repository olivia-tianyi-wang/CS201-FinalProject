package lostfound.model;

import java.time.LocalDateTime;

/** A reply holds an ID, rather than a tree of children. */
public final class Post {
    // The service allocates post IDs across all threads, not separately per thread.
    private final long postID;
    private final long threadID;
    private final String authorID;
    private final String authorName;
    // Long is the object form of long. It can be null for the original main post.
    // A reply stores its parent's ID. The UI builds a tree from these references.
    private final Long parentPostID;
    private final String postContent;
    private final LocalDateTime creationTime;

    /**
     * Creates a text record whose fields cannot change after construction.
     * The containing DiscussionThread checks that the referenced parent exists.
     *
     * @param parentPostID null for the main post, or the ID of the post being answered
     */
    public Post(long postID, long threadID, String authorID, Long parentPostID,
                String postContent, LocalDateTime creationTime) {
        this(postID, threadID, authorID, parentPostID, postContent, creationTime, null);
    }

    public Post(long postID, long threadID, String authorID, Long parentPostID,
                String postContent, LocalDateTime creationTime, String authorName) {
        if (postID <= 0 || threadID <= 0) {
            throw new IllegalArgumentException("Post and thread IDs must be positive.");
        }
        if (authorID == null || authorID.isBlank()) {
            throw new IllegalArgumentException("Author ID must not be blank.");
        }
        if (parentPostID != null && parentPostID <= 0) {
            throw new IllegalArgumentException("Parent post ID must be positive.");
        }
        if (postContent == null || postContent.isBlank()) {
            throw new IllegalArgumentException("Post content must not be blank.");
        }
        if (creationTime == null) {
            throw new IllegalArgumentException("Creation time is required.");
        }

        this.postID = postID;
        this.threadID = threadID;
        this.authorID = authorID;
        this.authorName = authorName;
        this.parentPostID = parentPostID;
        // Validate without trimming: the user's spaces and line breaks are data.
        this.postContent = postContent;
        this.creationTime = creationTime;
    }

    public long getPostID() {
        return postID;
    }

    public long getThreadID() {
        return threadID;
    }

    public String getAuthorID() {
        return authorID;
    }

    /** Names are snapshots; older posts fall back to their NetID. */
    public String getAuthorName() {
        return authorName == null || authorName.isBlank() ? authorID : authorName;
    }

    public Long getParentPostID() {
        return parentPostID;
    }

    public String getPostContent() {
        return postContent;
    }

    public LocalDateTime getCreationTime() {
        return creationTime;
    }
}
