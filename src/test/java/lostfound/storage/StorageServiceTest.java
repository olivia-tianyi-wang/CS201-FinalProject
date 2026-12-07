package lostfound.storage;

import lostfound.enums.ItemTag;
import lostfound.enums.ThreadType;
import lostfound.model.DiscussionThread;
import lostfound.service.ThreadService;
import lostfound.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks file round trips, attachment copies and rejection of damaged saved records. */
class StorageServiceTest {
    // JUnit creates a temporary directory for each test and removes it afterward.
    @TempDir
    Path directory;
    private Path data;
    private StorageService storage;
    private ThreadService service;
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-06T08:30:00Z"), ZoneOffset.UTC);

    // Shared setup runs before every test rather than reusing records across test cases.
    @BeforeEach
    void setUp() throws IOException {
        data = directory.resolve("data");
        storage = new StorageService(data);
        service = reopen(storage);
    }

    // Construct a new service to check saved data rather than the previous in-memory map.
    private ThreadService reopen(StorageService candidate) throws IOException {
        return new ThreadService(new UserService(candidate).signIn("demo123", "Test Admin"), candidate, clock);
    }

    private DiscussionThread create(List<Path> sources) throws IOException {
        return service.createThread("图书馆 umbrella", "Text\n多行", ThreadType.LOST,
                "Library", sources, Set.of(ItemTag.DAILY_ITEM, ItemTag.ELECTRONICS));
    }

    private Path metadata(long id) {
        return data.resolve("threads/" + id + "/thread.properties");
    }

    @Test
    void copiesMultipleSameNamedAttachmentsAndKeepsOriginalFiles() throws IOException {
        Path first = Files.createDirectories(directory.resolve("first")).resolve("photo.PNG");
        Path second = Files.createDirectories(directory.resolve("second")).resolve("photo.PNG");
        Path note = directory.resolve("说明.txt");
        Files.writeString(first, "first bytes");
        Files.writeString(second, "second bytes");
        Files.writeString(note, "Unicode 内容");
        DiscussionThread thread = create(List.of(first, second, note));
        assertEquals(List.of("threads/1/attachment-001.png", "threads/1/attachment-002.png",
                "threads/1/attachment-003.txt"), thread.getAttachmentPaths());
        assertEquals("first bytes", Files.readString(storage.resolveAttachment(thread.getAttachmentPaths().get(0))));
        assertEquals("second bytes", Files.readString(storage.resolveAttachment(thread.getAttachmentPaths().get(1))));
        assertEquals("Unicode 内容", Files.readString(storage.resolveAttachment(thread.getAttachmentPaths().get(2))));
        Files.delete(first);
        Files.delete(second);
        DiscussionThread restored = reopen(storage).getThread(1);
        assertEquals(thread.getAttachmentPaths(), restored.getAttachmentPaths());
        assertEquals("first bytes", Files.readString(storage.resolveAttachment(restored.getAttachmentPaths().get(0))));
        service.deleteThread(1);
        assertFalse(Files.exists(data.resolve("threads/1")));
        assertEquals("Unicode 内容", Files.readString(note));
        assertTrue(reopen(storage).listThreads().isEmpty());
    }

    @Test
    void movingDataFolderPreservesUsersThreadsAndAttachments() throws IOException {
        Path original = directory.resolve("original.bin");
        Files.write(original, new byte[]{1, 2, 3, 4});
        DiscussionThread thread = create(List.of(original));
        service.updateRewardOffered(1, true);
        service.completeThread(1, "demo123", service.now());
        Path moved = directory.resolve("moved data");
        Files.move(data, moved);
        Files.delete(original);
        StorageService movedStorage = new StorageService(moved);
        ThreadService restoredService = reopen(movedStorage);
        DiscussionThread restored = restoredService.getThread(1);
        assertEquals(thread.getAttachmentPaths(), restored.getAttachmentPaths());
        assertArrayEquals(new byte[]{1, 2, 3, 4},
                Files.readAllBytes(movedStorage.resolveAttachment(restored.getAttachmentPaths().get(0))));
        assertEquals("Test Admin", restoredService.getCurrentUser().getUsername());
        assertTrue(restored.isRewardOffered());
        assertNotNull(restored.getCompletionTime());
    }

