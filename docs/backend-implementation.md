# Reading the backend implementation

The input design is `backend-design-26.12.05.12.18.docx`. The Word documents were
preserved. This guide describes the code and a few small implementation choices;
LOST/FOUND classification, type filtering, location, event time and original image paths were added on December 6. Other optional features in the design have not been added.

## Suggested reading order

1. `model/User.java` and `model/Post.java`: private final fields, constructor checks,
   and getters. `final` means a field reference is assigned once. Since posts expose
   no setters, their content and identities stay unchanged.
2. `model/DiscussionThread.java`: a private ID map, reference checks, and a sorted
   copy for display. The main post refers to the same Post object held in the map.
3. `service/ThreadService.java`: the public operations controllers will call.
   Read `createThread`, `createPost` and `deleteThread` first.
4. `storage/StorageService.java`: conversion between models and Properties, loading,
   temporary-file saving and deletion.
5. `demo/BackendDemo.java`: a complete create/reply/reload/delete/reload workflow.
6. The four test classes under `src/test/java`: examples of valid inputs, rejected
   references and failure handling.

All production paths above are relative to `src/main/java/lostfound/`. Each public
class has its own file. Code uses four-space indentation, explicit types, ordinary
loops, short methods and comments that explain the purpose of non-obvious steps.
Core field/getter spellings retain `ID` to match the design.

## Data structures and Java tools

- `HashMap<Long, DiscussionThread>` locates a thread by ID; each thread has a
  `HashMap<Long, Post>` for reply lookup. Lookup is normally constant time, O(1).
- `ArrayList` holds the copied records for display. The copy is sorted by ID;
  ordering takes O(n log n), rather than relying on HashMap iteration order.
- `HashSet<Long>` is used while loading to detect duplicate IDs. It stores unique
  values rather than key/value pairs. Its `add` method returns false for a duplicate.
- `List` and `Set` are existing Java interfaces, not custom project interfaces.
  `Comparator.comparingLong(Post::getPostID)` means "compare posts by their numeric
  post ID". The `::` expression names the getter used for comparison.
- `Clock` is the standard Java source of time. Normal construction uses the system
  clock with its zone fixed to Asia/Shanghai; tests supply fixed clocks so equal
  Beijing LocalDateTime values can be reproduced.
- Try-with-resources closes files even if reading/writing fails. Properties handles
  escaping instead of manually splitting lines, preserving Unicode and newlines.

## Why replies use a new thread snapshot

The design requires saving a candidate before publishing the added post. The code
implements this by making DiscussionThread immutable. `withPost` returns a new
candidate containing the same existing immutable posts plus the new reply.
`ThreadService` saves the candidate and then replaces its map entry. A controller
holding the earlier thread still has that earlier snapshot, so it should retrieve
the current thread/posts again after a successful operation.

No live collection is changed before saving. If `saveThread` throws, the service
still holds the original snapshot. Similarly, deletion removes the file before
removing the map entry. Each thread occupies one file, so deleting it includes all
its posts without a multi-file operation.

The shared model constructor validates a thread's contained records. Loading and
newly constructed candidates therefore use the same main-post and reply-reference
rules. The service adds application checks such as matching the configured NetID
and locating the selected reply target.

## Tests and the first build

Run `.\mvnw.cmd verify` from the repository root. The updated source defines 118 cases, counting
parameterized input variations separately. Reports are in `target/surefire-reports/`.
Tests use temporary directories, including the tests that deliberately damage a
file. The test-only FailingStorage subclass makes save/delete throw IOException
without adding a production interface or special testing switch.

The first build passed all 36 cases. The Maven/JDK 27 combination printed warnings
about reflection and deprecated operations inside Maven's dependencies; those
warnings did not fail compilation or tests. The project compiles with `release 17`
and uses no JavaFX dependency yet. Actual runtime execution on a JDK 17 machine and
the future GUI packaging remain to be checked.

Do not treat deliberately generated test failures as real development bugs in the
course report. Record actual defects and their fixes as they occur.

