package lostfound.service;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadStatus;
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
import java.time.ZoneId;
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
    void createsOpenThreadFolderWithoutAttachments() throws IOException {
        DiscussionThread thread = create();
        assertEquals(createdAt, thread.getCreationTime());
        assertEquals(ThreadStatus.OPEN, service.getStatus(thread.getThreadID()));
        assertFalse(thread.isRewardOffered());
        assertEquals("threads/1", thread.getDirectory());
        assertTrue(Files.exists(directory.resolve("threads/1/thread.properties")));
        assertTrue(thread.getAttachmentPaths().isEmpty());
        assertEquals(thread.getMainPost().getPostContent(), reopen(creator).getThread(1).getMainPost().getPostContent());
    }


    @Test
    void neverExpiresSurvivesReloadAndLateClocks() throws IOException {
        DiscussionThread thread = service.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), false);
        DiscussionThread restored = reopen(creator).getThread(thread.getThreadID());
        assertEquals(ThreadStatus.OPEN, restored.getStatus());
    }

    @Test
    void sharedUserServiceMakesNewUsersAvailableDuringTheSession() throws IOException {
        UserService users = new UserService(storage);
        ThreadService tested = new ThreadService(creator, users, storage, clock);
        DiscussionThread thread = tested.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        users.createUser("newHelper", "Helper");
        tested.completeThread(thread.getThreadID(), "newHelper", createdAt);
        assertEquals("newhelper", tested.getThread(thread.getThreadID()).getCompletedBy());
        assertEquals("Helper", tested.getUser("newHelper").getUsername());
    }


    @ParameterizedTest
    @EnumSource(ThreadType.class)
    void creatorRecordsCompletingUserAndTimeAndCompletionIsPermanent(ThreadType type) throws IOException {
        DiscussionThread thread = service.createThread("Title", "Text", type, "Library",
                List.of(), Set.of(ItemTag.DAILY_ITEM));
        ThreadService later = new ThreadService(creator, storage,
                Clock.fixed(Instant.parse("2026-12-07T08:30:00Z"), ZoneOffset.UTC));
        LocalDateTime completion = createdAt.plusHours(2);
        DiscussionThread completed = later.completeThread(thread.getThreadID(), other.getNetID(), completion);
        assertEquals(ThreadStatus.COMPLETED, completed.getStatus());
        assertEquals(other.getNetID(), completed.getCompletedBy());
        assertEquals(completion, completed.getCompletionTime());
        assertEquals(ThreadStatus.OPEN, thread.getStatus());
        ThreadService restored = reopen(creator);
        assertEquals(completion, restored.getThread(1).getCompletionTime());
        assertThrows(IllegalStateException.class, () -> restored.updateRewardOffered(1, true));
        assertThrows(IllegalStateException.class, () -> restored.completeThread(1, creator.getNetID(), createdAt));
        restored.createPost(1, null, "Thank you");
        assertEquals(ThreadStatus.COMPLETED, reopen(creator).getStatus(1));
    }

    @Test
    void creatorMayCreditThemselvesAndCompleteAnOverdueThread() throws IOException {
        DiscussionThread thread = create();
        ThreadService later = new ThreadService(creator, storage,
                Clock.fixed(Instant.parse("2027-02-06T08:30:00Z"), ZoneOffset.UTC));
        later.completeThread(thread.getThreadID(), creator.getNetID(), later.now());
        assertEquals(creator.getNetID(), reopen(creator).getThread(1).getCompletedBy());
    }

    @Test
    void rewardEditingRetainsCreatorPermissions() throws IOException {
        create();
        for (User user : List.of(other, admin)) {
            ThreadService outsider = reopen(user);
            assertFalse(outsider.isCreator(1));
            assertThrows(IllegalArgumentException.class, () -> outsider.updateRewardOffered(1, true));
        }
        assertEquals(ThreadStatus.OPEN, reopen(creator).getStatus(1));
    }

    @Test
    void rejectsUnknownCompletersAndInvalidCompletionTimes() throws IOException {
        create();
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(1, "unknown", createdAt));
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(1, other.getNetID(), null));
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(1, other.getNetID(), createdAt.minusSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> service.completeThread(1, other.getNetID(), createdAt.plusSeconds(1)));
        assertEquals(ThreadStatus.OPEN, reopen(creator).getStatus(1));
    }


    @Test
    void rewardIsOptionalEditableAndOnlyForLostThreads() throws IOException {
        DiscussionThread lost = create();
        assertFalse(lost.isRewardOffered());
        service.updateRewardOffered(1, true);
        service.createPost(1, null, "Reply preserves reward");
        assertTrue(reopen(creator).getThread(1).isRewardOffered());
        service.updateRewardOffered(1, false);
        DiscussionThread found = service.createThread("Found", "Text", ThreadType.FOUND,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        assertThrows(IllegalArgumentException.class, () -> service.updateRewardOffered(found.getThreadID(), true));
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
        assertThrows(IOException.class, () -> tested.updateRewardOffered(1, true));
        assertThrows(IOException.class, () -> tested.completeThread(1, other.getNetID(), createdAt));
        assertSame(original, tested.getThread(1));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("threads/1/thread.properties")));
        failing.failDelete = true;
        assertThrows(IOException.class, () -> tested.deleteThread(1));
        assertSame(original, tested.getThread(1));
        assertEquals(1, reopen(creator).listThreads().size());
    }

    @Test
    void legacyExpirationIsIgnoredAndCompletionSurvivesRestart() throws IOException {
        create();
        Path file = directory.resolve("threads/1/thread.properties");
        Files.writeString(file, "\nexpirationTime=2000-01-01T00:00:00\n", java.nio.file.StandardOpenOption.APPEND);
        ThreadService restored = reopen(creator);
        assertEquals(ThreadStatus.OPEN, restored.getStatus(1));
        restored.completeThread(1, creator.getNetID(), restored.now());
        assertEquals(ThreadStatus.COMPLETED, reopen(creator).getStatus(1));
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
        assertFalse(amySession.isCreator(thread.getThreadID()));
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
    void amyCanCompleteAndDeleteBobsThreadsWithoutChangingAuthorship(ThreadType type) throws IOException {
        UserService users = new UserService(storage);
        User bob = users.signIn("bob", "Bob");
        ThreadService bobSession = new ThreadService(bob, users, storage, clock);
        DiscussionThread first = bobSession.createThread("First", "Description", type,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        DiscussionThread second = bobSession.createThread("Second", "Description", type,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        User amy = users.signIn("amy", "Amy");
        ThreadService amySession = new ThreadService(amy, users, storage, clock);
        amySession.completeThread(first.getThreadID(), amy.getNetID(), amySession.now());
        amySession.deleteThread(second.getThreadID());
        ThreadService restarted = new ThreadService(amy, storage, clock);
        assertEquals(ThreadStatus.COMPLETED, restarted.getStatus(first.getThreadID()));
        assertEquals("bob", restarted.getThread(first.getThreadID()).getAuthorID());
        assertEquals("amy", restarted.getThread(first.getThreadID()).getCompletedBy());
        assertThrows(IllegalArgumentException.class, () -> restarted.getThread(second.getThreadID()));
        assertThrows(IllegalStateException.class, () -> restarted.completeThread(first.getThreadID(), "amy", restarted.now()));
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
