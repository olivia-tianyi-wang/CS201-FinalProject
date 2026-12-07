# Lost-and-Found Backend Design v1.0.0

Implemented design, December 7, 2026

This document keeps the seven-section layout of the previous backend document and describes the implemented v1.0.0 backend. The application is a local desktop program. Swing calls ordinary Java services, which manage users, thread snapshots and local files. The separate [frontend document](frontend-v1.0.0.md) describes the screens and their service calls.

## 1. Working feature outline

- Create and browse LOST and FOUND threads with a title, plain-text description and at least one predefined tag. A LOST location may be blank; a FOUND location is required. There is no event-date field.
- Create plain-text replies targeting the main post or any earlier post in the same thread. Without a selected target, reply to the main post. Posts remain unchanged after creation.
- Give every thread its own folder. Attachments are optional, may contain multiple files, and are copied into that folder. Saved attachment references are relative to the data root.
- Log in with a name and NetID on every launch. A first login creates the user; later logins must match the saved name. NetIDs ignore capitalization, names are case-sensitive, and surrounding login whitespace is removed. Names must not be blank and may repeat across different NetIDs. New users default to admin; no starter account is created automatically.
- Default expiration to one calendar month after creation. The creator can choose a different future time or never expires. Passing the expiration time displays an overdue label; it does not delete or block the thread.
- Let the creator complete either thread type and record the registered user who completed it and the time of completion. The completing user may be the creator. Completion cannot be reversed.
- Let the creator specify whether a LOST thread offers a reward. The value defaults to false; payment amounts and processing are outside this version.
- Save locally and restore users, threads, attachments and replies after restart. Delete a whole thread and its copied attachments through the service.

Login is an identity check with no password. Anyone who knows a saved name and NetID can use that identity. There is no user deletion, network service or shared multi-instance storage. Admin and non-admin users have the same behavior; creator ownership governs changes for both. Logout closes the application. Submitted operations are already saved, and unsubmitted form contents are discarded.

## 2. Classes and responsibilities

Swing calls `UserService` for login and `ThreadService` for thread operations; it does not modify models or write record files directly. `UserService` manages registered users, while `StorageService` handles file operations. Models have no Swing dependencies. Concrete classes are sufficient; no custom interfaces or additional architecture layers are required.

- **Post:** holds one text post, its author and its reply reference.
- **DiscussionThread:** holds thread metadata, attachment references, expiration, reward information, completion information and its posts.
- **User:** holds a NetID, display username and admin flag.
- **ThreadService:** validates and coordinates thread creation, browsing, replies, creator changes and deletion for the current registered user.
- **UserService:** loads users, validates login, creates first-time users and looks up registered identities.
- **StorageService:** loads and saves user files and thread metadata, copies attachments and deletes thread folders.
- **ThreadType, ItemTag and ThreadStatus:** define classification, tags and states. `ItemTag` also owns each tag's display name, shared by the UI.

Production Java files are under `src/main/java/lostfound/`, grouped into `model`, `enums`, `service`, `storage`, `ui` and `demo`. Keep the name `DiscussionThread` to avoid confusion with Java's `Thread`. Existing core names such as `threadID`, `postID` and `netID` are retained.

## 3. Models

Use private fields and getters. Constructors validate the record itself; services check registered-user references, current-user ownership and time-sensitive rules. Expose no setters for IDs or post content. Return copies of collections. Services save replacement thread snapshots before publishing them in memory.

### Post

- `postID: long`: positive ID, unique across currently stored posts.
- `threadID: long`: ID of its containing thread.
- `authorID: String`: the registered author's NetID. Replies may have different authors from the thread creator.
- `parentPostID: Long`: null only for the main post; every reply holds the ID of its target.
- `postContent: String`: non-null, nonblank plain text; preserve supplied whitespace and line breaks.
- `creationTime: LocalDateTime`: Beijing local publication time supplied by the service.

`long` stores a required numeric ID. `Long` permits a null parent and is also used for collection keys because Java collections hold objects. A post stores its parent's ID; it needs no child collection.

### DiscussionThread