## LOST / FOUND model and API update (December 6, 2026)

This section supersedes earlier optional request/offer proposals for classification.
There is no REQUEST/OFFER enum, expiry, status, user management or keyword search.

New enum: `lostfound.enums.ThreadType { LOST, FOUND }`.
`DiscussionThread` adds `private final ThreadType threadType` and
`public ThreadType getThreadType()`.
Its current constructor is:

```java
public DiscussionThread(long threadID, String authorID, String title,
                        LocalDateTime creationTime, long mainPostID, List<Post> posts,
                        ThreadType threadType, String location, LocalDateTime eventTime,
                        String imagePath, Set<ItemTag> tags)
```

The constructor rejects null type with `IllegalArgumentException`. There is no
setter or default type. `withPost(Post)` passes the existing type into the new
snapshot. `Post` and `User` are unchanged.

The service's creation signature is now:

```java
public DiscussionThread createThread(String title, String mainPostText,
                                     ThreadType threadType, String location, LocalDateTime eventTime,
                                     String imagePath, Set<ItemTag> tags) throws IOException
public List<DiscussionThread> listThreadsByType(ThreadType threadType)
```

Both reject null type with `IllegalArgumentException`; creation checks type before
allocating IDs. Existing blank-text checks and save-before-publish semantics remain.
Creation may also throw `IOException` for storage failure or `IllegalStateException`
for exhausted IDs. Filtering is in-memory and performs no I/O.
`listThreads()` remains the All query. Controllers select LOST or FOUND explicitly,
catch errors on creation, then retrieve a fresh snapshot/list after successful changes.
No JavaFX code was added.

Filtering traverses the existing HashMap, adds matching snapshots to a new ArrayList,
and sorts matches by threadID. For n total threads and k matches, time is
O(n + k log k) and additional space is O(k). No index or third-party dependency was added.

Storage adds a required `threadType` key using enum `name()` and parses it using
`ThreadType.valueOf`. The same temporary-file and atomic replacement mechanism is
retained. Missing or invalid values become `IOException` with the file path;
loading never silently defaults, skips, migrates or overwrites records.
Before migrating old data, back it up and have both developers classify every thread
and approve the changes. No real data migration was performed.

### Verification for this update

On December 6, JDK 25.0.3 compiled the production sources with `--release 17` and
ran BackendDemo in a new temporary directory. LOST/FOUND creation, filtered retrieval,
reply preservation, reload and deletion completed successfully.

`mvnw.cmd verify` still fails before Maven starts (`Cannot index into a null array`,
wrapper line 92). Maven packaging and Surefire results are therefore unverified.
Using cached JUnit 5.13.4 / platform 1.13.4 libraries and a temporary direct
Jupiter engine runner, all 48 test instances passed, with 0 failures, 0 aborted/skipped
and 0 container errors. This is a JUnit engine result, not a Maven verify result.
The restricted environment caused AccessDeniedException during JAR filesystem
closure and JUnit temporary-directory cleanup. The compiler emitted class files;
the successful test run disabled automatic temp-directory cleanup in the temporary
runner only. No test-source configuration or project dependency was changed for it.

Tests include both types, mixed-type order, independent result lists, null rejection,
reply/reload type preservation, deletion, exact saved enum values, missing/invalid
type fields with unchanged file bytes, and all previous regression cases.

## Location, event time and original image path (current contract)

DiscussionThread adds three private final fields:

```java
private final String location;
private final LocalDateTime eventTime;
private final String imagePath;
public String getLocation()
public LocalDateTime getEventTime()
public String getImagePath()
```

The full constructor and createThread signatures above include the new mandatory
parameters. No old creation overload remains. Models validate nonblank location,
non-null eventTime, and a nonblank syntactically valid absolute image file path with
JPG/JPEG/PNG extension. They do not check filesystem existence or readability.
This keeps storage loading and withPost valid after an image disappears.
All metadata, including threadType, is passed through withPost unchanged.
Post and User are unchanged.

