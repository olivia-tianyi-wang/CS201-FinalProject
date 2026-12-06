# Lost-and-Found Frontend and Backend Design

Revised working design, December 6, 2026

This document describes the current Java Swing frontend and its integration with the Lost-and-Found backend. The application is a local, single-administrator desktop program: Swing calls the service layer directly, and thread data is stored in local Properties files. There is no web server, remote API, login system, or database.

## 1. Implemented feature outline

- Start the application with an administrator NetID, load that administrator's saved threads, and show the thread browser.
- Create Lost or Found threads with a title, description, location, event date, image path, and one or more manually selected tags.
- Browse thread cards and filter by thread type and selected tags.
- Open a thread's description and view its reply history. Replies can target the original post or another reply.
- Create and persist threads and replies, and delete an entire thread through the backend service.
- Store event and publication times as Beijing local times. Keep selected images at their original paths rather than copying them into application storage.

The backend supports deletion and a full thread-details dialog is implemented, but the current thread-card details action opens a description-only dialog. The full details dialog is not currently connected to the main window, so thread deletion is not reachable through the current main-window flow.

## 2. Architecture and responsibilities

The Swing frontend calls `ThreadService` directly. `ThreadService` validates user input, coordinates immutable model snapshots, and delegates persistence to `StorageService`. Models do not depend on Swing.

| Class or package | Responsibility |
| --- | --- |
| `lostfound.Main` | Starts Swing on the event dispatch thread, applies the shared UI style, requests the administrator NetID, loads local data, and opens the main window. |
| `lostfound.ui.MainWindow` | Displays the banner, thread-type and tag filters, thread cards, and the New Thread action. |
| `lostfound.ui.CreateThreadDialog` | Collects all required fields for a new thread and calls `ThreadService.createThread`. |
| `lostfound.ui.ThreadCard` | Shows an image preview, Lost/Found badge, title, location, event date, tags, and details/reply actions. |
| `lostfound.ui.ReplyDialog` | Displays the description and chronological reply history; lets the user choose a reply target and post a response. |
| `lostfound.ui.ThreadDetailsDialog` | Implements a post tree, post details, replies, and thread deletion; currently not opened by `MainWindow`. |
| `lostfound.ui.TagPanel` and `EventDatePanel` | Provide multi-select tag checkboxes and a date-only selector using the Asia/Shanghai date. |
| `lostfound.ui.UiStyle` and `RoundedBorder` | Provide shared fonts, colors, buttons, borders, and window styling. |
| `lostfound.model` | Holds the `User`, `DiscussionThread`, and `Post` data objects. |
| `lostfound.enums` | Defines thread classification and the predefined item tags. |
| `lostfound.service.ThreadService` | Creates, lists, filters, replies to, and deletes threads; owns the in-memory thread index and ID allocation. |
| `lostfound.storage.StorageService` | Loads and saves one complete thread per local Properties file. |

## 3. Frontend flow

### Startup and thread browser

`Main.main` schedules initialization with `SwingUtilities.invokeLater`. The application asks for an administrator NetID, constructs `StorageService` with the `data` directory, loads saved threads through `ThreadService`, and then opens `MainWindow`. Canceling the NetID prompt exits startup. If loading fails or saved data belongs to a different NetID, startup displays an error instead of opening the browser.

The main window shows thread cards in a responsive one-to-three-column layout. Its type selector offers All, Lost, and Found. The tag panel uses checkboxes for Electronics, Student ID Card, and Daily Item; multiple boxes can be selected. Filters are applied together when the user presses Apply Filters. With no tag selected, tags do not restrict the results.

Each card previews the original image, if it can be read, and displays the thread type, title, location, event date, and tags. View Details currently opens a dialog containing the main description only. Reply opens the separate reply-history dialog.

### Creating a thread

New Thread opens a form for:

- Lost or Found type;
- title and description;
- free-form location;
- event date, selected as a Beijing calendar date;
- a JPG, JPEG, or PNG image chosen from the local filesystem;
- one or more predefined tags.

The form submits these values to `ThreadService.createThread`. On success, the browser refreshes and the dialog closes. A validation or storage error is shown in a dialog and the thread is not published to the in-memory list.

The date selector has no time-of-day control, so dates selected through this UI are submitted at the start of the selected day (`00:00`). The service API itself accepts a `LocalDateTime`.

