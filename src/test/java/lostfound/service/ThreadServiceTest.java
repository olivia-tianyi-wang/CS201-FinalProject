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
    // Fixed time makes expiration assertions repeatable; the service converts UTC to Beijing.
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
    void createsThreadFolderWithoutAttachmentsAndUsesOneCalendarMonth() throws IOException {
        DiscussionThread thread = create();
        assertEquals(createdAt, thread.getCreationTime());
        assertEquals(createdAt.plusMonths(1), thread.getExpirationTime());
        assertEquals(ThreadStatus.OPEN, service.getStatus(thread.getThreadID()));
        assertFalse(thread.isRewardOffered());
        assertEquals("threads/1", thread.getDirectory());
        assertTrue(Files.exists(directory.resolve("threads/1/thread.properties")));
        assertTrue(thread.getAttachmentPaths().isEmpty());
        assertEquals(thread.getMainPost().getPostContent(), reopen(creator).getThread(1).getMainPost().getPostContent());
    }

    @Test
    void defaultMonthClampsMonthEndAndUsesBeijingTime() throws IOException {
        Clock january = Clock.fixed(Instant.parse("2027-01-31T08:30:00Z"), ZoneId.of("America/New_York"));
        ThreadService tested = new ThreadService(creator, storage, january);
        DiscussionThread thread = tested.createThread("Title", "Text", ThreadType.FOUND,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM));
        assertEquals(LocalDateTime.of(2027, 1, 31, 16, 30), thread.getCreationTime());
        assertEquals(LocalDateTime.of(2027, 2, 28, 16, 30), thread.getExpirationTime());
    }

    @Test
    void neverExpiresSurvivesReloadAndLateClocks() throws IOException {
        DiscussionThread thread = service.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), null, false);
        DiscussionThread restored = reopen(creator).getThread(thread.getThreadID());
        assertNull(restored.getExpirationTime());
        assertEquals(ThreadStatus.OPEN, restored.getStatus(createdAt.plusYears(10)));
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

    @Test
    void expirationIsAnOverdueLabelAndCreatorCanExtendOrRemoveIt() throws IOException {
        DiscussionThread thread = create();
        LocalDateTime expiration = thread.getExpirationTime();
        ThreadService later = new ThreadService(creator, storage,
                Clock.fixed(expiration.atZone(ZoneId.of("Asia/Shanghai")).toInstant(), ZoneOffset.UTC));
        assertEquals(ThreadStatus.OVERDUE, later.getStatus(1));
        assertEquals(ThreadStatus.OPEN, later.getThread(1).getStatus());
        later.createPost(1, null, "Overdue threads still accept replies");
        later.updateExpiration(1, expiration.plusMonths(1));
        assertEquals(ThreadStatus.OPEN, later.getStatus(1));
        later.updateExpiration(1, null);
        assertNull(reopen(creator).getThread(1).getExpirationTime());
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
        assertEquals(ThreadStatus.COMPLETED, completed.getStatus(createdAt.plusYears(1)));
        assertEquals(other.getNetID(), completed.getCompletedBy());
        assertEquals(completion, completed.getCompletionTime());
        assertEquals(ThreadStatus.OPEN, thread.getStatus());
        ThreadService restored = reopen(creator);
        assertEquals(completion, restored.getThread(1).getCompletionTime());
        assertThrows(IllegalStateException.class, () -> restored.updateExpiration(1, null));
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
    void neitherNormalUsersNorAdminsOverrideCreatorPermissions() throws IOException {
        create();
        for (User user : List.of(other, admin)) {
            ThreadService outsider = reopen(user);
            assertFalse(outsider.isCreator(1));
            assertThrows(IllegalArgumentException.class, () -> outsider.completeThread(1, user.getNetID(), createdAt));
            assertThrows(IllegalArgumentException.class, () -> outsider.updateExpiration(1, null));
            assertThrows(IllegalArgumentException.class, () -> outsider.updateRewardOffered(1, true));
            assertThrows(IllegalArgumentException.class, () -> outsider.deleteThread(1));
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
    void rejectsPastExpirationWithoutChangingTheThread() throws IOException {
        create();
        assertThrows(IllegalArgumentException.class, () -> service.updateExpiration(1, createdAt));
        assertThrows(IllegalArgumentException.class, () -> service.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), createdAt.minusSeconds(1), false));
        assertEquals(createdAt.plusMonths(1), reopen(creator).getThread(1).getExpirationTime());
        assertEquals(1, service.listThreads().size());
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
                "Library", List.of(), Set.of(ItemTag.DAILY_ITEM), null, true));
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
        assertThrows(IOException.class, () -> tested.updateExpiration(1, null));
        assertThrows(IOException.class, () -> tested.updateRewardOffered(1, true));
        assertThrows(IOException.class, () -> tested.completeThread(1, other.getNetID(), createdAt));
        assertSame(original, tested.getThread(1));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("threads/1/thread.properties")));
        failing.failDelete = true;
        assertThrows(IOException.class, () -> tested.deleteThread(1));
        assertSame(original, tested.getThread(1));
        assertEquals(1, reopen(creator).listThreads().size());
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
