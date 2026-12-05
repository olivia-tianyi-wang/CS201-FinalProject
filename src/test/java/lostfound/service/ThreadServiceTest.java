package lostfound.service;

import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThreadServiceTest {
    @TempDir
    Path dataDirectory;

    private User administrator;
    private Clock clock;
    private ThreadService service;

    @BeforeEach
    void setUp() throws IOException {
        administrator = new User("xb1145");
        clock = Clock.fixed(Instant.parse("2026-12-05T02:00:00Z"), ZoneOffset.UTC);
        service = reopen();
    }

    @Test
    void emptyStorageStartsWithNoThreads() {
        assertTrue(service.listThreads().isEmpty());
    }

    @Test
    void createsMainPostAndPreservesUnicodeWhitespaceAndLineBreaks() throws IOException {
        String title = "  Lost umbrella  ";
        String text = "  蓝色雨伞\nNear the library.\r\nPlease reply!  ";
        DiscussionThread created = service.createThread(title, text);
        DiscussionThread restored = reopen().getThread(created.getThreadID());

        assertEquals(title, restored.getTitle());
        assertEquals(text, restored.getMainPost().getPostContent());
        assertEquals(administrator.getNetID(), restored.getAuthorID());
        assertEquals(administrator.getNetID(), restored.getMainPost().getAuthorID());
        assertNull(restored.getMainPost().getParentPostID());
        assertEquals(restored.getCreationTime(), restored.getMainPost().getCreationTime());
        assertSame(restored.getMainPost(), restored.getPost(restored.getMainPost().getPostID()));
    }

    @Test
    void repliesStayInCreationOrderEvenWhenTargetsAndTimesDoNotDefineOrder() throws IOException {
        DiscussionThread thread = service.createThread("Umbrella", "Main post");
        long threadID = thread.getThreadID();
        Post second = service.createPost(threadID, null, "Reply to main");
        Post third = service.createPost(threadID, null, "Another reply to main");
        Post fourth = service.createPost(threadID, second.getPostID(), "Reply to the second post");

        List<Post> posts = reopen().getPosts(threadID);
        assertEquals(List.of(thread.getMainPost().getPostID(), second.getPostID(),
                third.getPostID(), fourth.getPostID()), postIDs(posts));
        assertEquals(thread.getMainPost().getPostID(), second.getParentPostID().longValue());
        assertEquals(second.getPostID(), posts.get(3).getParentPostID().longValue());
        for (Post post : posts) {
            assertEquals(clock.instant(), post.getCreationTime());
            assertEquals(administrator.getNetID(), post.getAuthorID());
        }
    }

    @Test
    void rejectsMissingAndCrossThreadTargetsWithoutCreatingPosts() throws IOException {
        DiscussionThread first = service.createThread("First", "Main one");
        DiscussionThread second = service.createThread("Second", "Main two");

        assertThrows(IllegalArgumentException.class, () -> service.createPost(
                first.getThreadID(), second.getMainPost().getPostID(), "Wrong thread"));
        assertThrows(IllegalArgumentException.class,
                () -> service.createPost(first.getThreadID(), 999L, "Missing target"));
        assertThrows(IllegalArgumentException.class,
                () -> service.createPost(first.getThreadID(), 0L, "Invalid target"));
        assertEquals(1, reopen().getPosts(first.getThreadID()).size());
        assertEquals(1, service.getPosts(second.getThreadID()).size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void rejectsBlankInputWithoutChangingSavedData(String blank) throws IOException {
        assertThrows(IllegalArgumentException.class, () -> service.createThread(blank, "Main"));
        assertThrows(IllegalArgumentException.class, () -> service.createThread("Title", blank));
        DiscussionThread thread = service.createThread("Valid", "Main");
        assertThrows(IllegalArgumentException.class,
                () -> service.createPost(thread.getThreadID(), null, blank));
        assertEquals(1, reopen().listThreads().size());
        assertEquals(1, reopen().getPosts(thread.getThreadID()).size());
    }

    @Test
    void rejectsMissingThreadForEveryOperationThatNeedsOne() {
        assertThrows(IllegalArgumentException.class, () -> service.getThread(1));
        assertThrows(IllegalArgumentException.class, () -> service.getPosts(1));
        assertThrows(IllegalArgumentException.class, () -> service.createPost(1, null, "Reply"));
        assertThrows(IllegalArgumentException.class, () -> service.deleteThread(1));
        assertThrows(IllegalArgumentException.class, () -> service.getThread(-1));
    }

    @Test
    void listChangesAndCandidateThreadChangesCannotModifyLiveState() throws IOException {
        DiscussionThread thread = service.createThread("Title", "Main");
        service.listThreads().clear();
        service.getPosts(thread.getThreadID()).clear();
        thread.getPosts().clear();
        Post proposed = new Post(100, thread.getThreadID(), administrator.getNetID(),
                thread.getMainPost().getPostID(), "Unsaved", clock.instant());
        DiscussionThread candidate = thread.withPost(proposed);

        assertEquals(2, candidate.getPosts().size());
        assertEquals(1, service.listThreads().size());
        assertEquals(1, service.getPosts(thread.getThreadID()).size());
        assertEquals(1, reopen().getPosts(thread.getThreadID()).size());
    }

    @Test
    void countersSurviveGapsAndReloadAboveLargestExistingID() throws IOException {
        DiscussionThread first = service.createThread("One", "Main one");
        DiscussionThread second = service.createThread("Two", "Main two");
        service.deleteThread(first.getThreadID());
        DiscussionThread third = service.createThread("Three", "Main three");
        ThreadService reopened = reopen();
        DiscussionThread fourth = reopened.createThread("Four", "Main four");
        Post reply = reopened.createPost(second.getThreadID(), null, "Reply");

        assertEquals(3, third.getThreadID());
        assertEquals(4, fourth.getThreadID());
        assertTrue(reply.getPostID() > fourth.getMainPost().getPostID());
        assertEquals(List.of(second.getThreadID(), third.getThreadID(), fourth.getThreadID()),
                threadIDs(reopened.listThreads()));
    }

    @Test
    void wholeThreadDeletionPersistsAndDoesNotDeleteOtherThreads() throws IOException {
        DiscussionThread first = service.createThread("First", "Main");
        service.createPost(first.getThreadID(), null, "Reply");
        DiscussionThread second = service.createThread("Second", "Main");
        service.deleteThread(first.getThreadID());

        assertFalse(Files.exists(dataDirectory.resolve("threads/" + first.getThreadID() + ".properties")));
        assertThrows(IllegalArgumentException.class, () -> reopen().getThread(first.getThreadID()));
        assertEquals(second.getThreadID(), reopen().listThreads().get(0).getThreadID());
    }

    @Test
    void deletedIDsMayBeReusedAfterRestartAsSpecified() throws IOException {
        DiscussionThread first = service.createThread("First", "Main");
        service.deleteThread(first.getThreadID());
        DiscussionThread newThread = reopen().createThread("New", "New main");
        assertEquals(1, newThread.getThreadID());
        assertEquals(1, newThread.getMainPost().getPostID());
    }

    @Test
    void startupRejectsAChangedAdministratorWithoutOverwritingFiles() throws IOException {
        DiscussionThread thread = service.createThread("Title", "Main");
        Path file = dataDirectory.resolve("threads/" + thread.getThreadID() + ".properties");
        byte[] original = Files.readAllBytes(file);

        assertThrows(IOException.class,
                () -> new ThreadService(new User("other"), new StorageService(dataDirectory)));
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test
    void failedCreateReplyAndDeletionLeaveLiveAndSavedStateUnchanged() throws IOException {
        FailingStorage storage = new FailingStorage(dataDirectory);
        ThreadService tested = new ThreadService(administrator, storage, clock);

        storage.failSave = true;
        assertThrows(IOException.class, () -> tested.createThread("Title", "Main"));
        assertTrue(tested.listThreads().isEmpty());
        assertTrue(reopen().listThreads().isEmpty());

        storage.failSave = false;
        DiscussionThread thread = tested.createThread("Title", "Main");
        Path file = dataDirectory.resolve("threads/" + thread.getThreadID() + ".properties");
        byte[] original = Files.readAllBytes(file);
        storage.failSave = true;
        assertThrows(IOException.class, () -> tested.createPost(thread.getThreadID(), null, "Reply"));
        assertSame(thread, tested.getThread(thread.getThreadID()));
        assertEquals(1, tested.getPosts(thread.getThreadID()).size());
        assertArrayEquals(original, Files.readAllBytes(file));

        storage.failDelete = true;
        assertThrows(IOException.class, () -> tested.deleteThread(thread.getThreadID()));
        assertSame(thread, tested.getThread(thread.getThreadID()));
        assertArrayEquals(original, Files.readAllBytes(file));
        assertEquals(1, reopen().getPosts(thread.getThreadID()).size());
    }

    @Test
    void realFileDeletionFailureLeavesLiveThreadPresent() throws IOException {
        DiscussionThread thread = service.createThread("Title", "Main");
        Path file = dataDirectory.resolve("threads/" + thread.getThreadID() + ".properties");
        Files.delete(file);
        Files.createDirectory(file);
        Files.writeString(file.resolve("blocker.txt"), "A nonempty directory cannot be deleted as a file.");

        assertThrows(IOException.class, () -> service.deleteThread(thread.getThreadID()));
        assertSame(thread, service.getThread(thread.getThreadID()));
    }

    private ThreadService reopen() throws IOException {
        return new ThreadService(administrator, new StorageService(dataDirectory), clock);
    }

    private List<Long> postIDs(List<Post> posts) {
        List<Long> ids = new ArrayList<>();
        for (Post post : posts) {
            ids.add(post.getPostID());
        }
        return ids;
    }

    private List<Long> threadIDs(List<DiscussionThread> threads) {
        List<Long> ids = new ArrayList<>();
        for (DiscussionThread thread : threads) {
            ids.add(thread.getThreadID());
        }
        return ids;
    }

    // A test-only subclass simulates a disk error without changing production code.
    private static class FailingStorage extends StorageService {
        private boolean failSave;
        private boolean failDelete;

        FailingStorage(Path dataDirectory) {
            super(dataDirectory);
        }

        @Override
        public void saveThread(DiscussionThread thread) throws IOException {
            if (failSave) {
                throw new IOException("Simulated write failure.");
            }
            super.saveThread(thread);
        }

        @Override
        public void deleteThread(long threadID) throws IOException {
            if (failDelete) {
                throw new IOException("Simulated deletion failure.");
            }
            super.deleteThread(threadID);
        }
    }
}