- `threadID: long`: positive ID, unique across currently stored threads.
- `authorID: String`: the creator's NetID.
- `title: String`: non-null, nonblank thread title.
- `threadType: ThreadType`: `LOST` or `FOUND`.
- `location: String`: non-null free-form location, with surrounding whitespace stripped. It may be empty for LOST; FOUND requires nonblank text.
- `attachmentPaths: List<String>`: zero or more unique relative file references, such as `threads/1/attachment-001.png`. Each must name a file directly inside this thread's folder.
- `tags: Set<ItemTag>`: at least one tag, with no null elements. `ELECTRONICS`, `STUDENT_ID_CARD` and `DAILY_ITEM` display as Electronics, Student ID Card and Daily Item. `ItemTag.getDisplayName()` and `toString()` provide the labels; `name()` supplies the stable saved constant.
- `creationTime: LocalDateTime`: created together with the main post.
- `expirationTime: LocalDateTime`: optional expiration; null means never expires.
- `rewardOffered: boolean`: defaults to false; may be true only for LOST threads.
- `status: ThreadStatus`: persisted as `OPEN` or `COMPLETED`.
- `completedBy: String`: optional NetID of the user credited with completion.
- `completionTime: LocalDateTime`: optional completion time.
- `postMap: HashMap<Long, Post>`: private lookup of all posts by ID.
- `mainPost: Post`: the main post, held as the same object already present in `postMap`.

`getDirectory()` computes `threads/<threadID>` as a relative directory. It is not an absolute machine-specific location. There is no event-date field or single original-image-path field.

The main post must belong to the creator and share the thread's creation time. Every reply must belong to this thread and reference an existing post with a smaller post ID. Other registered users may author replies.

`getStatus(now)` calculates `OVERDUE` when an open thread's non-null expiration has been reached. It returns `COMPLETED` for completed threads regardless of expiration. `OVERDUE` is a display state derived from time, so it is not saved as a permanent status. Extending an overdue thread into the future, or removing its expiration, makes its calculated state `OPEN` again.

An open thread has no completion details. A completed thread requires both a completing user and a completion time on or after creation. The service also rejects future completion times. Creator changes to expiration or reward are unavailable after completion. Replies and creator deletion remain available.

### User

- `netID: String`: unique identity and user-file name. Accept letters, digits, underscores and hyphens. The model stores it in lowercase using `Locale.ROOT`, so case variants identify the same user and use the same filename. Login strips surrounding whitespace before validation.
- `username: String`: non-null, nonblank display name, stored with surrounding whitespace stripped; duplicates are allowed. Login compares it with `String.equals`, preserving case sensitivity.
- `admin: boolean`: exposed by `isAdmin()` and saved under the property key `isAdmin`. The two-argument constructor and new-user registration default it to true. Loading a record uses its saved flag, which currently gives no extra permissions.

A fresh data root has no users. For example, login with `STUDENT1` and ` Alice ` stores `student1` and `Alice`. Later login with `student1` and `Alice` returns the saved user without rewriting it; `student1` and `alice` is rejected. `createUser` rejects an existing normalized NetID. `getUser` ignores NetID capitalization but does not strip surrounding spaces; login performs that trimming.

### Data structures and time

`HashMap` associates an ID with its record, giving average O(1) lookup. `HashSet` holds unique tags and validates duplicate attachment references inside a thread. `ArrayList` holds attachment references and copied display results. To display posts, copy the map's values and sort by increasing `postID`; threads are similarly sorted by `threadID`. `UserService.listUsers()` sorts by NetID. Storage loading does not sort records, because the services first put them into maps and prepare sorted display results later. Sorting takes O(n log n). A second permanent chronology list is unnecessary.

All service-generated times use `Asia/Shanghai`, with whole-second precision. `LocalDateTime` stores the Beijing calendar date and time without an offset. `Clock` supplies the current time; tests can substitute a fixed clock. One month means `creationTime.plusMonths(1)`, including Java's calendar adjustment at the end of a month.

## 4. Service methods

Methods use IDs to locate records and return model objects for retrieval or replacement operations. `List` and `Set` are Java's existing collection interfaces. Returned collections are copies.

### ThreadService

Construct with the current `User`, shared `UserService` and `StorageService`. A constructor accepting a `Clock` is available for tests. Convenience constructors can load their own `UserService`; share the instance when adding users during the same session. The service looks up the current user in the registry and loads all threads, rather than restricting storage to one administrator's records.

Core creation signatures are:

```java
DiscussionThread createThread(String title, String mainPostText,
        ThreadType threadType, String location, List<Path> attachments,
        Set<ItemTag> tags) throws IOException

DiscussionThread createThread(String title, String mainPostText,
        ThreadType threadType, String location, List<Path> attachments,
        Set<ItemTag> tags, boolean rewardOffered) throws IOException

DiscussionThread createThread(String title, String mainPostText,
        ThreadType threadType, String location, List<Path> attachments,
        Set<ItemTag> tags, LocalDateTime expirationTime,
        boolean rewardOffered) throws IOException
```

