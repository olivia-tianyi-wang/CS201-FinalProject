# Lost-and-Found Backend Design v1.2.0

Release implementation, December 8, 2026

This is a complete description of the v1.2.0 backend. The short v1.1.0 document is a historical reference; its saved completion state, reward editing and version-specific storage behavior no longer apply. The interface is described in [frontend-v1.2.0.md](frontend-v1.2.0.md).

## 1. Working feature outline

- Sign in with a NetID and display name. A new NetID creates a user; an existing NetID can update its display name. New users default to admin, with no additional permissions.
- Create LOST or FOUND threads with a title, description and at least one predefined tag. LOST locations may be empty; FOUND locations are required.
- Choose a reward when creating a LOST thread. The choice cannot be edited after creation. FOUND threads cannot offer rewards.
- Copy optional attachments into a folder belonging to the thread. Preserve the original source files.
- Reply to the main post or an earlier reply in the same thread. Save each author's name as it appeared when the post was published.
- Let any signed-in user delete or mark any thread completed. Both operations immediately remove the thread, its posts and its copied attachments.
- Save users and existing threads locally and reload them when signing in.

There is no expiration, overdue state, timed deletion, completed-thread archive, completion credit or completion timestamp. The frontend's OPEN label means that the thread still exists; it is not a stored status.

Login is a course-project identity selection without a password. The app uses one local data root and assumes a single running application instance. It does not provide network sharing or concurrent access coordination.

## 2. Classes and responsibilities

Production code is under `src/main/java/lostfound/`:

| Package/class | Responsibility |
| --- | --- |
| `model.Post` | Immutable post content, author, parent ID and publication time. |
| `model.DiscussionThread` | Read-only thread snapshot containing metadata and all posts. |
| `model.User` | Persistent NetID, display name and admin flag. |
| `service.ThreadService` | Current-user operations, IDs, filtering, replies and deletion. |
| `service.UserService` | Sign-in, registration, name updates and user lookup. |
| `storage.StorageService` | Properties files, attachment copies and physical deletion. |
| `enums.ThreadType`, `enums.ItemTag` | Thread classification and predefined categories. |
| `Main`, `ui` | Swing startup and interaction with the services. |
| `demo.BackendDemo` | Console demonstration using temporary data. |

The UI calls services. Models have no Swing dependencies, and storage does not build UI components. `DiscussionThread` avoids confusion with Java's `Thread` class.

Models validate user input and the relationships inside a snapshot. Services coordinate saving and publishing that snapshot. Storage trusts app-generated records rather than implementing corruption detection, migration or recovery.

## 3. Models

### Post

`Post` contains `postID`, `threadID`, `authorID`, `authorName`, `parentPostID`, `postContent` and `creationTime`.

The main post has a null parent and holds the thread's description. A reply stores its parent's numeric ID. `Long` permits a null parent; the required IDs use primitive `long`. Post content must be nonblank, and its supplied spaces and line breaks are preserved.

`authorName` is a publication snapshot. Changing a user's display name does not rename earlier posts. `getAuthorName()` falls back to the saved NetID when a snapshot is absent; this is a display fallback, not a data-recovery workflow.

### DiscussionThread

The snapshot contains `threadID`, `authorID`, `title`, `threadType`, `location`, `attachmentPaths`, `rewardOffered`, `tags`, `creationTime`, `postMap` and `mainPost`.

The title is required. At least one tag must be selected. Location whitespace is stripped; an empty LOST location is valid, while FOUND needs a nonblank location. A reward can be true only for LOST.

The main post belongs to the thread creator and shares its creation time. Every reply belongs to the same thread and references an existing smaller post ID. Following parent IDs therefore leads back to the main post without forming a cycle.

The model retains basic constructor checks for IDs, required values, duplicate posts and relative attachment paths. These protect the model's structure even though the application does not support edited or damaged saved records.

Fields are private and final. Collection getters return copies. `withPost(Post)` constructs a replacement snapshot while preserving metadata, including the original reward choice. There is no reward-changing method or completion state.

### User

A new user stores a lowercase NetID and a trimmed, nonblank name. Allowed NetID characters are letters, digits, underscores and hyphens. Different NetIDs may share the same display name.

The two-argument constructor defaults `admin` to true. Loading an existing user or changing its name preserves its saved flag. The flag currently grants no extra actions, and the frontend has no admin editor.

### Data structures and time

`HashMap` indexes threads, posts and users by ID, giving average O(1) lookup. `HashSet` keeps tags unique. `ArrayList` holds attachment order and copied display results. Services sort thread results by thread ID; the model sorts posts by post ID. Sorting takes O(n log n).

`ThreadService` obtains time from a `Clock`, always using `Asia/Shanghai` with whole-second precision. A fixed clock makes tests repeatable. Publication times use `LocalDateTime`; there are no deadline calculations.

## 4. Service methods

### ThreadService

Construct with a registered current user and storage. Overloads accept a shared `UserService` and/or a test clock. The service reloads existing threads and starts separate thread/post counters one above the largest stored IDs, or at 1 when no records exist. Deleted IDs can be reused after restart; permanent ID history is not maintained.

| Method | Behavior |
| --- | --- |
| `createThread(title, mainPostText, type, location, attachments, tags)` | Creates a thread without a reward. |
| `createThread(..., boolean rewardOffered)` | Fixes the reward choice at creation. |
| `listThreads()` | Returns all existing threads in increasing ID order. |
| `listThreadsByType(type)` | Returns matching types in ID order. |
| `searchThreads(type, selectedTags)` | Matches the type and every selected tag. Null type means all; null/empty tags impose no tag restriction. |
| `getThread(threadID)`, `getPosts(threadID)` | Returns an existing snapshot or its posts. Missing threads produce `IllegalArgumentException`. |
| `createPost(threadID, parentPostID, text)` | Null parent targets the main post; otherwise replies to the specified post. |
| `deleteThread(threadID)` | Removes files first, then removes the map entry. |
| `completeThread(threadID)` | Calls the same deletion operation. Returns no saved completion record. |
| `getCurrentUser()`, `now()`, `resolveAttachment(path)` | Supplies the current identity, Beijing time and a resolved attachment path. |

