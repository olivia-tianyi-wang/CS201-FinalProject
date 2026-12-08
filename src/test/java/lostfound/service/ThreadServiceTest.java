package lostfound.service;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.model.Post;
import lostfound.model.User;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks thread business rules with real temporary files and a repeatable clock. */
class ThreadServiceTest {
    // @TempDir isolates this test's files from both other tests and the application's data.
    @TempDir
    Path directory;
    private StorageService storage;
    private User creator;
    private User other;
    private User admin;
    private ThreadService service;
    // Fixed time makes timestamp assertions repeatable.
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-06T08:30:00Z"), ZoneOffset.UTC);
    private final LocalDateTime createdAt = LocalDateTime.of(2026, 12, 6, 16, 30);

    // JUnit calls this setup before each test, giving every case its own starting state.
    @BeforeEach
    void setUp() throws IOException {
        storage = new StorageService(directory);
        UserService users = new UserService(storage);
        creator = users.createUser("creator", "Creator");
        other = users.createUser("other", "Helper");
        admin = users.createUser("demo123", "Test Admin");
        service = new ThreadService(creator, storage, clock);
    }

    private DiscussionThread create() throws IOException {
        return service.createThread("Lost umbrella", "蓝色 umbrella\nPlease help.",
                ThreadType.LOST, "图书馆", List.of(), Set.of(ItemTag.DAILY_ITEM));
    }

    private ThreadService reopen(User user) throws IOException {
        return new ThreadService(user, storage, clock);
    }

    @Test
    void createsThreadFolderWithoutAttachments() throws IOException {
        DiscussionThread thread = create();
        assertEquals(createdAt, thread.getCreationTime());
        assertFalse(thread.isRewardOffered());
        assertEquals("threads/1", thread.getDirectory());
        assertTrue(Files.exists(directory.resolve("threads/1/thread.properties")));
        assertTrue(thread.getAttachmentPaths().isEmpty());
        assertEquals(thread.getMainPost().getPostContent(), reopen(creator).getThread(1).getMainPost().getPostContent());
    }


    @Test
    void sharedUserServiceMakesNewUsersAvailableDuringTheSession() throws IOException {
        UserService users = new UserService(storage);
        ThreadService tested = new ThreadService(creator, users, storage, clock);
        DiscussionThread thread = tested.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        User helper = users.createUser("newHelper", "Helper");
        ThreadService helperSession = new ThreadService(helper, users, storage, clock);
        Post reply = helperSession.createPost(thread.getThreadID(), null, "I found it.");
        assertEquals("newhelper", reply.getAuthorID());
        assertEquals("Helper", reply.getAuthorName());
    }


