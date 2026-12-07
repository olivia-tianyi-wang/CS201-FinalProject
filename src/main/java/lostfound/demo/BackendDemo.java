package lostfound.demo;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.service.ThreadService;
import lostfound.service.UserService;
import lostfound.storage.StorageService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Optional console demonstration using fresh temporary data. */
public final class BackendDemo {
    private BackendDemo() {
    }

    public static void main(String[] args) throws IOException {
        // Temporary data lets this example run without changing the Swing app's records.
        Path directory = Files.createTempDirectory("lost-found-v100-demo-");
        StorageService storage = new StorageService(directory.resolve("data"));
        UserService users = new UserService(storage);
        users.login("demo123", "Test Admin");
        ThreadService service = new ThreadService(users.getUser("demo123"), storage);
        Path attachment = Files.writeString(directory.resolve("note.txt"), "Blue umbrella");
        DiscussionThread thread = service.createThread("Lost umbrella", "Has anyone seen it?",
                ThreadType.LOST, "Library", List.of(attachment), Set.of(ItemTag.DAILY_ITEM));
        // Deleting the source demonstrates that storage owns a separate attachment copy.
        Files.delete(attachment);
        service.createPost(thread.getThreadID(), null, "I found it.");
        service.updateRewardOffered(thread.getThreadID(), true);
        service.updateExpiration(thread.getThreadID(), null);
        service.completeThread(thread.getThreadID(), "demo123", service.now());
        // A fresh service reloads from disk, demonstrating persistence across sessions.
        ThreadService reopened = new ThreadService(users.getUser("demo123"), storage);
        DiscussionThread restored = reopened.getThread(thread.getThreadID());
        System.out.println("User: " + reopened.getCurrentUser());
        System.out.println("Thread folder: " + restored.getDirectory());
        System.out.println("Attachment: " + Files.readString(storage.resolveAttachment(restored.getAttachmentPaths().get(0))));
        System.out.println("Status: " + reopened.getStatus(restored.getThreadID()));
        System.out.println("Completed by: " + restored.getCompletedBy() + " at " + restored.getCompletionTime());
        reopened.deleteThread(restored.getThreadID());
        System.out.println("Threads after deletion and reload: "
                + new ThreadService(users.getUser("demo123"), storage).listThreads().size());
    }
}
