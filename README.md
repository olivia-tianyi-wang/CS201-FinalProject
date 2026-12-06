# Lost and Found

A COMPSCI201 project by two students. This first implementation provides the
backend, LOST/FOUND classification and filtering, location, event time and image paths, and a small console demonstration. JavaFX screens and controllers come next.
The implementation follows `docs/backend-design-26.12.05.12.18.docx`.

The backend creates, lists and deletes whole threads, creates immutable plain-text
posts, supports replies to any earlier post in the same thread, and restores local
data after restart. It uses one administrator identified by NetID, without login.
Posts are displayed in ID/creation order rather than nested reply groups.

## Build and run on Windows

Install a JDK version 17 or newer with `java` available on PATH. The Maven Wrapper
downloads the project's Maven 3.9.11 on its first run; a separate Maven installation
is unnecessary. The first build also needs internet access to download build tools
and JUnit. Later builds reuse the local Maven cache.

Run these commands from the repository root in PowerShell:

```powershell
# Compile, run the tests, and build the JAR.
.\mvnw.cmd verify

# Run the automated demonstration using a sample NetID.
java -jar target/lost-and-found-0.1.0.jar demo123
```

The demo generates a tiny temporary PNG fixture (not a user image), creates a new temporary data directory, creates LOST and FOUND threads and two replies,
reloads the saved data, prints the posts, checks type filters, deletes its own threads, and confirms the
deletion after another reload. This is a scripted backend demonstration, not an
interactive application. Running the JAR without arguments prints its usage.

Other build commands:

```powershell
.\mvnw.cmd test          # Run backend tests without packaging.
.\mvnw.cmd clean verify  # Remove generated output, then rebuild and test.
```

On macOS/Linux, use `sh ./mvnw` instead of `.\mvnw.cmd`.

## What the directory changes mean

| Old location | New location | Purpose |
| --- | --- | --- |
| `src/lostfound/` | `src/main/java/lostfound/` | Application Java source; package names stay the same. |
| `resources/` | `src/main/resources/` | FXML, CSS and icons Maven will copy into the application. |
| No test directory | `src/test/java/lostfound/` | JUnit tests, separate from the shipped application. |
| No build configuration | `pom.xml` | Java version, test dependency and build/plugin configuration. |
| No shared Maven launcher | `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | Scripts/configuration for the same Maven version on both computers. |
| No generated output directory | `target/` | Compiled classes, test reports and the JAR; ignored by Git. |

`docs/` and `data/` remain at the repository root. Existing UI placeholders
remain under the Java package tree. `data/users/` is an unused placeholder; the
single-user MVP has no user database. `.gitkeep` files preserve empty directories
in Git and are excluded from packaged resources.

FXML files will be accessible as classpath resources, for example
`getClass().getResource("/fxml/main.fxml")`. Do not hard-code a developer's absolute
path to a resource.

`.gitignore` keeps Maven output, local IDE settings and runtime Properties files out
of Git. `.gitattributes` specifies consistent text line endings and treats Word
documents as binary files.

## Calling the backend from a future controller

```java
User administrator = new User("yourNetID");
StorageService storage = new StorageService(Path.of("data"));
ThreadService service = new ThreadService(administrator, storage);

// Frontend supplies a selected existing JPG/JPEG/PNG path and the event time.
String selectedImagePath = selectedFile.toPath().toString();
LocalDateTime eventTime = LocalDateTime.of(2026, 12, 5, 16, 30);
DiscussionThread thread = service.createThread(
        "Lost umbrella", "A blue umbrella is missing.", ThreadType.LOST,
        "Library Second Floor", eventTime, selectedImagePath, Set.of(ItemTag.DAILY_ITEM));
List<DiscussionThread> all = service.listThreads();
List<DiscussionThread> lost = service.listThreadsByType(ThreadType.LOST);
List<DiscussionThread> found = service.listThreadsByType(ThreadType.FOUND);
Post reply = service.createPost(thread.getThreadID(), null, "I found one near the library.");
service.createPost(thread.getThreadID(), reply.getPostID(), "Thank you!");
List<Post> posts = service.getPosts(thread.getThreadID());
```

Import `ThreadType` and `ItemTag` from `lostfound.enums`, and `Set` from `java.util`. Import the models from `lostfound.model`, services from `lostfound.service` and
`lostfound.storage`, and `LocalDateTime`/`Path`/`List` from the Java standard library. Use the actual
configured NetID; keep it the same when reopening an existing data directory.

`StorageService(Path.of("data"))` uses `data/threads/<threadID>.properties`.
Passing `null` as a new reply's parent means the main post; the saved reply stores
that main post's real ID. `IllegalArgumentException` reports invalid input or a
missing record. `IOException` reports failed storage or corrupted saved data.
Controllers should catch those errors and display a message.

Thread objects are immutable snapshots. After adding a reply, call `getThread` or
`getPosts` again to get the current state. Lists returned by the service are copies.
Read [the implementation guide](docs/backend-implementation.md) for the logic and
data structures.

## LOST / FOUND integration contract

`ThreadType` has exactly `LOST` (the author lost an item) and `FOUND` (the author
found an item). Each thread has one immutable type, accessible with
`getThreadType()`. Replies inherit the containing thread's classification; Post
has no type field. Adding replies preserves the type in the replacement snapshot.

```java
public DiscussionThread createThread(String title, String mainPostText,
                                     ThreadType threadType, String location, LocalDateTime eventTime,
                                     String imagePath, Set<ItemTag> tags) throws IOException