Creation generates the thread and main post together. Attachment names use a sequence and the original lowercased extension, such as `threads/1/attachment-001.png`. Equal original filenames receive different assigned names.

For creation and replies, storage must succeed before counters and the in-memory map change. A reply uses the current user's NetID and name. Models perform the nonblank-content and parent-relationship checks; the service does not duplicate them.

### UserService

`signIn(netID, name)` registers a new identity, returns an unchanged saved identity without writing, or saves a replacement user with a changed display name. NetID matching ignores capitalization. Changing capitalization in the name is a valid name update, unlike v1.0.0's name-matching login.

`createUser(netID, username)` rejects duplicate NetIDs. `getUser(netID)` reports an unknown identity. `listUsers()` returns a copied list sorted by NetID. Successful saves precede map changes; failed saves leave the previous map unchanged.

The frontend supplies non-null text fields and dependencies. Defensive null guards for these internal call paths have been removed; validation of typed names and NetID characters remains in `User`.

### StorageService

`loadUsers()` and `loadThreads()` read local files. Missing directories are normal on first launch and yield empty lists. User Properties files and thread directories are read without a guaranteed order; services prepare display order later.

`saveUser()` and `saveThread()` write complete records. `createThread()` makes a folder, copies attachments and saves metadata. On an `IOException`, it attempts to remove the new folder; a cleanup failure is attached to the original exception with `addSuppressed`.

`deleteThread()` removes copied files, metadata and the folder. It creates no archive or hidden deletion folder. `resolveAttachment()` resolves the app-generated relative reference beneath the data root.

## 5. Local persistence and assumptions

The app uses UTF-8 Java Properties files:

```text
data/
  users/
    student1.properties
  threads/
    1/
      thread.properties
      attachment-001.png
      attachment-002.pdf
```

User keys are `netID`, `username` and `isAdmin`.

Thread keys are `threadID`, `authorID`, `title`, `threadType`, `location`, `rewardOffered`, `tags`, `creationTime`, `mainPostID` and `attachmentCount`. `attachments.0`, `attachments.1`, etc. store relative paths. Tags are stored as enum constant names in declaration order.

Each `posts.<postID>.` group stores `postID`, `threadID`, `authorID`, `authorName`, `parentPostID`, `postContent` and `creationTime`. The main post's parent is saved as an empty string. Times use `LocalDateTime.toString()`.

There is no schema-version marker, expiration field, status field or completion metadata in newly written records. Metadata is converted with `Properties.store/load`; Java handles escaping and multiline text. Reading post-ID keys discovers each post once, regardless of property order.

The release assumes that users and developers do not submit corrupted files, edit the data folder or recover deleted records. Storage therefore has no required-key helper, saved-ID/folder agreement check, strict saved-boolean check, negative attachment-count check or saved-path validation. Standard parsing and model construction remain; they are not a repair mechanism. Historical status fields are ignored, and there is no migration that applies old completion semantics.

Normal file errors still matter. Metadata is written to a temporary sibling file, closed and atomically moved over the target. An unsupported atomic move or a read/write/delete failure is reported as `IOException`. During deletion, attachments are removed before metadata so an attachment failure retains the record. This is not full rollback: files removed before an error are not restored.

Attachments may be images or general documents. Moving the whole data root preserves the relative references. Runtime users, metadata, copied attachments and Maven output are excluded from Git; only empty-directory placeholders are tracked.

## 6. Essential checks

The release verification has **55 passing cases** with no failures, errors or skips on the development machine: 21 thread-service, 6 tag, 16 user-service, 7 storage and 5 Swing checks. Four Swing checks require a display; the component-only tag check does not. Parameterized inputs count as separate cases.

Coverage includes sign-in/name updates, user-input rejection, shared users, copied attachments, moving the data root, immutable snapshots, nested replies, publication-name snapshots, fixed rewards, type/tag filtering, deletion on completion, restart behavior and simulated file failures. Tests that altered saved records or attempted historical recovery were removed to match the stated assumptions.

From the project root in PowerShell:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-1.2.0.jar
```

For the backend-only profile:

```powershell
.\mvnw.cmd -Pbackend clean verify
java -jar target/lost-and-found-1.2.0.jar
```

The backend profile runs 50 cases and packages `BackendDemo`. Its demo uses temporary data and demonstrates creation, copied attachments, replies, reload and deletion on completion. Run the default clean build again to restore the Swing entry point. In Bash, replace `.\mvnw.cmd` with `sh ./mvnw`.

The source targets Java 17. Verification uses the installed JDK 27 with compiler release 17; a separate JDK 17 runtime check has not been performed.

## 7. Revision notes and remaining scope

Compared with v1.1.0, v1.2.0 removes expiration remnants, the `ThreadStatus` enum, saved completion details, reward editing, version-specific storage checks and redundant service validation. Mark Completed now physically deletes the thread. Tag selection and card labels use `ItemTag.values()` and `getDisplayName()`, including `STATIONARY("Stationary")`.

The UI remains the simplified Swing interface. There is no password system, saved completion history, reward payment, thread-content editing or attachment editing after creation. File work runs on the Swing event thread, so large files may delay the interface. Background I/O and stronger file-recovery behavior would require separate future work.