ThreadService validates all caller input before allocating IDs, using the existing
requireText helper plus requireImagePath(String). The latter converts relative paths
with Path.toAbsolutePath().normalize(), checks extensions using Locale.ROOT, and
uses Files.isRegularFile/isReadable. Invalid paths, unsupported extensions, missing
files and unreadable/non-regular files produce IllegalArgumentException. Storage
failures still produce IOException; numeric exhaustion still uses IllegalStateException.
No file content inspection or image management is performed by the service.

The seven user inputs are title, mainPostText, threadType, location, eventTime,
imagePath and tags. The service supplies threadID, postID, authorID and creationTime.
No ordering relation between eventTime and creationTime is enforced. The frontend
passes the entered Beijing LocalDateTime directly without timezone conversion:

```java
LocalDateTime eventTime = LocalDateTime.of(2026, 12, 5, 16, 30);
DiscussionThread thread = service.createThread(title, description, ThreadType.LOST,
        location, eventTime, selectedFile.toPath().toString(), Set.of(ItemTag.DAILY_ITEM));
```

The original source file stays in its original location. Properties includes:

```properties
threadType=LOST
location=Library Second Floor
eventTime=2026-12-05T16:30
imagePath=C:/Users/hp/Desktop/umbrella.jpg
```

All other metadata and post groups remain. UTF-8 Properties.store/load handles
Unicode, spaces and Windows backslashes; do not manually split or unescape lines.
Storage parses eventTime as LocalDateTime and reuses model validation. Missing/blank fields,
invalid paths or times become IOException identifying the saved file. No loading-time
file-existence check is made. Deleted or moved original images do not prevent loading,
replying, listing, filtering or deleting a thread; the saved path remains unchanged.
A future controller can check availability and show a placeholder. No placeholder UI
or image availability method was added. Thread deletion never touches image files.

Old files missing any new mandatory field are incompatible. There is no automatic
migration or guessed metadata. Back up records and get the real values from their
owners; both developers should agree on and authorize migration before editing them.
The inspected real data directories contain placeholders only and were not modified.

### Earlier location/image verification

Production compilation with JDK 25.0.3 and --release 17 succeeded; BackendDemo in a
new temporary data directory verified types, metadata, replies, reload and deletion
while retaining its generated temporary PNG. No real user images were used.

The normal mvnw.cmd verify attempt still failed before Maven started. Direct cached
JUnit Jupiter execution ran 76 cases: 76 passed, 0 failed, 0 skipped/aborted and
0 container errors. The first run exposed question-mark filenames introduced by
PowerShell's pipe encoding while preparing fixtures; the fixtures were corrected
to real Unicode strings and the full suite rerun successfully. This was a test-fixture
preparation issue, not a user-data migration.

The temporary runner retains the prior cleanup-mode override (NEVER), since this
sandbox denies JUnit cleanup. JAR-backed javac emitted classes and exit 0 but also
reported an AccessDeniedException while closing JAR files; independent production
compilation without that JUnit classpath was clean. Maven/Surefire packaging and
actual JDK 17 execution remain unverified. Results: target/details-tests.log.

The new ThreadDetailsTest uses temporary generated images and covers both types,
Unicode metadata, distinct times, mandatory validation, supported case-insensitive
extensions, relative paths, no image copies or modifications, original-image retention
after deletion, moved/deleted images, reply references and missing/invalid stored fields.
No location/date search, image content validation, multi-image support or GUI was added.

## Beijing LocalDateTime update (latest time contract)

All business time fields now use java.time.LocalDateTime:
DiscussionThread.eventTime, DiscussionThread.creationTime and Post.creationTime.
The current DiscussionThread constructor and createThread signatures above use
LocalDateTime. The affected model accessors and Post constructor are:

```java
public LocalDateTime getEventTime()       // DiscussionThread
public LocalDateTime getCreationTime()    // DiscussionThread and Post
public Post(long postID, long threadID, String authorID, Long parentPostID,
            String postContent, LocalDateTime creationTime)
```

