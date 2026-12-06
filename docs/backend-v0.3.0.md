# Lost-and-Found Backend Design v0.3.0

Revised working design, December 6, 2026

This document follows the seven-section structure of `backend-design-26.12.05.12.18.docx`, updated for the implemented v0.3.0 backend. The application is a local desktop program. Swing calls ordinary Java services, which manage users, thread snapshots and local files. The separate [frontend document](frontend-v0.3.0.md) describes the screens and their service calls.

## 1. Working feature outline

- Create and browse LOST and FOUND threads with a title, plain-text description, location and at least one predefined tag. Event dates have been removed.
- Create plain-text replies targeting the main post or any earlier post in the same thread. Without a selected target, reply to the main post. Posts remain unchanged after creation.
- Give every thread its own folder. Attachments are optional, may contain multiple files, and are copied into that folder. Saved attachment references are relative to the data root.
- Store users by unique NetID, with a display username and an admin boolean. Usernames may repeat. New users default to normal users. The configured starter user is `demo123`, named `Test Admin`, with admin privileges explicitly set to true.
- Default expiration to one calendar month after creation. The creator can choose a different future time or never expires. Passing the expiration time displays an overdue label; it does not delete or block the thread.
- Let the creator complete either thread type and record the registered user who completed it and the time of completion. The completing user may be the creator. Completion cannot be reversed.
- Let the creator specify whether a LOST thread offers a reward. The value defaults to false; payment amounts and processing are outside this version.
- Save locally and restore users, threads, attachments and replies after restart. Delete a whole thread and its copied attachments through the service.

There are no passwords, authentication, user deletion, network services or shared storage. Admin and normal users have the same behavior in this version. Creator ownership governs thread changes for both roles.

## 2. Classes and responsibilities

Swing calls `ThreadService`; it does not modify models or write record files directly. `UserService` manages registered users, while `StorageService` handles file operations. Models have no Swing dependencies. Concrete classes are sufficient; no custom interfaces or additional architecture layers are required.

- **Post:** holds one text post, its author and its reply reference.
- **DiscussionThread:** holds thread metadata, attachment references, expiration, reward information, completion information and its posts.
- **User:** holds a NetID, display username and admin flag.
- **ThreadService:** validates and coordinates thread creation, browsing, replies, creator changes and deletion for the current registered user.
- **UserService:** loads and creates users, looks up users and initializes the explicitly configured Test Admin when its record is absent.
- **StorageService:** loads and saves user files and thread metadata, copies attachments and deletes thread folders.
- **ThreadType, ItemTag and ThreadStatus:** define the supported classification, tags and states.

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
- `location: String`: non-null, nonblank free-form location.
- `attachmentPaths: List<String>`: zero or more unique relative file references, such as `threads/1/attachment-001.png`. Each must name a file directly inside this thread's folder.
- `tags: Set<ItemTag>`: at least one tag, with no null elements. The supported values are `ELECTRONICS`, `STUDENT_ID_CARD` and `DAILY_ITEM`.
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

- `netID: String`: unique identity and user-file name. Accept letters, digits, underscores and hyphens; this also prevents a supplied NetID from becoming a directory path.
- `username: String`: non-null, nonblank display name; duplicates are allowed.
- `admin: boolean`: exposed by `isAdmin()` and saved under the property key `isAdmin`. The two-argument user constructor and `createUser` default it to false.

The starter record is `demo123`, `Test Admin`, true. Loading an existing user never assumes or upgrades admin privileges. If a `demo123` record already exists, its saved name and flag are retained. New NetIDs that differ only by letter case from an existing NetID are rejected to avoid filename collisions on Windows.

### Data structures and time

`HashMap` associates an ID with its record, giving average O(1) lookup. `HashSet` holds unique tags and helps detect duplicate saved IDs. `ArrayList` holds attachment references and copied display results. To display posts, copy the map's values and sort by increasing `postID`; threads are similarly sorted by `threadID`. Sorting takes O(n log n). A second permanent chronology list is unnecessary.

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

- `UserService(StorageService storage) throws IOException`: load users and initialize the explicit starter user if absent.
- `User createUser(String netID, String username) throws IOException`: reject a duplicate NetID, save a normal user, then publish it in the user map.
- `User getUser(String netID)`: retrieve a registered user or reject an unknown ID.
- `List<User> listUsers()`: return a copy sorted by NetID.

There is no password, delete-user method, username-editing method or admin-assignment UI. The backend can create users, but the current frontend starts as Test Admin and has no registration screen.

### StorageService

Construct with a `Path` for the data root. The application supplies `Path.of("data")`. Relative roots remain relative; record references never depend on converting them with `toAbsolutePath()`.

- `List<User> loadUsers() throws IOException`: read users from the `users` folder.
- `void saveUser(User user) throws IOException`: write one complete user file.
- `List<DiscussionThread> loadThreads() throws IOException`: reconstruct complete threads from numeric thread folders.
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
        demo123.properties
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