The first two forms compute expiration from the creation time plus one month; the first also defaults reward to false. In the third, null expiration explicitly means never expires. An attachment list must be supplied but may be empty. Input paths identify files to copy; these source paths are not saved in thread metadata.

Other operations:

- `List<DiscussionThread> listThreads()`: return all threads in increasing ID order.
- `List<DiscussionThread> listThreadsByType(ThreadType type)`: return matching threads; reject null type.
- `List<DiscussionThread> searchThreads(ThreadType type, Set<ItemTag> selectedTags)`: null type means all types; null or empty tags mean no tag restriction. With several selected tags, a thread must contain all of them. Type and tag conditions apply together.
- `DiscussionThread getThread(long threadID)`: retrieve an existing thread.
- `List<Post> getPosts(long threadID)`: return its posts in increasing ID order, including the main post.
- `Post createPost(long threadID, Long parentPostID, String postContent) throws IOException`: use the main post when the target is null; otherwise require an earlier same-thread target. Author the reply as the current user and save the new snapshot.
- `DiscussionThread updateExpiration(long threadID, LocalDateTime expirationTime) throws IOException`: creator only, for an uncompleted thread; require a future time or null for never expires.
- `DiscussionThread updateRewardOffered(long threadID, boolean offered) throws IOException`: creator only, for an uncompleted thread; a FOUND thread cannot offer a reward.
- `DiscussionThread completeThread(long threadID, String completedBy, LocalDateTime completionTime) throws IOException`: creator only; credit a registered user and a time between creation and now. Save `COMPLETED` permanently.
- `void deleteThread(long threadID) throws IOException`: creator only; delete the stored thread folder before removing the in-memory record.
- `ThreadStatus getStatus(long threadID)`: calculate status using the service clock.
- `boolean isCreator(long threadID)`: let the UI decide whether to enable creator controls. Services still enforce ownership.
- `User getCurrentUser()`, `User getUser(String netID)` and `List<User> listUsers()`: supply user identities for display and completion selection.
- `LocalDateTime now()`: supply the current Beijing time.
- `Path resolveAttachment(String relativePath)`: resolve a stored reference for reading or opening an attachment.

Use `IllegalArgumentException` for invalid input or missing records, `IllegalStateException` when trying to edit or complete an already completed thread, and `IOException` for storage failures or invalid saved data. No custom exceptions are needed.

Keep separate increasing thread and post counters. Initialize each at startup to one above the largest corresponding stored ID, or 1 when none exist. Increase counters after successful creation and persistence; do not use collection size as an ID. Deleted IDs may be reused after restart when no surviving record holds them. Checks for exhausting the numeric ID range have been removed.

For replies, expiration changes, reward changes and completion, build a candidate snapshot, save it, then replace the map entry. A failed save leaves the earlier live snapshot unchanged. Example: p1 is the main post; p2 and p3 reply to p1; p4 replies to p2. Display p1, p2, p3, p4 in ID order.

### UserService

- `UserService(StorageService storage) throws IOException`: load saved users into a map without creating a starter account.
- `User login(String netID, String username) throws IOException`: validate and normalize inputs. Create a first-time user or require the exact saved name for a returning user. A name mismatch leaves the record unchanged.
- `User createUser(String netID, String username) throws IOException`: reject an existing normalized NetID, save a new admin user, then publish it in the map.
- `User getUser(String netID)`: retrieve a registered user regardless of NetID capitalization or reject an unknown ID.
- `List<User> listUsers()`: return a copy sorted by NetID.

There is no password, delete-user method, username-editing method or admin-assignment UI. Login and first-time registration share the same frontend window. `Main` waits for login, then constructs `ThreadService` with that registered user and the shared `UserService`. No current-user session is saved to disk.

### StorageService

Construct with a `Path` for the data root. The application supplies `Path.of("data")`. Relative roots remain relative; record references never depend on converting them with `toAbsolutePath()`.