    @ParameterizedTest
    @EnumSource(ThreadType.class)
    void completionDeletesThreadPostsAndCopiedAttachmentsImmediately(ThreadType type) throws IOException {
        Path source = Files.writeString(directory.resolve("note.txt"), "Original attachment");
        DiscussionThread thread = service.createThread("Title", "Text", type, "Library",
                List.of(source), Set.of(ItemTag.DAILY_ITEM));
        long reply = service.createPost(thread.getThreadID(), null, "First reply").getPostID();
        service.createPost(thread.getThreadID(), reply, "Nested reply");
        service.completeThread(thread.getThreadID());
        assertTrue(service.listThreads().isEmpty());
        assertTrue(service.searchThreads(null, Set.of()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.getPosts(thread.getThreadID()));
        assertThrows(IllegalArgumentException.class, () -> service.createPost(thread.getThreadID(), null, "Text"));
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(thread.getThreadID()));
        assertFalse(Files.exists(directory.resolve(thread.getDirectory())));
        try (var folders = Files.list(directory.resolve("threads"))) {
            assertEquals(0, folders.count());
        }
        assertEquals("Original attachment", Files.readString(source));
        assertTrue(reopen(creator).listThreads().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 999})
    void completionRejectsMissingThreadIDs(long threadID) throws IOException {
        create();
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(threadID));
        assertEquals(1, reopen(creator).listThreads().size());
    }


    @Test
    void rewardIsChosenAtCreationAndOnlyForLostThreads() throws IOException {
        DiscussionThread lost = create();
        assertFalse(lost.isRewardOffered());
        DiscussionThread rewarded = service.createThread("Lost", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), true);
        service.createPost(rewarded.getThreadID(), null, "Reply preserves reward");
        assertTrue(reopen(creator).getThread(rewarded.getThreadID()).isRewardOffered());
        assertFalse(reopen(creator).getThread(lost.getThreadID()).isRewardOffered());
        DiscussionThread found = service.createThread("Found", "Text", ThreadType.FOUND,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        assertFalse(found.isRewardOffered());
        assertThrows(IllegalArgumentException.class, () -> service.createThread("Found", "Text", ThreadType.FOUND,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), true));
    }

    @Test
    void differentUsersMayReplyToEarlierPostsAndBrowseAllThreads() throws IOException {
        DiscussionThread thread = create();
        ThreadService helper = reopen(other);
        Post first = helper.createPost(1, null, "I found it");
        ThreadService owner = reopen(creator);
        Post nested = owner.createPost(1, first.getPostID(), "Thank you");
        DiscussionThread restored = reopen(admin).getThread(1);
        assertEquals(other.getNetID(), restored.getPost(first.getPostID()).getAuthorID());
        assertEquals(first.getPostID(), restored.getPost(nested.getPostID()).getParentPostID());
        assertEquals(List.of(thread.getMainPost().getPostID(), first.getPostID(), nested.getPostID()),
                restored.getPosts().stream().map(Post::getPostID).toList());
        assertEquals(1, reopen(other).listThreads().size());
    }

    @Test
    void rejectsMissingAndCrossThreadReplyTargets() throws IOException {
        create();
        DiscussionThread second = create();
        assertThrows(IllegalArgumentException.class, () -> service.createPost(1, 999L, "Text"));
        assertThrows(IllegalArgumentException.class, () -> service.createPost(1, second.getMainPost().getPostID(), "Text"));
        assertThrows(IllegalArgumentException.class, () -> service.createPost(999, null, "Text"));
        assertEquals(1, reopen(creator).getPosts(1).size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void rejectsBlankTextBeforeSaving(String blank) throws IOException {
        assertThrows(IllegalArgumentException.class, () -> service.createThread(blank, "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM)));
        assertThrows(IllegalArgumentException.class, () -> service.createThread("Title", blank, ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM)));
        assertThrows(IllegalArgumentException.class, () -> service.createThread("Title", "Text", ThreadType.FOUND,
                blank, List.of(), Set.of(ItemTag.DAILY_ITEM)));
        assertTrue(service.listThreads().isEmpty());
        assertEquals(1, create().getThreadID());
        assertThrows(IllegalArgumentException.class, () -> service.createPost(1, null, blank));
    }

    @Test
    void lostLocationMayBeBlankAndSurvivesReload() throws IOException {
        DiscussionThread thread = service.createThread("Lost item", "Description", ThreadType.LOST,
                " \t ", List.of(), Set.of(ItemTag.DAILY_ITEM));
        assertEquals("", thread.getLocation());
        assertEquals("", reopen(creator).getThread(thread.getThreadID()).getLocation());
    }

    @Test
    void listAndSnapshotCollectionsAreIndependent() throws IOException {
        DiscussionThread original = create();
        service.listThreads().clear();
        original.getTags().clear();
        original.getPosts().clear();
        original.getAttachmentPaths().add("threads/1/fake.txt");
        service.createPost(1, null, "Reply");
        assertEquals(1, original.getPosts().size());
        assertEquals(2, service.getPosts(1).size());
        assertEquals(Set.of(ItemTag.DAILY_ITEM), service.getThread(1).getTags());
        assertTrue(service.getThread(1).getAttachmentPaths().isEmpty());
    }

    @Test
    void countersHandleDeletionGapsAndRestart() throws IOException {
        create();
        DiscussionThread second = create();
        service.deleteThread(1);
        DiscussionThread third = reopen(creator).createThread("Third", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        assertEquals(3, third.getThreadID());
        assertTrue(third.getMainPost().getPostID() > second.getMainPost().getPostID());
        assertEquals(List.of(2L, 3L), reopen(creator).listThreads().stream().map(DiscussionThread::getThreadID).toList());
    }

    @Test
    void storageFailuresKeepSnapshotsAndDiskUnchanged() throws IOException {
        FailingStorage failing = new FailingStorage(directory);
        ThreadService tested = new ThreadService(creator, failing, clock);
        failing.failSave = true;
        assertThrows(IOException.class, () -> tested.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM)));
        assertFalse(Files.exists(directory.resolve("threads/1")));
        assertTrue(tested.listThreads().isEmpty());
        failing.failSave = false;
        DiscussionThread original = tested.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        byte[] before = Files.readAllBytes(directory.resolve("threads/1/thread.properties"));
        failing.failSave = true;
        assertThrows(IOException.class, () -> tested.createPost(1, null, "Reply"));
        assertSame(original, tested.getThread(1));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("threads/1/thread.properties")));
        failing.failDelete = true;
        assertThrows(IOException.class, () -> tested.completeThread(1));
        assertThrows(IOException.class, () -> tested.deleteThread(1));
        assertSame(original, tested.getThread(1));
        assertEquals(1, reopen(creator).listThreads().size());
    }

    @Test
    void bobAndAmyKeepTheirOwnNamesAndReplyParentsAfterReload() throws IOException {
        UserService users = new UserService(storage);
        User bob = users.signIn(" bob01 ", " Bob ");
        ThreadService bobSession = new ThreadService(bob, users, storage, clock);
        DiscussionThread thread = bobSession.createThread("Bottle", "Lost bottle", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        Post comment = bobSession.createPost(thread.getThreadID(), null, "I saw your bottle in the library.");
        UserService nextUsers = new UserService(storage);
        User amy = nextUsers.signIn("amy02", "Amy");
        ThreadService amySession = new ThreadService(amy, nextUsers, storage, clock);
        Post reply = amySession.createPost(thread.getThreadID(), comment.getPostID(), "Which floor?");
        assertEquals(bob.getNetID(), amySession.getThread(thread.getThreadID()).getAuthorID());
        // Renaming an identity must not rewrite previously published names.
        nextUsers.signIn("bob01", "Robert");
        nextUsers.signIn("anotherBob", "Bob");
        ThreadService restarted = new ThreadService(amy, storage, clock);
        assertEquals("Bob", restarted.getThread(thread.getThreadID()).getPost(comment.getPostID()).getAuthorName());
        Post restored = restarted.getThread(thread.getThreadID()).getPost(reply.getPostID());
        assertEquals("Amy", restored.getAuthorName());
        assertEquals("amy02", restored.getAuthorID());
        assertEquals(comment.getPostID(), restored.getParentPostID());
        Post independent = restarted.createPost(thread.getThreadID(), null, "Another comment");
        assertEquals(thread.getMainPost().getPostID(), independent.getParentPostID());
        assertEquals("oldNetID", new Post(100, 100, "oldNetID", null, "Old text", createdAt).getAuthorName());
    }

    @ParameterizedTest
    @EnumSource(ThreadType.class)
    void amyCanCompleteAndDeleteBobsThreads(ThreadType type) throws IOException {
        UserService users = new UserService(storage);
        User bob = users.signIn("bob", "Bob");
        ThreadService bobSession = new ThreadService(bob, users, storage, clock);
        DiscussionThread first = bobSession.createThread("First", "Description", type,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        DiscussionThread second = bobSession.createThread("Second", "Description", type,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        User amy = users.signIn("amy", "Amy");
        ThreadService amySession = new ThreadService(amy, users, storage, clock);
        amySession.completeThread(first.getThreadID());
        amySession.deleteThread(second.getThreadID());
        ThreadService restarted = new ThreadService(amy, storage, clock);
        assertThrows(IllegalArgumentException.class, () -> restarted.getThread(first.getThreadID()));
        assertThrows(IllegalArgumentException.class, () -> restarted.getThread(second.getThreadID()));
        assertTrue(restarted.listThreads().isEmpty());
        assertFalse(Files.exists(directory.resolve(first.getDirectory())));
        assertFalse(Files.exists(directory.resolve(second.getDirectory())));
    }

    private static final class FailingStorage extends StorageService {
        private boolean failSave;
        private boolean failDelete;

        FailingStorage(Path directory) {
            super(directory);
        }

        @Override
        public void saveThread(DiscussionThread thread) throws IOException {
            if (failSave) throw new IOException("Simulated disk failure");
            super.saveThread(thread);
        }

        @Override
        public void deleteThread(long id) throws IOException {
            if (failDelete) throw new IOException("Simulated deletion failure");
            super.deleteThread(id);
        }
    }
}