    @Test
    void metadataContainsOnlyRelativeAttachmentReferencesAndNoEventDate() throws IOException {
        Path source = Files.writeString(directory.resolve("file.txt"), "Text");
        create(List.of(source));
        Properties saved = read(metadata(1));
        assertEquals("1.1.0", saved.getProperty("formatVersion"));
        assertEquals("threads/1/attachment-001.txt", saved.getProperty("attachments.0"));
        assertEquals("ELECTRONICS,DAILY_ITEM", saved.getProperty("tags"));
        assertFalse(saved.containsKey("eventTime"));
        assertFalse(saved.containsKey("eventDate"));
        assertFalse(saved.containsKey("imagePath"));
        assertFalse(Files.readString(metadata(1)).contains(directory.toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.3.0", "1.0.0"})
    void loadsLegacyRecordsAndUpgradesOnlyOnSave(String version) throws IOException {
        Path image = Files.write(directory.resolve("image.png"), new byte[]{1, 2, 3});
        create(List.of(image));
        long parent = service.createPost(1, null, "First reply").getPostID();
        long child = service.createPost(1, parent, "Nested reply").getPostID();
        Properties legacy = read(metadata(1));
        legacy.setProperty("formatVersion", version);
        if (version.equals("1.0.0")) {
            legacy.setProperty("expirationTime", "2000-01-01T00:00");
            for (var post : service.getPosts(1)) {
                legacy.remove("posts." + post.getPostID() + ".authorName");
            }
        }
        write(metadata(1), legacy);
        byte[] before = Files.readAllBytes(metadata(1));
        ThreadService loaded = reopen(storage);
        assertArrayEquals(before, Files.readAllBytes(metadata(1)));
        loaded.createPost(1, child, "Another reply");
        DiscussionThread saved = reopen(storage).getThread(1);
        assertEquals(4, saved.getPosts().size());
        assertEquals(parent, saved.getPost(child).getParentPostID());
        assertEquals("Nested reply", saved.getPost(child).getPostContent());
        assertEquals(version.equals("1.0.0") ? "demo123" : "Test Admin", saved.getPost(child).getAuthorName());
        assertEquals("OPEN", saved.getStatus().name());
        assertArrayEquals(Files.readAllBytes(image),
                Files.readAllBytes(storage.resolveAttachment(saved.getAttachmentPaths().get(0))));
        assertEquals("1.1.0", read(metadata(1)).getProperty("formatVersion"));
        assertFalse(read(metadata(1)).containsKey("expirationTime"));
    }

    @Test
    void unsupportedImageExtensionsAreValidGeneralAttachments() throws IOException {
        Path source = Files.writeString(directory.resolve("notes.pdf"), "Document bytes");
        DiscussionThread thread = create(List.of(source));
        assertEquals("threads/1/attachment-001.pdf", thread.getAttachmentPaths().get(0));
    }

    @Test
    void missingFilesDirectoriesAndNullAttachmentListsAreRejectedBeforeCreation() throws IOException {
        Path folder = Files.createDirectory(directory.resolve("folder"));
        assertThrows(IllegalArgumentException.class, () -> create(List.of(directory.resolve("missing.png"))));
        assertThrows(IllegalArgumentException.class, () -> create(List.of(folder)));
        assertThrows(IllegalArgumentException.class, () -> create(null));
        assertTrue(service.listThreads().isEmpty());
        assertEquals(1, create(List.of()).getThreadID());
    }

    @Test
    void relativeSourcePathsAndRelativeStorageRootsWorkWithoutAbsoluteSavedReferences() throws IOException {
        // Use a temporary folder beneath the working directory for this portability regression.
        Path relativeRoot = Files.createTempDirectory(Path.of("target"), "relative-storage-");
        try {
            StorageService relativeStorage = new StorageService(relativeRoot.resolve("data"));
            ThreadService tested = reopen(relativeStorage);
            Path source = Files.writeString(relativeRoot.resolve("source.txt"), "relative upload");
            DiscussionThread thread = tested.createThread("Title", "Text", ThreadType.FOUND,
                    "Library", List.of(source), Set.of(ItemTag.DAILY_ITEM));
            Path resolved = relativeStorage.resolveAttachment(thread.getAttachmentPaths().get(0));
            assertFalse(resolved.isAbsolute());
            assertEquals("relative upload", Files.readString(resolved));
            tested.deleteThread(thread.getThreadID());
        } finally {
            try (var entries = Files.walk(relativeRoot)) {
                for (Path entry : entries.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(entry);
            }
        }
    }

    @Test
    void failedSaveRollsBackTheCopiedAttachmentsAndNewFolder() throws IOException {
        StorageService failing = new StorageService(data) {
            @Override
            public void saveThread(DiscussionThread thread) throws IOException {
                throw new IOException("Simulated save failure");
            }
        };
        ThreadService tested = reopen(failing);
        Path source = Files.writeString(directory.resolve("source.txt"), "Original");
        assertThrows(IOException.class, () -> tested.createThread("Title", "Text", ThreadType.LOST,
                "Library", List.of(source), Set.of(ItemTag.DAILY_ITEM)));
        assertFalse(Files.exists(data.resolve("threads/1")));
        assertEquals("Original", Files.readString(source));
        assertTrue(tested.listThreads().isEmpty());
        assertTrue(reopen(storage).listThreads().isEmpty());
    }

    @Test
    void ignoresPlaceholdersAndDeletionRemnants() throws IOException {
        Path folders = Files.createDirectories(data.resolve("threads"));
        Files.writeString(folders.resolve(".gitkeep"), "");
        Files.writeString(folders.resolve("partial.tmp"), "unfinished");
        Files.createDirectory(folders.resolve(".deleted-1-remnant"));
        assertTrue(reopen(storage).listThreads().isEmpty());
    }

    @Test
    void ignoresFilesOutsideTheThreadFolderFormat() throws IOException {
        Path folders = Files.createDirectories(data.resolve("threads"));
        Path old = Files.writeString(folders.resolve("1.properties"), "threadID=1\n");
        assertTrue(reopen(storage).listThreads().isEmpty());
        assertEquals("threadID=1\n", Files.readString(old));
    }

    @ParameterizedTest
    @CsvSource({
            "threadID, 2", "threadType, INVALID", "status, INVALID",
            "status, OVERDUE", "status, COMPLETED", "rewardOffered, maybe",
            "completedBy, demo123", "completionTime, 2026-12-06T16:30",
            "attachmentCount, -1", "formatVersion, INVALID",
            "mainPostID, 999", "posts.1.authorID, missing", "posts.1.threadID, 2",
            "posts.1.parentPostID, 999", "posts.1.creationTime, 2026-12-05T16:30"
    })
    void rejectsCorruptedRecordsWithoutRewriting(String key, String value) throws IOException {
        create(List.of());
        Properties properties = read(metadata(1));
        properties.setProperty(key, value);
        write(metadata(1), properties);
        byte[] before = Files.readAllBytes(metadata(1));
        assertThrows(IOException.class, () -> reopen(storage));
        assertArrayEquals(before, Files.readAllBytes(metadata(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"formatVersion", "threadID", "authorID", "title", "location", "tags",
            "rewardOffered", "status", "completedBy", "completionTime", "attachmentCount"})
    void missingFieldsAreRejectedWithoutInventingValues(String key) throws IOException {
        create(List.of());
        Properties properties = read(metadata(1));
        properties.remove(key);
        write(metadata(1), properties);
        assertThrows(IOException.class, () -> reopen(storage));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../file.txt", "/tmp/file.txt", "threads/2/file.txt",
            "threads/1/../file.txt", "threads\\1\\file.txt", "threads/1/nested/file.txt"})
    void attachmentReferencesCannotEscapeTheirOwnThreadFolder(String path) throws IOException {
        Path source = Files.writeString(directory.resolve("source.txt"), "Original");
        create(List.of(source));
        Properties properties = read(metadata(1));
        properties.setProperty("attachments.0", path);
        write(metadata(1), properties);
        assertThrows(IOException.class, () -> reopen(storage));
    }

    @Test
    void missingCopiedAttachmentDoesNotBlockTextOrReplies() throws IOException {
        Path source = Files.writeString(directory.resolve("source.txt"), "Original");
        DiscussionThread thread = create(List.of(source));
        Files.delete(storage.resolveAttachment(thread.getAttachmentPaths().get(0)));
        ThreadService restored = reopen(storage);
        restored.createPost(1, null, "Reply still works");
        assertEquals(2, reopen(storage).getPosts(1).size());
    }

    private Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return properties;
    }

    private void write(Path file, Properties properties) throws IOException {
        try (Writer writer = Files.newBufferedWriter(file)) {
            properties.store(writer, "Test data");
        }
    }
}