- `List<User> loadUsers() throws IOException`: read users from `users`, with no guaranteed result order.
- `void saveUser(User user) throws IOException`: write one complete user file.
- `List<DiscussionThread> loadThreads() throws IOException`: reconstruct complete threads from numeric folders, with no guaranteed result order.
- `void createThread(DiscussionThread thread, List<Path> sources) throws IOException`: create the folder, copy each attachment to its assigned path and save metadata. Roll back the new folder if copying or saving fails.
- `void saveThread(DiscussionThread thread) throws IOException`: write one complete metadata file, including all posts.
- `void deleteThread(long threadID) throws IOException`: remove the thread folder and its copied attachments.
- `Path resolveAttachment(String relativePath)`: resolve a valid relative reference beneath the data root.

A separate `savePost` is unnecessary: saving a thread saves its complete state. Source attachments are copied without changing the originals. Attachment contents and types are not restricted to images.

## 5. Local persistence

Use UTF-8 Java Properties files and keep runtime data out of Git:

```text
data/
    users/
        student1.properties
    threads/
        1/
            thread.properties
            attachment-001.png
            attachment-002.pdf
        2/
            thread.properties
```

Every thread gets a folder, including threads without attachments. Assigned attachment names use a sequence number and the source file's lowercased extension, if present. Equal original filenames do not collide. Only references such as `threads/1/attachment-001.png` are saved. Moving the whole data root preserves these references and the user records. Copying only metadata does not carry its attachments.

User properties are `netID`, `username` and `isAdmin`.

Thread properties are `formatVersion=1.0.0`, `threadID`, `authorID`, `title`, `threadType`, `location`, `tags`, `creationTime`, `mainPostID`, `expirationTime`, `rewardOffered`, `status`, `completedBy`, `completionTime` and `attachmentCount`. Attachment entries use `attachments.0`, `attachments.1` and so on. Tags are saved in enum order.

Post groups use `posts.<postID>.` followed by `postID`, `threadID`, `authorID`, `parentPostID`, `postContent` and `creationTime`. An empty parent represents the main post. Optional expiration and completion fields use empty values. Numbers use decimal text, booleans use `true` or `false`, and times use `LocalDateTime.toString()`.

Partial example:

```properties
formatVersion=1.0.0
threadID=1
authorID=student1
expirationTime=2027-01-06T16:30
rewardOffered=false
status=OPEN
completedBy=
completionTime=
attachmentCount=1
attachments.0=threads/1/attachment-001.png
posts.2.postID=2
posts.2.threadID=1
posts.2.authorID=student1
posts.2.parentPostID=1
posts.2.postContent=I found it near the library.
posts.2.creationTime=2026-12-06T17:00
```

The complete file also contains the title, classification, location, tags, creation time, main-post ID and all fields of the main post. Use `Properties.store/load` with UTF-8 writers/readers rather than manually splitting lines; Properties handles escaping and multiline text.

On load, storage checks required fields, format version, parseable values, strict boolean values and nonnegative attachment counts. Model constructors validate IDs, main-post integrity, reply references, completion state and relative attachment paths. `ThreadService` checks registered authors and completers. Storage no longer checks filename/record-ID agreement or scans for duplicate IDs across separate thread folders; the running service assigns IDs to its own records. A missing copied attachment does not prevent loading text or creating replies; the UI handles an unavailable preview or open action. Invalid records produce an error instead of a silent reset.

For saving metadata or a user, write a temporary file beside the target, close it and atomically replace the target. If replacement fails, report `IOException` and retain the old record. Initial thread creation removes its new folder if copying or metadata saving fails.

Deletion directly removes the files in the thread folder, then the empty folder. The layout contains no nested attachment folders, so a `DirectoryStream` and a loop are sufficient; no recursive traversal or UUID rename is needed. If deletion fails, `IOException` reaches the caller and the service retains its in-memory entry. Already deleted files are not restored, so a partial deletion can affect a later restart. Original uploaded files are never deleted.

v1.0.0 starts with fresh data and has no migration. Numeric thread folders must contain valid v1.0.0 metadata. Nonrecord files and nonnumeric folders are ignored, including old flat files; a record folder declaring another format version is rejected. Concurrent application instances and general backup/recovery systems remain outside this version.

### Reading the storage code

`Properties` is Java's existing string-to-string key/value container. `toProperties` converts model values to strings, and `readThread` reconstructs the objects. `required` distinguishes a missing key from an intentionally empty optional value. `optionalTime` and `parseOptionalTime` convert between null and the saved empty string.

Posts are read in one pass over the property names. For a key such as `posts.12.postID`, remove only `postID` to get the shared prefix `posts.12.`; use that prefix to read the remaining fields and construct one `Post`. There is no temporary post-ID list or separate discovery pass. Property iteration order is irrelevant because the model indexes posts by ID and sorts a copied list for display.