Every value is understood as Beijing local time by application convention. No zone
or offset is stored. User eventTime is required and passed through unchanged; there
is no atZone/toInstant call on user input. Creation time remains a separate required
field, assigned automatically to the thread, main post and subsequent replies.

ThreadService defines BEIJING_ZONE = ZoneId.of("Asia/Shanghai"). The default
constructor uses Clock.system(BEIJING_ZONE); the injected constructor stores
clock.withZone(BEIJING_ZONE). Creation uses LocalDateTime.now(clock). Clock-based
testing remains available, and an incorrect OS default or supplied clock zone cannot
change the Beijing publication-time convention. Instant remains only in test Clock
fixtures because Clock.fixed requires it; no model or business API uses Instant.

Storage still uses the existing UTF-8 Properties and atomic replacement mechanism.
It serializes each LocalDateTime with toString() and parses it with LocalDateTime.parse():

```properties
eventTime=2026-12-05T16:30
creationTime=2026-12-06T16:30
posts.1.creationTime=2026-12-06T16:30
```

Standard formatting can omit zero seconds; values remain identical on reload.
Missing/null time validation remains. Invalid dates and old strings containing Z or
offsets fail loading as IOException identifying the file, without changing it.
No stripping suffixes, guessing times or migration is performed. Old Instant-based
files are incompatible and would require explicitly authorized migration that
preserves their original meaning. The real data directories contain placeholders only.

Frontend input is simply:

```java
DiscussionThread thread = service.createThread("Blue Umbrella", "A blue umbrella is missing.",
        ThreadType.LOST, "Library Second Floor", LocalDateTime.of(2026, 12, 5, 16, 30),
        selectedFile.toPath().toString(), Set.of(ItemTag.DAILY_ITEM));
```

No timezone selector or frontend/backend timezone conversion is needed.
Classification, location, original-image-path rules, reply relations and ID ordering
are unchanged. No third-party dependency, GUI or new feature was introduced.

### Earlier Beijing-time verification

JDK 25.0.3 compiled production sources cleanly with --release 17; the updated
BackendDemo completed in a fresh temporary directory. Direct cached Jupiter engine
execution ran 89 cases: 89 passed, 0 failed, 0 skipped/aborted, 0 container errors.
The prior 76 cases remain, updated only where time types or expectations changed.
New tests cover exact 16:30 persistence without offset, Beijing creation times for
threads/main posts/replies with UTC, New York and Tokyo fixed clocks, a non-Beijing
system default with the normal constructor, null model times, and invalid/legacy
strings for all persisted time fields. Global default timezone is restored in finally.

Maven Wrapper verify still fails before Maven starts with the known null-array
error; Maven packaging and Surefire are unverified. As before, the temporary runner
disables JUnit temp-directory cleanup due to sandbox restrictions, and JAR-backed
javac reports AccessDeniedException on JAR closure despite emitting classes and exit 0.
Clean production compilation does not have that issue. Logs: target/beijing-tests.log
and target/beijing-compile.log. No real data or original user images were changed.

## Required ItemTag and independent filters (latest contract)

New enum lostfound.enums.ItemTag contains exactly ELECTRONICS, STUDENT_ID_CARD
and DAILY_ITEM. Frontend display labels are Electronics, Student ID Card, Daily Item.
There is no automatic category detection, custom tag, keyword parameter or text search.
No SearchService, query class, search index or dependency was introduced.

DiscussionThread adds private final Set<ItemTag> tags, copied into a HashSet in the
constructor, and public Set<ItemTag> getTags(), which returns a new HashSet. Creation
requires a non-null, nonempty set with no null elements. withPost passes tags into
the new snapshot, whose constructor copies them again. Post and User are unchanged.
The complete current signatures are:

```java
public DiscussionThread(long threadID, String authorID, String title,
                        LocalDateTime creationTime, long mainPostID, List<Post> posts,
                        ThreadType threadType, String location, LocalDateTime eventTime,
                        String imagePath, Set<ItemTag> tags)
public DiscussionThread createThread(String title, String mainPostText,
                                     ThreadType threadType, String location,
                                     LocalDateTime eventTime, String imagePath,
                                     Set<ItemTag> tags) throws IOException
public Set<ItemTag> getTags()
public List<DiscussionThread> searchThreads(ThreadType threadType, Set<ItemTag> selectedTags)
```

