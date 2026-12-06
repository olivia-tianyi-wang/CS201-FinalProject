package lostfound.demo;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.util.Set;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** A console demonstration until JavaFX controllers are connected. */
public final class BackendDemo {
    private BackendDemo() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length > 2) {
            System.out.println("Usage: java -jar lost-and-found-0.1.0.jar <NetID> [data-directory]");
            System.out.println("Without a data directory, the demo uses a new temporary folder.");
            return;
        }

        User administrator = new User(args[0]);
        Path dataDirectory = args.length == 2
                ? Path.of(args[1]) : Files.createTempDirectory("lost-found-demo-");
        System.out.println("Demo data: " + dataDirectory.toAbsolutePath());

        // Generate a tiny demo-only image; the backend itself never manages images.
        Path image = Files.createTempFile("lost-found-demo-image-", ".png");
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image.toFile());
        LocalDateTime eventTime = LocalDateTime.of(2026, 12, 5, 16, 30);
        ThreadService service = new ThreadService(administrator, new StorageService(dataDirectory));
        DiscussionThread thread = service.createThread("Lost umbrella", "Has anyone seen a blue umbrella?",
                ThreadType.LOST, "Library Second Floor", eventTime, image.toString(), Set.of(ItemTag.DAILY_ITEM));
        DiscussionThread found = service.createThread("Found iPad", "An iPad found near the library.",
                ThreadType.FOUND, "图书馆 Library", eventTime, image.toString(),
                Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
        Post reply = service.createPost(thread.getThreadID(), null, "I found one near the library.");
        service.createPost(thread.getThreadID(), reply.getPostID(), "Thank you! I will check there.");
        System.out.println("Created LOST thread " + thread.getThreadID() + " and two replies.");
        System.out.println("Created FOUND thread " + found.getThreadID() + ".");

        // Constructing another service demonstrates what happens after a restart.
        ThreadService reopened = new ThreadService(administrator, new StorageService(dataDirectory));
        verifyTypeFilter(reopened, thread, ThreadType.LOST);
        verifyTypeFilter(reopened, found, ThreadType.FOUND);
        for (Post post : reopened.getPosts(thread.getThreadID())) {
            System.out.println("Post " + post.getPostID() + " -> " + post.getParentPostID()
                    + ": " + post.getPostContent());
        }

        // Only delete the threads this demo created; other existing threads remain.
        reopened.deleteThread(thread.getThreadID());
        reopened.deleteThread(found.getThreadID());
        ThreadService afterDeletion = new ThreadService(administrator, new StorageService(dataDirectory));
        boolean stillPresent = false;
        for (DiscussionThread saved : afterDeletion.listThreads()) {
            if (saved.getThreadID() == thread.getThreadID()
                    || saved.getThreadID() == found.getThreadID()) {
                stillPresent = true;
            }
        }
        if (stillPresent) {
            throw new IOException("Demo thread was not deleted correctly.");
        }
        if (!Files.isRegularFile(image)) {
            throw new IOException("Deleting a thread must not delete the original image.");
        }
        System.out.println("Type/tag filtering, location, event time, image path, reload and deletion verified.");
    }

    private static void verifyTypeFilter(ThreadService service, DiscussionThread created,
                                         ThreadType type) throws IOException {
        DiscussionThread restored = service.getThread(created.getThreadID());
        if (!restored.getTags().equals(created.getTags())
                || !service.searchThreads(type, created.getTags()).contains(restored)) {
            throw new IOException("Tags or combined filtering were not restored correctly.");
        }
        if (!restored.getLocation().equals(created.getLocation())
                || !restored.getEventTime().equals(created.getEventTime())
                || !restored.getImagePath().equals(created.getImagePath())) {
            throw new IOException("Thread details were not restored correctly.");
        }
        if (restored.getThreadType() != type) {
            throw new IOException("Thread type was not restored correctly.");
        }
        boolean found = false;
        for (DiscussionThread thread : service.listThreadsByType(type)) {
            if (thread.getThreadType() != type) {
                throw new IOException("Type filter returned a different type.");
            }
            if (thread.getThreadID() == created.getThreadID()) {
                found = true;
            }
        }
        if (!found) {
            throw new IOException("Type filter did not return the created thread.");
        }
    }
}