`try-with-resources` closes file readers, writers and directory streams, including when an exception occurs. Thread creation copies attachments and saves metadata before the service exposes the thread. If it fails, storage attempts to remove the new folder. If that cleanup also fails, `addSuppressed` attaches the cleanup error to the original exception so the original cause is retained.

The remaining guards handle basic programming mistakes or invalid files: a null root, wrong format version, missing fields, malformed values and invalid attachment references. Numeric ID exhaustion checks, duplicate-ID scans across folders and deletion staging have been removed. Temporary-file saving and failed-creation cleanup remain because an ordinary file failure can otherwise damage records.

## 6. Essential checks

The latest verified Maven suite contains **92 passing cases** on the development machine: 88 backend cases and four Swing integration checks, with no failures, errors or skips. The backend classes contribute 22 thread-service, two tag-filter, 19 user-service and 45 storage cases. Parameterized tests count each supplied input as a separate case. Tests use temporary data rather than personal runtime records.

- First login creates an admin user; reopening the service loads that identity without adding a starter account.
- NetID case variants and trimmed names identify the same saved user; a changed name, differently capitalized name or blank name is rejected without rewriting the file.
- Different NetIDs may share a display name. Failed user saves do not publish a registration.
- A blank LOST location survives reload; blank FOUND locations are rejected. Title, post content and at least one tag remain required.
- Copied attachments retain their contents after original files are removed; matching original names get distinct assigned names. Deletion removes the copies.
- Moving the data root preserves user identities, replies, states and attachment references.
- Replies by another user preserve their authors and targets. Missing or foreign-thread targets are rejected.
- Expiration produces an overdue label, allows replies, and can be extended or removed by the creator.
- Completion preserves the credited user and time. Further completion or creator editing is rejected; replies and creator deletion remain available.
- LOST accepts a reward boolean; FOUND rejects it. Admin privileges do not override creator ownership.
- Chinese and multiline text survives storage. Malformed or missing saved fields report errors without rewriting records.
- Simulated save failures preserve earlier in-memory snapshots; failed initial creation cleans up the new folder. A simulated deletion failure preserves the in-memory entry, which does not imply that real partial file deletions can be restored.

Run from the project root:

```powershell
.\mvnw.cmd clean verify
java -cp target/lost-and-found-1.0.0.jar lostfound.demo.BackendDemo
```

The default `backend` Maven profile compiles backend sources and runs backend tests;
the packaged JAR launches `BackendDemo`. Frontend source, its launcher, tests and icons
are excluded from GitHub. With those local files present, use
`.\mvnw.cmd -Pswing clean verify` to build the complete Swing app and its tests.
Use `clean` when switching profiles so old classes are removed.
Release verification passed all 88 backend tests in an exported Git snapshot,
and all 92 tests in the local Swing build. The backend JAR contains no frontend classes.

The optional console demo explicitly creates its test user in a fresh temporary data root; it does not seed the application's normal data directory. It demonstrates create, reply, expiration/reward changes, completion, reload and deletion.

The project compiles for Java 17. Three Swing tests require a display and skip when headless; the component-only tag test does not need a window. The development checks were performed with a display. Actual execution on a Java 17 installation has not been separately verified. Standard file-chooser operation and opening attachments in external applications are not covered by the automated tests.

## 7. Optional ideas and revision notes

### Ideas to consider later

- Passwords, user deletion, name changes or different admin permissions if requirements justify them.
- Keyword or status filtering and attachment editing after creation.
- Reward details or payment amounts; this version only records whether a reward is offered.
- Persisted ID counters if deleted IDs must never be reused after restart.
- Background file operations for large attachments, or stronger deletion recovery when needed.

### What changed in this revision

Added first-time registration and returning-user login, case-insensitive NetIDs, case-sensitive trimmed names and admin defaults for new users. Added frontend logout and allowed blank LOST locations. Tag labels now belong to `ItemTag`, and thread details use a smaller scrollable metadata area.

Kept the existing model/service/storage division, immutable records, creator ownership, attachment layout, reply relationships, expiration, completion and reward behavior. Storage now performs unsorted loading, reads posts in one pass and deletes folders directly. Saved property keys and attachment naming stay the same; the format marker and application version are 1.0.0.

This document and the separate frontend document retain the previous seven-section layouts. Earlier version documents remain historical references.
