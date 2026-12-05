package lostfound.demo;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.service.ThreadService;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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

        ThreadService service = new ThreadService(administrator, new StorageService(dataDirectory));
        DiscussionThread thread = service.createThread("Lost umbrella", "Has anyone seen a blue umbrella?");
        Post reply = service.createPost(thread.getThreadID(), null, "I found one near the library.");
        service.createPost(thread.getThreadID(), reply.getPostID(), "Thank you! I will check there.");
        System.out.println("Created thread " + thread.getThreadID() + " and two replies.");

        // Constructing another service demonstrates what happens after a restart.
        ThreadService reopened = new ThreadService(administrator, new StorageService(dataDirectory));
        for (Post post : reopened.getPosts(thread.getThreadID())) {
            System.out.println("Post " + post.getPostID() + " -> " + post.getParentPostID()
                    + ": " + post.getPostContent());
        }

        // Only delete the thread this demo created; other existing threads remain.
        reopened.deleteThread(thread.getThreadID());
        ThreadService afterDeletion = new ThreadService(administrator, new StorageService(dataDirectory));
        boolean stillPresent = false;
        for (DiscussionThread saved : afterDeletion.listThreads()) {
            if (saved.getThreadID() == thread.getThreadID()) {
                stillPresent = true;
            }
        }
        if (stillPresent) {
            throw new IOException("Demo thread was not deleted correctly.");
        }
        System.out.println("Reload and deletion verified.");
    }
}