public List<DiscussionThread> listThreadsByType(ThreadType threadType)
```

Creation requires an explicit non-null type; old creation overloads were
removed. A null type for either method throws `IllegalArgumentException`.
All calls `listThreads()`; Lost/Found call `listThreadsByType` with the appropriate
enum. Results are new lists sorted by threadID ascending; no matches gives an
empty list. This is exact type filtering, not keyword search. Creation retains
existing text validation, I/O exceptions and numeric ID exhaustion behavior.

Each saved thread now requires `threadType=LOST` or `threadType=FOUND` in its
existing Properties file. Missing types and invalid names (including lowercase or
whitespace-padded names) fail loading with `IOException` identifying the file.
Loading stops without rewriting data. Existing files are not automatically classified.

If old files exist, the developers must first back them up, review each thread,
and agree on its classification and actual location, event time and image path,
then explicitly authorize adding the missing fields.
No migration is performed by this application or this change. The current local
`data` tree contained only placeholders when inspected.

## Required location, event time and original image path

Every LOST/FOUND thread now requires seven caller inputs: title, main text, type,
location, eventTime, imagePath and a nonempty set of predefined tags. Location is free-form, nonblank Unicode text.
Event time is supplied by the user and is distinct from system-generated creationTime.
All business times are Beijing local times. The frontend passes LocalDateTime directly;
user input is never converted to UTC or another timezone. Publication time uses a
Clock fixed to Asia/Shanghai, independent of the operating system default timezone.

The model exposes `getLocation()`, `getEventTime()` and `getImagePath()`.
Service creation converts relative image paths to normalized absolute paths,
accepts JPG/JPEG/PNG extensions case-insensitively, and requires a readable regular
file. Invalid inputs throw `IllegalArgumentException` before allocating IDs.
Only the original path string is saved: no image is copied, moved, renamed or deleted.
No data/images directory is created. Extension checks do not inspect image content.

Properties files require `location`, ISO-8601 `eventTime`, and absolute `imagePath`
in addition to all existing fields. Standard UTF-8 Properties readers/writers escape
and restore backslashes, spaces and Unicode. Loading does not check whether the image
still exists. A moved/deleted image leaves the original string and all thread/reply
data intact; the future frontend can display Image Unavailable. Thread deletion
removes the thread file only and leaves the original image untouched.

Files from the previous version lack these required fields and fail loading with
IOException; no values are invented and no migration is performed. Back up old data,
have both developers obtain the actual location, event time and image path for each
thread, then explicitly approve a migration. No real data was changed in this update.

## Beijing local business times

DiscussionThread.eventTime, DiscussionThread.creationTime and Post.creationTime all
use LocalDateTime. They contain no timezone, UTC offset or timestamp. For this DKU
application, every such value means Beijing Time. User-entered eventTime is stored
unchanged. ThreadService keeps Clock injection and uses LocalDateTime.now(clock),
after fixing the clock zone to Asia/Shanghai. Threads and replies therefore receive
Beijing publication times even if the system or injected clock uses another zone.

Storage writes LocalDateTime.toString() and reads LocalDateTime.parse(). For example,
`eventTime=2026-12-05T16:30` means Beijing 16:30; omitted zero seconds are normal.
Existing strings ending in Z or an offset are rejected as IOException without
rewriting files. Do not simply remove Z: that changes the meaning of old times.
No migration is performed; the inspected real data tree still contains placeholders.

## Required tags and two independent filters

ItemTag has exactly three values, with these frontend labels:

- ELECTRONICS: Electronics
- STUDENT_ID_CARD: Student ID Card
- DAILY_ITEM: Daily Item

Every new thread requires at least one manually selected tag. Multiple tags may
overlap; the backend does not infer tags from titles or descriptions. Tags belong
to the thread, not replies. Null/empty creation sets or sets containing null are
rejected with IllegalArgumentException. The model copies incoming tags and returns
a new HashSet from getTags(), preserving immutable snapshots after replies.

```java
public List<DiscussionThread> searchThreads(ThreadType threadType, Set<ItemTag> selectedTags)

