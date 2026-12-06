package lostfound.model;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A read-only snapshot of one thread. Services replace it after a successful save. */
public final class DiscussionThread {
    private final long threadID;
    private final String authorID;
    private final String title;
    private final ThreadType threadType;
    private final String location;
    private final LocalDateTime eventTime;
    private final String imagePath;
    private final Set<ItemTag> tags;
    private final LocalDateTime creationTime;
    private final HashMap<Long, Post> postMap;
    private final Post mainPost;

    public DiscussionThread(long threadID, String authorID, String title,
                            LocalDateTime creationTime, long mainPostID, List<Post> posts,
                            ThreadType threadType, String location, LocalDateTime eventTime,
                            String imagePath, Set<ItemTag> tags) {
        if (tags == null || tags.isEmpty() || new HashSet<>(tags).contains(null)) {
            throw new IllegalArgumentException("Select at least one tag; tags must not contain null.");
        }
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("Location must not be blank.");
        }
        if (eventTime == null) {
            throw new IllegalArgumentException("Event time is required.");
        }
        if (imagePath == null || imagePath.isBlank()) {
            throw new IllegalArgumentException("Image path must not be blank.");
        }
        // Validate the stored path only: the original image may have disappeared.
        Path image = Path.of(imagePath);
        if (!image.isAbsolute() || image.getFileName() == null) {
            throw new IllegalArgumentException("Image path must be an absolute file path.");
        }
        String name = image.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".jpg") && !name.endsWith(".jpeg") && !name.endsWith(".png")) {
            throw new IllegalArgumentException("Image must have a JPG, JPEG or PNG extension.");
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

        this.threadID = threadID;
        this.authorID = authorID;
        this.title = title;
        this.threadType = threadType;
        this.location = location;
        this.eventTime = eventTime;
        this.imagePath = imagePath;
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

    public ThreadType getThreadType() {
        return threadType;
    }

    public String getLocation() {
        return location;
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }

    public String getImagePath() {
        return imagePath;
    }

    public LocalDateTime getCreationTime() {
        return creationTime;
    }

    public Set<ItemTag> getTags() {
        return new HashSet<>(tags);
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
                mainPost.getPostID(), posts, threadType, location, eventTime, imagePath, tags);
    }
}
