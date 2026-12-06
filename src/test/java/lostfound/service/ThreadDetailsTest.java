package lostfound.service;

import lostfound.enums.ThreadType;
import lostfound.enums.ItemTag;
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
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.Set;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.TimeZone;
import java.util.Properties;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class ThreadDetailsTest {
    @TempDir
    Path directory;
    private Path image;
    private ThreadService service;
    private final LocalDateTime eventTime = LocalDateTime.of(2026, 12, 5, 16, 30);
    private final LocalDateTime publishedAt = LocalDateTime.of(2026, 12, 6, 16, 30);

    @BeforeEach
    void setUp() throws IOException {
        image = directory.resolve("物品 photo.png");
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image.toFile());
        service = reopen();
    }

    private ThreadService reopen() throws IOException {
        return new ThreadService(new User("tester"), new StorageService(directory),
                Clock.fixed(Instant.parse("2026-12-06T08:30:00Z"), ZoneOffset.UTC));
    }

    private DiscussionThread create(ThreadType type, String location, LocalDateTime time, String path)
            throws IOException {
        return service.createThread("Umbrella", "蓝色 umbrella", type, location, time, path, Set.of(ItemTag.DAILY_ITEM));
    }

    @ParameterizedTest
    @EnumSource(ThreadType.class)
    void detailsAndReplyLinksSurviveSnapshotsAndRestart(ThreadType type) throws IOException {
        DiscussionThread original = create(type, "图书馆 Library Second Floor", eventTime, image.toString());
        Post reply = service.createPost(original.getThreadID(), null, "Reply to main");
        Post nested = service.createPost(original.getThreadID(), reply.getPostID(), "Reply to reply");
        DiscussionThread restored = reopen().getThread(original.getThreadID());
        for (DiscussionThread thread : new DiscussionThread[]{original,
                service.getThread(original.getThreadID()), restored}) {
            assertEquals(type, thread.getThreadType());
            assertEquals("图书馆 Library Second Floor", thread.getLocation());
            assertEquals(eventTime, thread.getEventTime());
            assertEquals(publishedAt, thread.getCreationTime());
            assertNotEquals(thread.getCreationTime(), thread.getEventTime());
            assertEquals(image.toAbsolutePath().toString(), thread.getImagePath());
        }
        assertEquals(reply.getPostID(), restored.getPost(nested.getPostID()).getParentPostID());
        assertEquals(3, restored.getPosts().size());
        assertEquals(1, reopen().listThreadsByType(type).size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void rejectsBlankLocationInServiceAndModel(String location) throws IOException {
        assertThrows(IllegalArgumentException.class,
                () -> create(ThreadType.LOST, location, eventTime, image.toString()));
        DiscussionThread valid = create(ThreadType.FOUND, "Library", eventTime, image.toString());
        assertEquals(1, valid.getThreadID());
        assertThrows(IllegalArgumentException.class, () -> new DiscussionThread(
                valid.getThreadID(), valid.getAuthorID(), valid.getTitle(), valid.getCreationTime(),
                valid.getMainPost().getPostID(), valid.getPosts(), valid.getThreadType(),
                location, eventTime, image.toString(), Set.of(ItemTag.DAILY_ITEM)));
    }

    @Test
    void rejectsNullEventTimeInServiceAndModel() throws IOException {
        assertThrows(IllegalArgumentException.class,
                () -> create(ThreadType.LOST, "Library", null, image.toString()));
        DiscussionThread valid = create(ThreadType.FOUND, "Library", eventTime, image.toString());
        assertEquals(1, valid.getThreadID());
        assertThrows(IllegalArgumentException.class, () -> new DiscussionThread(
                valid.getThreadID(), valid.getAuthorID(), valid.getTitle(), valid.getCreationTime(),
                valid.getMainPost().getPostID(), valid.getPosts(), valid.getThreadType(),
                "Library", null, image.toString(), Set.of(ItemTag.DAILY_ITEM)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n", "bad\u0000.png"})
    void rejectsBlankOrInvalidImagePath(String path) throws IOException {
        assertThrows(IllegalArgumentException.class,
                () -> create(ThreadType.LOST, "Library", eventTime, path));
        assertTrue(reopen().listThreads().isEmpty());
    }

    @Test
    void rejectsMissingUnsupportedAndDirectoryImagesBeforeAllocatingIDs() throws IOException {
        Path unsupported = directory.resolve("image.gif");
        Files.writeString(unsupported, "not a supported extension");
        Path folder = Files.createDirectory(directory.resolve("folder.png"));
        for (Path path : new Path[]{directory.resolve("missing.png"), unsupported, folder}) {
            assertThrows(IllegalArgumentException.class,
                    () -> create(ThreadType.LOST, "Library", eventTime, path.toString()));
        }
        assertTrue(reopen().listThreads().isEmpty());
        assertEquals(1, create(ThreadType.LOST, "Library", eventTime, image.toString()).getThreadID());
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpg", "jpeg", "png", "JPG", "JPEG", "PNG"})
    void acceptsSupportedExtensionsAndStoresAbsolutePath(String extension) throws IOException {
        Path selected = directory.resolve("测试 image." + extension);
        String format = extension.equalsIgnoreCase("png") ? "png" : "jpg";
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), format, selected.toFile());
        Path relative = Path.of("").toAbsolutePath().relativize(selected.toAbsolutePath());
        byte[] before = Files.readAllBytes(selected);
        DiscussionThread thread = create(ThreadType.FOUND, "Library", eventTime, relative.toString());
        assertEquals(selected.toAbsolutePath().normalize().toString(), thread.getImagePath());
        assertEquals(thread.getImagePath(), reopen().getThread(thread.getThreadID()).getImagePath());
        assertArrayEquals(before, Files.readAllBytes(selected));
        assertFalse(Files.exists(directory.resolve("images")));
        try (var files = Files.list(directory)) {
            assertEquals(3, files.count()); // original fixture, selected image, threads directory
        }
        service.deleteThread(thread.getThreadID());
        assertArrayEquals(before, Files.readAllBytes(selected));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void missingOrMovedImageDoesNotBlockLoadOrReplies(boolean move) throws IOException {
        DiscussionThread thread = create(ThreadType.LOST, "Library 图书馆", eventTime, image.toString());
        Post reply = service.createPost(thread.getThreadID(), null, "First reply");
        if (move) {
            Files.move(image, directory.resolve("renamed.png"));
        } else {
            Files.delete(image);
        }
        ThreadService reopened = reopen();
        DiscussionThread restored = reopened.getThread(thread.getThreadID());
        assertEquals(image.toAbsolutePath().toString(), restored.getImagePath());
        assertEquals(thread.getLocation(), restored.getLocation());
        assertEquals(eventTime, restored.getEventTime());
        assertEquals("蓝色 umbrella", restored.getMainPost().getPostContent());
        assertEquals(ThreadType.LOST, restored.getThreadType());
        assertEquals(2, restored.getPosts().size());
        reopened.createPost(thread.getThreadID(), reply.getPostID(), "Still works");
        assertEquals(3, reopen().getPosts(thread.getThreadID()).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"location", "eventTime", "imagePath"})
    void missingNewFieldsAreRejectedWithoutMigration(String key) throws IOException {
        Path file = savedFile();
        Properties properties = read(file);
        properties.remove(key);
        write(file, properties);
        assertInvalidFileUnchanged(file);
    }

    @ParameterizedTest
    @ValueSource(strings = {"location", "eventTime", "imagePath"})
    void blankNewFieldsAreRejectedWithoutRewriting(String key) throws IOException {
        Path file = savedFile();
        Properties properties = read(file);
        properties.setProperty(key, "   ");
        write(file, properties);
        assertInvalidFileUnchanged(file);
    }

    @Test
    void invalidStoredTimeIsRejectedWithoutRewriting() throws IOException {
        Path file = savedFile();
        Properties properties = read(file);
        properties.setProperty("eventTime", "not-an-instant");
        write(file, properties);
        assertInvalidFileUnchanged(file);
    }

    @Test
    void beijingEventTimeRoundTripsWithoutConversionOrOffset() throws IOException {
        DiscussionThread thread = create(ThreadType.LOST, "Library", eventTime, image.toString());
        assertEquals(LocalDateTime.of(2026, 12, 5, 16, 30), thread.getEventTime());
        Path file = directory.resolve("threads/" + thread.getThreadID() + ".properties");
        Properties saved = read(file);
        assertEquals("2026-12-05T16:30", saved.getProperty("eventTime"));
        assertEquals("2026-12-06T16:30", saved.getProperty("creationTime"));
        assertEquals("2026-12-06T16:30", saved.getProperty("posts.1.creationTime"));
        assertEquals(eventTime, reopen().getThread(thread.getThreadID()).getEventTime());
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "America/New_York", "Asia/Tokyo"})
    void publicationUsesBeijingRegardlessOfSuppliedClockZone(String zone) throws IOException {
        ThreadService tested = new ThreadService(new User("tester"), new StorageService(directory),
                Clock.fixed(Instant.parse("2026-12-06T08:30:00Z"), ZoneId.of(zone)));
        DiscussionThread thread = tested.createThread("Title", "Main", ThreadType.FOUND,
                "Library", eventTime, image.toString(), Set.of(ItemTag.DAILY_ITEM));
        Post reply = tested.createPost(thread.getThreadID(), null, "Reply");
        assertEquals(publishedAt, thread.getCreationTime());
        assertEquals(publishedAt, thread.getMainPost().getCreationTime());
        assertEquals(publishedAt, reply.getCreationTime());
        DiscussionThread updated = tested.getThread(thread.getThreadID());
        assertEquals(thread.getCreationTime(), updated.getCreationTime());
        assertEquals(eventTime, updated.getEventTime());
    }

    @Test
    void defaultServiceUsesBeijingEvenWhenSystemDefaultIsElsewhere() throws IOException {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            ThreadService tested = new ThreadService(new User("tester"), new StorageService(directory));
            LocalDateTime before = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
            DiscussionThread thread = tested.createThread("Title", "Main", ThreadType.LOST,
                    "Library", eventTime, image.toString(), Set.of(ItemTag.DAILY_ITEM));
            Post reply = tested.createPost(thread.getThreadID(), null, "Reply");
            LocalDateTime after = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
            assertFalse(thread.getCreationTime().isBefore(before));
            assertFalse(thread.getCreationTime().isAfter(after));
            assertFalse(reply.getCreationTime().isBefore(before));
            assertFalse(reply.getCreationTime().isAfter(after));
            assertEquals(eventTime, thread.getEventTime());
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "eventTime, 2026-12-05T08:30:00Z",
            "creationTime, 2026-12-06T08:30:00Z",
            "posts.1.creationTime, 2026-12-06T08:30:00Z",
            "eventTime, 2026-12-05T16:30:00+08:00",
            "creationTime, 2026-12-06T16:30:00+08:00",
            "posts.1.creationTime, 2026-12-06T16:30:00+08:00",
            "eventTime, 2026-02-30T16:30:00"
    })
    void rejectsLegacyOrInvalidTimesWithoutChangingData(String key, String value) throws IOException {
        Path file = savedFile();
        Properties properties = read(file);
        properties.setProperty(key, value);
        write(file, properties);
        assertInvalidFileUnchanged(file);
    }

    @Test
    void modelsStillRejectNullCreationTime() throws IOException {
        DiscussionThread valid = create(ThreadType.LOST, "Library", eventTime, image.toString());
        assertThrows(IllegalArgumentException.class, () -> new Post(2, valid.getThreadID(),
                valid.getAuthorID(), valid.getMainPost().getPostID(), "Reply", null));
        assertThrows(IllegalArgumentException.class, () -> new DiscussionThread(
                valid.getThreadID(), valid.getAuthorID(), valid.getTitle(), null,
                valid.getMainPost().getPostID(), valid.getPosts(), valid.getThreadType(),
                valid.getLocation(), eventTime, valid.getImagePath(), Set.of(ItemTag.DAILY_ITEM)));
    }

    private Path savedFile() throws IOException {
        DiscussionThread thread = create(ThreadType.LOST, "Library", eventTime, image.toString());
        Path file = directory.resolve("threads/" + thread.getThreadID() + ".properties");
        Properties saved = read(file);
        assertEquals("Library", saved.getProperty("location"));
        assertEquals(eventTime.toString(), saved.getProperty("eventTime"));
        assertEquals(image.toAbsolutePath().toString(), saved.getProperty("imagePath"));
        return file;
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

    private void assertInvalidFileUnchanged(Path file) throws IOException {
        byte[] before = Files.readAllBytes(file);
        IOException exception = assertThrows(IOException.class, this::reopen);
        assertTrue(exception.getMessage().contains(file.toString()));
        assertArrayEquals(before, Files.readAllBytes(file));
    }
}