Thread properties are `formatVersion=0.3.0`, `threadID`, `authorID`, `title`, `threadType`, `location`, `tags`, `creationTime`, `mainPostID`, `expirationTime`, `rewardOffered`, `status`, `completedBy`, `completionTime` and `attachmentCount`. Attachment entries use `attachments.0`, `attachments.1` and so on. Tags are saved in enum order.

Post groups use `posts.<postID>.` followed by `postID`, `threadID`, `authorID`, `parentPostID`, `postContent` and `creationTime`. An empty parent represents the main post. Optional expiration and completion fields use empty values. Numbers use decimal text, booleans use `true` or `false`, and times use `LocalDateTime.toString()`.

Partial example:

```properties
formatVersion=0.3.0
threadID=1
authorID=demo123
expirationTime=2027-01-06T16:30
rewardOffered=false
status=OPEN
completedBy=
completionTime=
attachmentCount=1
attachments.0=threads/1/attachment-001.png
posts.2.postID=2
posts.2.threadID=1
posts.2.authorID=demo123
posts.2.parentPostID=1
posts.2.postContent=I found it near the library.
posts.2.creationTime=2026-12-06T17:00
```

The complete file also contains the title, classification, location, tags, creation time, main-post ID and all fields of the main post. Use `Properties.store/load` with UTF-8 writers/readers rather than manually splitting lines; Properties handles escaping and multiline text.

On load, check required fields and types, IDs, the matching folder or user filename, main-post integrity, registered authors and completers, reply references, completion state and relative attachment paths. A missing copied attachment does not prevent loading text or creating replies; the UI handles an unavailable preview or open action. Invalid records produce an error instead of a silent reset.

For saving metadata or a user, write a temporary file beside the target, close it and atomically replace the target. If replacement fails, report `IOException` and retain the old record. Initial thread creation removes its new folder if copying or metadata saving fails.

Deletion first renames the thread folder atomically to an ignored `.deleted-...` folder, then removes its contents. A failed rename keeps the thread live. If cleanup encounters a locked file after the rename, logical deletion has succeeded and an ignored cleanup folder may remain; the thread is not reloaded. Original uploaded files are never deleted.

v0.3.0 starts with fresh data. Earlier flat `threads/<threadID>.properties` records are rejected rather than migrated or given invented users, expiration values or attachment copies. Concurrent application instances and general backup/recovery systems remain outside this version.

## 6. Essential checks

The current test suite has 84 passing cases on the development machine: 82 backend cases and two Swing integration checks. Tests use temporary data rather than personal runtime records.

- Create a thread without attachments: its folder and main post exist, and expiration is one calendar month after creation.
- Copy several attachments with matching original names: assigned names differ, contents survive removal of the originals, and thread deletion removes only the copies.
- Move the data root: users, thread states, replies and attachment contents still load.
- Add users: NetIDs are unique, display names can repeat, normal users remain non-admin and the explicit Test Admin retains its saved privileges.
- Reply as another registered user: authors and same-thread reply links survive restart; foreign-thread targets are rejected.
- Reach expiration: status displays overdue, replies still work, and creator extension or never expires restores an open label.
- Complete LOST or FOUND: the recorded user and time survive restart, and further completion or reopening is rejected. Admin status gives no creator override.
- Offer or edit a reward: LOST accepts it and FOUND rejects it.
- Save Chinese and multiline text: contents and references remain unchanged.
- Submit invalid input or load damaged records: errors are reported without creating invalid records or overwriting saved files.
- Simulate a failed save or deletion: the service retains the earlier live state. Failed initial creation removes copied attachments and the new folder.

Run from the project root:

```powershell
.\mvnw.cmd clean verify
java -cp target/lost-and-found-0.3.0.jar lostfound.demo.BackendDemo
```

The project compiles for Java 17. Desktop Swing checks require a display and are skipped in a headless environment. Actual execution on a Java 17 installation has not been separately verified. Keep notes of actual bugs and fixes for the course report; simulated storage failures are test scenarios, not development defects.

## 7. Optional ideas and revision notes

### Ideas to consider later

- Registration, current-user selection and username editing in the frontend. Different users should have a different data available to edit and view. There should be differences between admins and non-admins.
- Different admin permissions, passwords or user deletion when requirements justify them.
- Payment amounts, reward details or payment processing. For simplicity, users pay by contacting each other instead of paying through the platform. Consider what loopholes there are when money is involved.
- Adding or removing attachments, posts and threads after creation, with a specified update policy. (Possible examples: the "paid" property cannot be changed from yes to no after a LOST thread is completed; a post cannot be edited if there are replies to it.)
- Persisted ID counters if deleted IDs must never be reused.

### What changed in this revision

Retained the model/service/storage division, immutable posts and thread snapshots, core ID names, flat backend post order and existing type/tag filtering. Added persistent users, creator ownership, multiple copied attachments, relative references, expiration and overdue display, permanent completion and optional LOST rewards. Removed event-date data, absolute original-image references and numeric ID exhaustion checks. Thread folders replace the flat one-file layout so each thread owns its metadata and attachment copies.

The seven main sections follow the December 5 reference. Tables are expressed as editable field and method lists, and the frontend is documented separately. The older design documents remain historical references.
