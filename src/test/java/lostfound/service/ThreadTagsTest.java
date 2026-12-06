package lostfound.service;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.model.User;
import lostfound.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

class ThreadTagsTest {
    @TempDir
    Path directory;
    private String imagePath;
    private ThreadService service;
    private final LocalDateTime eventTime = LocalDateTime.of(2026, 12, 5, 16, 30);

    @BeforeEach
    void setUp() throws IOException {
        Path image = directory.resolve("image.png");
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image.toFile());
        imagePath = image.toAbsolutePath().toString();
        service = reopen();
    }

    private ThreadService reopen() throws IOException {
        return new ThreadService(new User("tester"), new StorageService(directory));
    }

    private DiscussionThread create(ThreadType type, Set<ItemTag> tags) throws IOException {
        return service.createThread("Item", "Description", type, "Library", eventTime, imagePath, tags);
    }

    @ParameterizedTest
    @EnumSource(ThreadType.class)
    void tagsSurviveRepliesSnapshotsAndReloadWithDefensiveCopies(ThreadType type) throws IOException {
        Set<ItemTag> selected = new HashSet<>();
        assertTrue(selected.add(ItemTag.ELECTRONICS));
        assertFalse(selected.add(ItemTag.ELECTRONICS));
        selected.add(ItemTag.DAILY_ITEM);
        DiscussionThread original = create(type, selected);
        Set<ItemTag> expected = Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM);
        selected.clear();
        original.getTags().clear();
        assertEquals(expected, original.getTags());
        service.createPost(original.getThreadID(), null, "Reply");
        assertEquals(expected, original.getTags());
        assertEquals(expected, service.getThread(original.getThreadID()).getTags());
        ThreadService restored = reopen();
        assertEquals(expected, restored.getThread(original.getThreadID()).getTags());
        assertEquals(eventTime, restored.getThread(original.getThreadID()).getEventTime());
        assertEquals(2, restored.getPosts(original.getThreadID()).size());
        assertEquals(1, restored.searchThreads(type, expected).size());
        restored.deleteThread(original.getThreadID());
        assertTrue(restored.searchThreads(type, expected).isEmpty());
        assertTrue(reopen().searchThreads(null, expected).isEmpty());
    }

    @Test
    void modelAndServiceRejectInvalidRequiredTagsWithoutConsumingIDs() throws IOException {
        Set<ItemTag> withNull = new HashSet<>();
        withNull.add(ItemTag.DAILY_ITEM);
        withNull.add(null);
        List<Set<ItemTag>> invalid = new ArrayList<>();
        invalid.add(null);
        invalid.add(Set.of());
        invalid.add(withNull);
        for (Set<ItemTag> tags : invalid) {
            assertThrows(IllegalArgumentException.class, () -> create(ThreadType.LOST, tags));
        }
        assertTrue(service.listThreads().isEmpty());
        assertTrue(reopen().listThreads().isEmpty());
        DiscussionThread valid = create(ThreadType.LOST, Set.of(ItemTag.STUDENT_ID_CARD));
        assertEquals(1, valid.getThreadID());
        assertEquals(1, valid.getMainPost().getPostID());
        for (Set<ItemTag> tags : invalid) {
            assertThrows(IllegalArgumentException.class, () -> new DiscussionThread(
                    valid.getThreadID(), valid.getAuthorID(), valid.getTitle(), valid.getCreationTime(),
                    valid.getMainPost().getPostID(), valid.getPosts(), valid.getThreadType(),
                    valid.getLocation(), valid.getEventTime(), valid.getImagePath(), tags));
        }
    }

    private void createSearchFixture() throws IOException {
        create(ThreadType.LOST, Set.of(ItemTag.ELECTRONICS));
        create(ThreadType.FOUND, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
        create(ThreadType.LOST, Set.of(ItemTag.STUDENT_ID_CARD));
        create(ThreadType.FOUND, Set.of(ItemTag.DAILY_ITEM));
        create(ThreadType.LOST, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
        create(ThreadType.FOUND, Set.of(ItemTag.STUDENT_ID_CARD));
        create(ThreadType.LOST, Set.of(ItemTag.ELECTRONICS, ItemTag.STUDENT_ID_CARD, ItemTag.DAILY_ITEM));
    }

    @ParameterizedTest
    @CsvSource({
            "ALL, NONE, '1 2 3 4 5 6 7'",
            "LOST, NONE, '1 3 5 7'",
            "FOUND, NONE, '2 4 6'",
            "ALL, ELECTRONICS, '1 2 5 7'",
            "ALL, STUDENT_ID_CARD, '3 6 7'",
            "ALL, DAILY_ITEM, '2 4 5 7'",
            "LOST, ELECTRONICS, '1 5 7'",
            "FOUND, ELECTRONICS, '2'",
            "FOUND, STUDENT_ID_CARD, '6'",
            "FOUND, DAILY_ITEM, '2 4'",
            "ALL, ELECTRONICS+DAILY_ITEM, '2 5 7'",
            "LOST, ELECTRONICS+DAILY_ITEM, '5 7'",
            "ALL, ELECTRONICS+STUDENT_ID_CARD+DAILY_ITEM, '7'",
            "FOUND, ELECTRONICS+STUDENT_ID_CARD, NONE"
    })
    void independentAndCombinedFiltersReturnSortedMatches(String type, String tagText, String expectedText)
            throws IOException {
        createSearchFixture();
        Set<ItemTag> selected = new HashSet<>();
        if (!tagText.equals("NONE")) {
            for (String tag : tagText.split("\\+")) {
                selected.add(ItemTag.valueOf(tag));
            }
        }
        List<Long> expected = new ArrayList<>();
        if (!expectedText.equals("NONE")) {
            for (String id : expectedText.split(" ")) {
                expected.add(Long.parseLong(id));
            }
        }
        ThreadType selectedType = type.equals("ALL") ? null : ThreadType.valueOf(type);
        assertEquals(expected, ids(service.searchThreads(selectedType, selected)));
        assertEquals(expected, ids(reopen().searchThreads(selectedType, selected)));
    }

    @Test
    void clearingFiltersAndChangingResultsNeverChangesSourceOrLaterSearches() throws IOException {
        createSearchFixture();
        Set<ItemTag> electronics = Set.of(ItemTag.ELECTRONICS);
        assertEquals(List.of(1L, 5L, 7L), ids(service.searchThreads(ThreadType.LOST, electronics)));
        assertEquals(List.of(1L, 2L, 5L, 7L), ids(service.searchThreads(null, electronics)));
        assertEquals(List.of(1L, 3L, 5L, 7L), ids(service.searchThreads(ThreadType.LOST, Set.of())));
        assertEquals(ids(service.listThreads()), ids(service.searchThreads(null, null)));
        assertEquals(ids(service.listThreadsByType(ThreadType.FOUND)),
                ids(service.searchThreads(ThreadType.FOUND, null)));
        Set<ItemTag> mutable = new HashSet<>(electronics);
        service.searchThreads(ThreadType.LOST, mutable).clear();
        assertEquals(electronics, mutable);
        assertEquals(7, service.searchThreads(null, Set.of()).size());
        assertEquals(4, service.searchThreads(null, electronics).size());
        assertEquals(7, reopen().listThreads().size());
        assertThrows(IllegalArgumentException.class, () -> service.listThreadsByType(null));
    }

    @Test
    void searchRejectsNullTagElementsEvenWhenStorageIsEmpty() {
        Set<ItemTag> selected = new HashSet<>();
        selected.add(null);
        assertThrows(IllegalArgumentException.class, () -> service.searchThreads(null, selected));
        assertTrue(service.searchThreads(null, null).isEmpty());
    }

    @Test
    void persistenceUsesEnumOrderAndDeduplicatesSavedTags() throws IOException {
        DiscussionThread thread = create(ThreadType.FOUND, Set.of(ItemTag.DAILY_ITEM, ItemTag.ELECTRONICS));
        Path file = file(thread);
        assertEquals("ELECTRONICS,DAILY_ITEM", read(file).getProperty("tags"));
        Properties saved = read(file);
        saved.setProperty("tags", "ELECTRONICS,ELECTRONICS,DAILY_ITEM");
        write(file, saved);
        DiscussionThread restored = reopen().getThread(thread.getThreadID());
        assertEquals(Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM), restored.getTags());
        new StorageService(directory).saveThread(restored);
        assertEquals("ELECTRONICS,DAILY_ITEM", read(file).getProperty("tags"));
    }

    @Test
    void oldFilesWithoutTagsAreRejectedWithoutMigration() throws IOException {
        Path file = file(create(ThreadType.LOST, Set.of(ItemTag.DAILY_ITEM)));
        Properties saved = read(file);
        saved.remove("tags");
        write(file, saved);
        assertInvalidUnchanged(file);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "BOOKS", "electronics", "ELECTRONICS,", ",DAILY_ITEM",
            "ELECTRONICS,,DAILY_ITEM", "ELECTRONICS, DAILY_ITEM"})
    void invalidStoredTagsAreRejectedWithoutRewriting(String value) throws IOException {
        Path file = file(create(ThreadType.FOUND, Set.of(ItemTag.DAILY_ITEM)));
        Properties saved = read(file);
        saved.setProperty("tags", value);
        write(file, saved);
        assertInvalidUnchanged(file);
    }

    private List<Long> ids(List<DiscussionThread> threads) {
        List<Long> ids = new ArrayList<>();
        for (DiscussionThread thread : threads) {
            ids.add(thread.getThreadID());
        }
        return ids;
    }

    private Path file(DiscussionThread thread) {
        return directory.resolve("threads/" + thread.getThreadID() + ".properties");
    }

    private Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private void write(Path file, Properties properties) throws IOException {
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "Temporary test data");
        }
    }

    private void assertInvalidUnchanged(Path file) throws IOException {
        byte[] before = Files.readAllBytes(file);
        IOException exception = assertThrows(IOException.class, this::reopen);
        assertTrue(exception.getMessage().contains(file.toString()));
        assertArrayEquals(before, Files.readAllBytes(file));
    }
}