service.searchThreads(null, Set.of()); // All types, no tag restriction
service.searchThreads(ThreadType.LOST, Set.of()); // Lost only
service.searchThreads(null, Set.of(ItemTag.ELECTRONICS)); // Electronics, either type
service.searchThreads(ThreadType.FOUND, Set.of(ItemTag.STUDENT_ID_CARD));
service.searchThreads(ThreadType.LOST, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
```

Only searchThreads accepts null type as All. Selected tags may be null or empty
for no restriction, but may not contain null. Multiple tags use AND (containsAll),
and the type and tag conditions also use AND. Each search starts from all threads,
returns a new list in ID order, and never stores filter state or changes records.
The frontend keeps both selections and sends both each time; clearing one condition
must preserve the other. listThreads and listThreadsByType remain available;
listThreadsByType(null) still rejects null. No keyword parameter or text search exists.

Storage writes tags in enum order, e.g. tags=ELECTRONICS,DAILY_ITEM, and restores a
HashSet using split and ItemTag.valueOf. Duplicate saved names are deduplicated;
subsequent saves write each once. Missing/empty tags, unknown names, wrong case,
whitespace-padded tokens and empty comma tokens fail with IOException without
rewriting records. Old files without tags need explicitly approved, manually chosen
tags; no automatic classification or migration is performed.

## Verification and current limits

Latest tags/filter update: clean production javac --release 17 and BackendDemo
succeeded. Direct Jupiter execution passed all 118 cases (0 failed, 0 skipped/aborted,
0 container errors), including the previous 89 regression cases. Maven verify still
fails before Maven starts; packaging remains unverified. The temporary runner retains
the sandbox-required temp-cleanup override. See the implementation guide and
`target/tags-tests.log` for details.


Earlier Beijing-time update: clean production javac --release 17 compilation and
BackendDemo succeeded. Direct Jupiter execution passed all 89 cases (0 failed,
0 skipped/aborted, 0 container errors). This includes the prior 76 regression cases,
unchanged event-time round trips, Beijing publication time with non-Beijing clock
and system zones, null times and safe rejection of legacy/invalid saved times.
The same restricted-environment temp-cleanup override remains in the temporary runner.
Maven Wrapper verify still fails before Maven starts; packaging remains unverified.


Earlier December 6 details update: production compilation targeting Java 17 and
BackendDemo succeeded. Direct Jupiter execution passed 76 test instances (0 failed,
0 skipped/aborted, 0 container errors), including the previous regression cases.
The runner disables temp-directory cleanup for this restricted environment.
Maven Wrapper verify still fails before Maven starts; Maven packaging is unverified.
See `docs/backend-implementation.md` for the exact current signatures and validation.

Earlier December 6 classification update: production compilation with JDK 25.0.3 targeting
Java 17 and the temporary-directory BackendDemo succeeded. A temporary runner using
cached JUnit libraries directly executed all 48 updated test instances successfully
(0 failed, 0 skipped/aborted, 0 container errors). Automatic test-directory cleanup
was disabled only in that runner because this restricted environment denies cleanup.
The Maven Wrapper still fails at startup with `Cannot index into a null array`;
Maven verify, Surefire reporting and packaging have not been verified for this update.
See the implementation guide for details and environment limitations.

On December 5, 2026, the backend passed 36 JUnit test cases on Windows with JDK 27,
compiled for Java 17. The packaged console JAR also completed the demo. The tests
use temporary directories and include Unicode/multiline round trips, reply
validation, equal timestamps, ID gaps, deletion, damaged files, collection
encapsulation, and simulated/real I/O failures.

One application instance owns a data directory. Deleted IDs can be reused after
restart, as specified in the design. Saving needs filesystem support for atomic
file replacement; unsupported or failed replacement reports `IOException`.
The JavaFX GUI, its dependencies and final GUI JAR launch still need implementation
and verification before course submission.

## Git after the directory move

The initial directory/document files were already staged when implementation began.
The move changes their working-tree paths without rewriting that staged snapshot.
Review the result, then stage additions and removals together:

```powershell
git status
git add -A
git diff --cached --stat
git commit -m "Implement Maven backend MVP"
```

A local copy of the original files and staged patch was saved outside this
repository at `../tmp/backend-implementation-baseline-20261205/` before changes.