### Replies and details

`ReplyDialog` displays replies in creation-time order, using post ID to break time ties. The initial target is the original thread post. Selecting Reply on an existing response changes the target to that response; Cancel resets the target to the original post. After a successful submission, the history refreshes and scrolls to the latest reply.

`ThreadDetailsDialog`, although currently not wired into the main window, presents thread metadata and a tree of posts. It supports replying to the selected post and confirming deletion of the entire thread. Deleting a thread does not delete its image file.

## 4. Models and validation

`ThreadType` defines `LOST` and `FOUND`. `ItemTag` defines `ELECTRONICS`, `STUDENT_ID_CARD`, and `DAILY_ITEM`. Tags belong to the thread, not to individual posts.

`DiscussionThread` is an immutable snapshot of the thread metadata and its posts. It stores the thread and author IDs, title, type, location, event time, original image path, tags, creation time, and posts indexed by post ID. It copies incoming and returned tag collections. Adding a post creates a replacement snapshot rather than mutating the existing thread.

`Post` stores its post ID, thread ID, author ID, optional parent post ID, text, and creation time. A thread has exactly one root/main post. Replies must reference an earlier post in the same thread, and posts are returned in post-ID order.

The service and models reject missing or blank required text, missing types or event times, empty/null-containing tag sets, invalid IDs, and invalid reply references. Creating a thread also requires an existing, readable regular image file with a JPG, JPEG, or PNG extension. The extension is checked, but the image contents are not validated during creation. A previously saved image file may later be moved or removed; that does not prevent its thread or replies from loading.

## 5. Service behavior and filtering

`ThreadService` provides the operations used by the UI and backend:

- `createThread(...)` validates all required values, assigns IDs, creates the main post, saves the complete thread, and then publishes it in memory.
- `listThreads()` and `listThreadsByType(...)` return new lists in ascending thread-ID order.
- `searchThreads(type, selectedTags)` filters across all threads. A null type means all types; null or empty selected tags mean no tag restriction. When multiple tags are selected, a thread must contain all selected tags. Type and tag conditions are combined with AND.
- `getThread(...)` and `getPosts(...)` retrieve a thread and its posts.
- `createPost(...)` creates a reply to the selected post; a null parent means the main post. It saves the replacement snapshot before replacing the in-memory snapshot.
- `deleteThread(...)` removes the saved thread file before removing the in-memory entry.

Threads and replies receive IDs based on the largest IDs loaded at startup, rather than the number of records. Gaps are preserved during a run; after restart, IDs belonging only to deleted records may be reused because they are no longer present in storage. The service uses a clock fixed to `Asia/Shanghai`; event, thread-creation, and post-creation times use `LocalDateTime`.

## 6. Persistence design

`StorageService(Path.of("data"))` stores records under `data/threads`. Each thread is saved as `<threadID>.properties` in UTF-8. The record includes thread metadata, tags, the main post ID, and each post's IDs, author, parent reference, content, and creation time. Tags are written in enum order.

Saving writes a temporary file and atomically replaces the target file. Loading ignores non-Properties files such as `.gitkeep` and temporary files, validates the saved values and post relationships, and returns threads in ID order. Missing or malformed required fields produce an `IOException`; damaged data is not silently replaced.

Only the normalized absolute path to the original image is stored. The application does not copy, move, or delete image files. Saved data is tied to the administrator NetID entered at startup; use the same NetID to reopen it.

The current format requires type, location, event time, image path, and tags. Earlier saved records without these fields are rejected; there is no automatic classification, defaulting, or migration. Back up old records and explicitly supply verified values before migrating them outside the application.

## 7. Verification and current limits

The repository includes JUnit tests for thread-service operations, thread details and Beijing-time behavior, tags and filtering, and Properties-file persistence. The current UI is a Swing desktop frontend rather than a web frontend.

Current integration limits:

- The full `ThreadDetailsDialog` is not connected to the main window; the visible details action shows only the main description, and deletion is therefore not exposed through the current browser flow.
- Images remain dependent on their original local filesystem paths.
- The application has one configured administrator and local-file persistence; it does not provide authentication, multiple user accounts, or synchronized/shared storage.
- The frontend tag checkboxes allow multiple selections, and the backend requires a thread to match every selected tag.
- The date-only creation form cannot enter a time of day, although the backend model and API support `LocalDateTime`.
