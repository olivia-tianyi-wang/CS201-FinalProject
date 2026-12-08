package lostfound.service;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks that filters combine correctly and callers cannot mutate a thread's tag set. */
class ThreadTagsTest {
    @TempDir
    Path directory;

    @ParameterizedTest
    @EnumSource(ItemTag.class)
    void everyEnumTagCanBeSavedReloadedAndFiltered(ItemTag tag) throws IOException {
        StorageService storage = new StorageService(directory);
        ThreadService service = new ThreadService(new UserService(storage).signIn("student", "Student"), storage);
        DiscussionThread thread = create(service, ThreadType.LOST, Set.of(tag));
        ThreadService reopened = new ThreadService(new UserService(storage).getUser("student"), storage);
        assertEquals(Set.of(tag), reopened.getThread(thread.getThreadID()).getTags());
        assertEquals(List.of(thread.getThreadID()), ids(reopened.searchThreads(null, Set.of(tag))));
    }

    @Test
    void combinesTypeWithAllSelectedTagsAndReturnsSortedCopies() throws IOException {
        StorageService storage = new StorageService(directory);
        ThreadService service = new ThreadService(new UserService(storage).signIn("demo123", "Test Admin"), storage);
        create(service, ThreadType.LOST, Set.of(ItemTag.ELECTRONICS));
        create(service, ThreadType.FOUND, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
        create(service, ThreadType.LOST, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
        assertEquals(List.of(1L, 2L, 3L), ids(service.searchThreads(null, Set.of())));
        assertEquals(List.of(1L, 2L, 3L), ids(service.searchThreads(null, null)));
        assertEquals(List.of(2L, 3L), ids(service.searchThreads(null, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM))));
        assertEquals(List.of(3L), ids(service.searchThreads(ThreadType.LOST, Set.of(ItemTag.DAILY_ITEM))));
        assertEquals(List.of(2L), ids(service.listThreadsByType(ThreadType.FOUND)));
        assertTrue(service.searchThreads(null, Set.of(ItemTag.STUDENT_ID_CARD)).isEmpty());
        service.searchThreads(null, Set.of()).clear();
        assertEquals(3, service.listThreads().size());
    }

    @Test
    void requiresTagsAndTypeAndProtectsInputCollections() throws IOException {
        StorageService storage = new StorageService(directory);
        ThreadService service = new ThreadService(new UserService(storage).signIn("demo123", "Test Admin"), storage);
        assertThrows(IllegalArgumentException.class, () -> create(service, ThreadType.LOST, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> create(service, ThreadType.LOST, null));
        assertThrows(IllegalArgumentException.class, () -> create(service, null, Set.of(ItemTag.DAILY_ITEM)));
        Set<ItemTag> invalid = new HashSet<>();
        invalid.add(null);
        assertThrows(IllegalArgumentException.class, () -> create(service, ThreadType.LOST, invalid));
        Set<ItemTag> tags = new HashSet<>(Set.of(ItemTag.ELECTRONICS));
        DiscussionThread thread = create(service, ThreadType.LOST, tags);
        tags.clear();
        assertEquals(Set.of(ItemTag.ELECTRONICS), thread.getTags());
        assertEquals(1, thread.getThreadID());
    }

    private DiscussionThread create(ThreadService service, ThreadType type, Set<ItemTag> tags) throws IOException {
        return service.createThread("Title", "Text", type, "Library", List.of(), tags);
    }

    // A stream maps each thread to its ID, making expected filter results easy to compare.
    private List<Long> ids(List<DiscussionThread> threads) {
        return threads.stream().map(DiscussionThread::getThreadID).toList();
    }
}
