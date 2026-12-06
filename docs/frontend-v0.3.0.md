# Lost-and-Found Frontend v0.3.0

Working design and implementation notes, December 6, 2026

The frontend is a Java Swing desktop interface built on the December 6 version. It keeps the existing browser, cards, creation form and reply dialog, with changes needed for the new backend. The authoritative model, storage and permission rules are in [backend-v0.3.0.md](backend-v0.3.0.md).

## 1. Startup and current user

`lostfound.Main` starts on Swing's event dispatch thread, applies `UiStyle`, constructs `StorageService(Path.of("data"))`, loads `UserService` and opens `MainWindow` as the registered `demo123` user. That user's initial display name is Test Admin and its initial admin flag is true. Startup uses the saved user record when one already exists.

The old administrator-NetID prompt is removed. There is no login, password, registration screen or user-switching screen in this version. User creation exists in the backend for later integration. The browser shows the current user's name and NetID; the interface does not grant extra actions because the user is an admin.

A startup storage or data-validation error displays a message instead of opening the browser. Old-format records are not migrated by the UI.

## 2. Thread browser

`MainWindow` keeps the banner, New Thread action, responsive one-to-three-column card layout and Apply Filters button.

- The type selector offers All, Lost and Found.
- The tag panel provides Electronics, Student ID Card and Daily Item checkboxes. Multiple tags may be selected.
- Applying filters calls `searchThreads(type, selectedTags)`. All maps to null type; no selected tags means no tag restriction. A thread must match the selected type and contain every selected tag.

`ThreadCard` displays the first readable image among a thread's copied attachments, its type badge, title, location, status, expiration, tags and reward label when applicable. Non-image attachments are still accessible from details. A thread without a readable image shows a placeholder.

The event date is removed. Status is shown as OPEN, OVERDUE or COMPLETED. Never expires is displayed when no expiration is set. The browser refreshes after successful relevant actions and once per minute so an open window can update overdue labels. Its refresh timer stops when the window is disposed.

View Details now opens `ThreadDetailsDialog`, replacing the former description-only action. Reply continues to open `ReplyDialog`. Completed and overdue threads remain visible under the existing filters.

## 3. Creating a thread

`CreateThreadDialog` collects:

- Lost or Found type;
- title and plain-text description;
- free-form location;
- expiration choice: One month from creation, Never expires, or Custom expiration;
- a Beijing date and time when Custom expiration is selected;
- optional attachments;
- one or more predefined tags;
- whether a reward is offered, for LOST only.

Choose Attachments opens a standard `JFileChooser` with multiple selection. Repeated selections add files to the pending list without duplicating the same selected path. Clear Attachments empties the list. The form displays the selected count; it does not copy files before submission. General files are allowed, including images and documents.

Selecting FOUND clears and disables the reward checkbox. Selecting LOST enables it. The default expiration is calculated by the backend from the actual creation time, rather than when the form was opened. Never expires submits null; a custom choice submits the selected time.

Submission calls `ThreadService.createThread`. The backend validates the input, copies files and saves the thread. Success refreshes the browser and closes the form. An error leaves the form open and displays the message; a failed creation is not added to the browser.

## 4. Thread details and creator actions

`ThreadDetailsDialog` shows metadata, an attachment list, a tree of posts, the selected post's contents and a reply input. Metadata includes the creator's display name and NetID, type, location, Beijing publication time, status, expiration, tags, reward information for LOST, and completion details when present.

The post tree provides a visual reply hierarchy. It is built from the backend's ID-ordered posts using post IDs to locate parent nodes. It does not change backend storage or reply order.

Selecting a listed attachment and pressing Open Attachment resolves the relative reference through the service, then asks the operating system to open the copied file with its default application. Missing files or unavailable desktop integration produce a message. Opening an attachment depends on a suitable application being installed.

For the current thread's creator, while the thread is uncompleted:

- **Edit Expiration:** choose a future Beijing time or Never expires. The same dialog can extend an overdue thread.
- **Edit Reward:** set the LOST reward boolean. This is unavailable for FOUND.
- **Mark Completed:** choose the registered user credited with completion and a Beijing completion time. The current user is initially selected. The confirmation explains that completion is permanent.

Successful changes refresh the details and browser. Completion disables the three editing controls. It does not disable replies. Delete Thread remains available to the creator, requests confirmation and deletes the thread with its copied attachments. It refreshes the browser and closes details on success.

Creator controls are disabled for other users. These controls use `isCreator`, while the service enforces the same rule independently. Admin privileges do not bypass ownership in v0.3.0.

## 5. Replies

`ReplyDialog` retains the existing description, chronological reply history, target label, Cancel action and reply input. It displays each author's username and NetID. Replying to an existing response selects that post as the target; Cancel resets the target to the main post.

The history sorts by publication time, using post ID to break ties. Submission calls `createPost(threadID, parentPostID, text)`. A null target means the main post. Successful submission clears the input, resets the target, refreshes history and scrolls to the latest response. Invalid content, missing targets or save failures display an error.

The details dialog also supports replying to a selected tree node. Both interfaces use the same service operation. Overdue and completed threads can still receive replies.

## 6. Components and maintenance

- `Main`: startup and current-user configuration.
- `MainWindow`: browser, filters, card actions and status refresh.
- `ThreadCard`: image preview and compact thread summary.
- `CreateThreadDialog`: thread input and pending attachment selection.
- `ThreadDetailsDialog`: metadata, attachment opening, reply tree and creator actions.
- `ReplyDialog`: flat reply history and target selection.
- `TagPanel`: shared multi-select tag checkboxes, with an optional label.
- `DateTimePanel`: reusable date/time editor formatted as `yyyy-MM-dd HH:mm:ss` in Beijing time.
- `UiStyle` and `RoundedBorder`: shared colors, fonts, buttons, borders and spacing.

`EventDatePanel` has been removed. The unused FXML and CSS directories and unused page/component placeholders have been removed. The active frontend uses Swing layouts and Java classes.

Run UI work on the event dispatch thread. Models stay independent of Swing. Get a fresh thread snapshot after saving rather than treating a previously returned snapshot as live data. Resolve stored attachment references through the service; do not restore the old absolute-image-path behavior.

## 7. Verification and remaining limits

Swing integration checks exercise creation with no attachments, tag selection, reward reset when switching to FOUND, never expires, copied-image preview, details construction and the completion confirmation action. Completion is checked again after loading from disk. A separate test checks the date/time editor with the computer's default timezone set to New York; the selected time must remain Beijing local time.

Rendered browser, creation and details forms are inspected locally. The full Maven suite currently passes 84 cases, including these two Swing tests. Swing tests require a display and are skipped when running headless. Standard file-chooser interaction and launching attachments in external applications are not automated by these checks.

Current limits:

- Startup selects Test Admin; registration and user switching remain future work.
- Completion identifies one credited user and a time; there is no payment workflow or completion approval process.
- Attachment selection is available during creation; later attachment editing is not implemented.
- The existing type/tag filters have no keyword or status search.
- File reads, image previews and saves run on the Swing event dispatch thread. Large attachments can temporarily delay the interface; background work can be added if the project needs it.
- Persistence is local, with one application instance using the data root.

Build and launch from the project root with JDK 17 or newer:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-0.3.0.jar
```

Use the same working directory to reopen the same `data` folder. Move the whole folder when moving saved users, threads and attachments together.