Creation rejects null/empty/null-containing tags with IllegalArgumentException before
allocating IDs. Existing required fields, image validation, Beijing LocalDateTime,
Clock injection, errors and save-before-publish behavior remain unchanged.

searchThreads is stateless and starts from threadMap.values() on every call:
1. Validate selectedTags has no null element. Null/empty selectedTags means no restriction.
2. Loop over all threads. Null threadType means either type; otherwise require equality.
3. Require thread.getTags().containsAll(selectedTags), unless selectedTags is null.
4. Add threads satisfying both conditions to a fresh ArrayList, then sort by threadID.

The frontend retains both independent filter selections and sends them together.
Removing one restriction must not clear the other. The backend stores no selections.
listThreads() still returns all, and listThreadsByType(null) still throws
IllegalArgumentException. Search with no matches returns an empty list.

Example frontend calls (imports ItemTag/ThreadType from lostfound.enums and Set/HashSet
from java.util):

```java
Set<ItemTag> tags = new HashSet<>();
tags.add(ItemTag.ELECTRONICS);
tags.add(ItemTag.DAILY_ITEM);
DiscussionThread thread = service.createThread("iPad", "A silver iPad with a black case.",
        ThreadType.LOST, "Library", LocalDateTime.of(2026, 12, 5, 16, 30), imagePath, tags);
service.searchThreads(null, Set.of()); // All
service.searchThreads(ThreadType.LOST, Set.of()); // Lost
service.searchThreads(null, Set.of(ItemTag.ELECTRONICS)); // Either type, electronics
service.searchThreads(ThreadType.LOST, Set.of(ItemTag.ELECTRONICS));
service.searchThreads(ThreadType.FOUND, Set.of(ItemTag.STUDENT_ID_CARD));
service.searchThreads(null, Set.of(ItemTag.ELECTRONICS, ItemTag.DAILY_ITEM));
```

For n threads, t selected tags and k results, expected time is O(n*t + n + k log k)
using HashSet membership and sorting. There are at most three tags, so this simplifies
to O(n + k log k). Additional space is O(k + 1) with the fixed tag universe; no
persistent search index or cache is created. Getter copies contain at most three tags.

The same Properties file adds tags=ELECTRONICS,DAILY_ITEM. Saving walks ItemTag.values()
for stable enum order. Loading splits with a negative limit to retain empty tokens,
parses exact names with valueOf, and collects them into HashSet. Duplicates collapse;
empty/unknown tokens are rejected. Missing/invalid tags become IOException with the
file path and do not rewrite data. Original image paths and Beijing times are unchanged.
Old records lacking tags or using former unsupported names need developer-approved
manual selection; no guesses or migration are performed. Real data still has only
placeholders and was untouched.

### Latest tags/filter verification

Clean production compilation using JDK 25.0.3 --release 17 and BackendDemo completed
successfully in temporary data. Direct cached Jupiter execution ran 118 cases:
118 passed, 0 failed, 0 skipped/aborted, 0 container errors. The prior 89 cases are
retained with explicit test tag selections. ThreadTagsTest adds required-set checks,
defensive copies, replies/restart/deletion, stable deduplicated persistence, missing
and invalid saved tags, 14 explicit independent/combined-filter scenarios, clearing
filters, result-list isolation and validation on empty storage.

Maven Wrapper verify still fails before Maven starts (null array index). Maven build,
Surefire and packaging remain unverified. As in prior runs, JAR-backed javac emits
classes and exit 0 but reports AccessDeniedException on JAR closure; clean production
compilation is unaffected. The temporary Jupiter runner disables automatic temp
cleanup for this restricted environment. Logs: target/tags-tests.log and
 target/tags-compile.log. No production dependency or test-source cleanup policy changed.
