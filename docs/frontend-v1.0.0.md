# Lost-and-Found Frontend v1.0.0

Implemented design and implementation notes, December 7, 2026

The frontend is a Java Swing desktop interface. v1.0.0 adds login and logout, accepts optional LOST locations, shares tag labels with the enum and reduces the height of the scrolling metadata area. It retains the browser, cards, creation form and reply interfaces. The authoritative model, storage and permission rules are in [backend-v1.0.0.md](backend-v1.0.0.md).

## 1. Startup and current user

`lostfound.Main` schedules startup on Swing's event dispatch thread (EDT), installs `UiStyle`, constructs `StorageService(Path.of("data"))`, loads `UserService` and displays a modal `LoginDialog`. The main browser is created only after successful login. The selected registered user, shared user service and storage are then supplied to `ThreadService`.

The login window has Name and NetID fields and a Log In button. Enter also submits through the root pane's default button. Each application launch starts with empty fields; no remembered session is stored.

- A first-time NetID creates and saves a user, with `isAdmin=true` by default.
- NetIDs ignore capitalization. Leading and trailing spaces are stripped before validation; the stored NetID is lowercase.
- Names are required, stripped of surrounding whitespace and compared case-sensitively on subsequent logins. ` Alice ` matches `Alice`; `alice` does not.
- A name mismatch or invalid input displays an inline error and keeps the fields available for correction. A first-time registration save error also leaves login open.
- Closing login ends startup. It does not create the browser or a user session.

There is no separate registration form, password or automatic Test Admin account. Admin status grants no additional actions. All registered users can browse the same threads and reply; only the creator can change or delete a thread.

Storage failures during user loading or thread-service initialization produce a Startup failed message. Login does not migrate earlier record formats.

Log Out is in the banner at the top right of `MainWindow`. It disposes the main window and owned dialogs, stops the periodic refresh timer and allows the application to exit. Closing the main window has the same disposal behavior. Successfully submitted operations have already been saved. Unsubmitted form contents are discarded without an additional confirmation. To change users, close the app and launch it again.

## 2. Thread browser

`MainWindow` keeps the banner, New Thread action, responsive one-to-three-column card layout and Apply Filters button, with Log Out at the top right.

- The type selector offers All, Lost and Found.
- `TagPanel` builds one checkbox for every `ItemTag.values()` entry in enum declaration order. Labels come from `getDisplayName()`: currently Electronics, Student ID Card and Daily Item. Multiple tags may be selected; adding an enum constant automatically adds a checkbox.
- Applying filters calls `searchThreads(type, selectedTags)`. All maps to null type; no selected tags means no tag restriction. Changing controls does not change the applied filters until Apply Filters is pressed; the periodic refresh uses the last applied values. A thread must match the selected type and contain every selected tag.

`ThreadCard` displays the first readable image among a thread's copied attachments, its type badge, title, location, status, expiration, tags and reward label when applicable. Non-image attachments are still accessible from details. A thread without a readable image shows a placeholder.

The event date is removed. Status is shown as OPEN, OVERDUE or COMPLETED. Never expires is displayed when no expiration is set. The browser refreshes after successful relevant actions and once per minute so an open window can update overdue labels. Its refresh timer stops when the window is disposed.

View Details now opens `ThreadDetailsDialog`, replacing the former description-only action. Reply continues to open `ReplyDialog`. Completed and overdue threads remain visible under the existing filters.

## 3. Creating a thread

`CreateThreadDialog` collects:

- Lost or Found type;
- title and plain-text description;
- free-form location, optional for LOST and required for FOUND;
- expiration choice: One month from creation, Never expires, or Custom expiration;
- a Beijing date and time when Custom expiration is selected;
- optional attachments;
- one or more predefined tags;
- whether a reward is offered, for LOST only.

Choose Attachments opens a standard `JFileChooser` with multiple selection. Repeated selections add files to the pending list without duplicating the same selected path. Clear Attachments empties the list. The form displays the selected count; it does not copy files before submission. General files are allowed, including images and documents.

Selecting FOUND clears and disables the reward checkbox and labels location as required. Selecting LOST enables reward and labels location as optional. The model enforces the same location rule and strips surrounding location whitespace. The default expiration is calculated by the backend from the actual creation time, rather than when the form was opened. Never expires submits null; a custom choice submits the selected time.

Submission calls `ThreadService.createThread`. The backend validates the input, copies files and saves the thread. Success refreshes the browser and closes the form. An error leaves the form open and displays the message; a failed creation is not added to the browser.

## 4. Thread details and creator actions

`ThreadDetailsDialog` shows metadata, an attachment list, a tree of posts, the selected post's contents and a reply input. The metadata text area requests five visible rows and is inside a `JScrollPane`; extra lines and wrapped text remain accessible by scrolling. The caret resets to the top after a refresh. Metadata includes the creator's display name and NetID, type, location, Beijing publication time, status, expiration, tags, reward information for LOST, and completion details when present.

The post tree provides a visual reply hierarchy. It is built from the backend's ID-ordered posts using post IDs to locate parent nodes. It does not change backend storage or reply order.

Selecting a listed attachment and pressing Open Attachment resolves the relative reference through the service, then asks the operating system to open the copied file with its default application. Missing files or unavailable desktop integration produce a message. Opening an attachment depends on a suitable application being installed.

For the current thread's creator, while the thread is uncompleted:

- **Edit Expiration:** choose a future Beijing time or Never expires. The same dialog can extend an overdue thread.
- **Edit Reward:** set the LOST reward boolean. This is unavailable for FOUND.
- **Mark Completed:** choose the registered user credited with completion and a Beijing completion time. The current user is initially selected. The confirmation explains that completion is permanent.

Successful changes refresh the details and browser. Completion disables the three editing controls. It does not disable replies. Delete Thread remains available to the creator, requests confirmation and deletes the thread with its copied attachments. It refreshes the browser and closes details on success.

Creator controls are disabled for other users. These controls use `isCreator`, while the service enforces the same rule independently. Admin privileges do not bypass ownership in v1.0.0.

## 5. Replies

`ReplyDialog` retains the existing description, chronological reply history, target label, Cancel action and reply input. It displays each author's username and NetID. Replying to an existing response selects that post as the target; Cancel resets the target to the main post.

The history sorts by publication time, using post ID to break ties. Submission calls `createPost(threadID, parentPostID, text)`. A null target means the main post. Successful submission clears the input, resets the target, refreshes history and scrolls to the latest response. Invalid content, missing targets or save failures display an error.

The details dialog also supports replying to a selected tree node. Both interfaces use the same service operation. Overdue and completed threads can still receive replies.

## 6. Components and maintenance

- `Main`: EDT startup, login cancellation/success and construction of the current-user services.
- `LoginDialog`: name/NetID entry, first-time registration through `UserService.login`, inline errors and the selected-user result.
- `MainWindow`: browser, applied filters, card actions, logout and status refresh.
- `ThreadCard`: image preview and compact thread summary.
- `CreateThreadDialog`: thread input and pending attachment selection.
- `ThreadDetailsDialog`: metadata, attachment opening, reply tree and creator actions.
- `ReplyDialog`: flat reply history and target selection.
- `TagPanel`: shared multi-select checkboxes generated from `ItemTag.values()`, with an optional Tags label. `ThreadCard` uses the same enum display names; details use the enum's `toString()` labels.
- `DateTimePanel`: reusable date/time editor formatted as `yyyy-MM-dd HH:mm:ss` in Beijing time.
- `UiStyle` and `RoundedBorder`: shared colors, fonts, buttons, borders and spacing.

The active frontend uses Swing layouts and Java classes, with no FXML, SceneBuilder or event-date component. Standard Swing supplies dialogs, text fields, checkboxes, scroll panes, file selection and tree rendering. `BorderLayout` separates major areas, `GridLayout` aligns fields and buttons, and `FlowLayout` arranges compact controls. `JTree` displays a `DefaultTreeModel`; a `HashMap` links post IDs to parent nodes while building it.

Run UI work on the event dispatch thread. Models stay independent of Swing. Get a fresh thread snapshot after saving rather than treating a previously returned snapshot as live data. Resolve stored attachment references through the service; do not restore the old absolute-image-path behavior.

## 7. Verification and remaining limits

The latest Maven suite has **92 passing cases**, including four Swing checks, with no failures, errors or skips on the development machine:

- Creation, copied-image preview, blank LOST location, tag selection, reward reset when switching to FOUND, Never expires, details construction and permanent completion; completion is checked again after loading from disk. The metadata area is checked for five requested rows and a viewport smaller than its content.
- First login, trimmed identity input, a fresh login window on returning, rejection of the wrong name, login cancellation, logout disposal of the main window and owned draft form, and absence of a saved unsubmitted thread.
- A checkbox and matching shared label for every enum constant, with selections mapping back to the correct tag values.
- A Beijing date/time editor while the computer's default timezone is New York.

The first, second and fourth tests require a display and skip in a headless environment. The tag-panel test constructs no top-level window. Tests render login, browser, creation and details images under `target/ui-check`; these windows were visually inspected during development. Packaged-entry-point probes also checked first launch, logout causing natural JVM termination, relaunch requiring login, wrong-name rejection, saved-thread reload and closing login. Those probes use isolated temporary test data and are separate from the four permanent Swing tests.

Standard file-chooser interaction and attachment launching in external applications are not automated by these checks. Opening an attachment depends on desktop integration and an installed application for its type.

Current limits:

- Login checks a name and NetID with no password. It does not prove the person's identity.
- User switching requires restarting the app. There is no name editing, user deletion or admin-assignment screen.
- Completion records one credited user and a time; the creator performs the action. There is no payment or completion-approval workflow.
- Attachment selection is available during creation; later attachment editing is not implemented.
- Type/tag filters have no keyword or status search.
- File reads, image previews and saves run on the EDT. Large attachments can temporarily delay the interface; background work remains future work.
- Persistence is local, with one application instance using the data root. Direct deletion has no rollback if some files have already been removed before an error.

Frontend source, the Swing launcher, tests and icons remain local and are excluded
from the GitHub v1.0.0 snapshot. This document describes that local frontend.
Build and launch from the project root with JDK 17 or newer and those files present:

```powershell
.\mvnw.cmd -Pswing clean verify
java -jar target/lost-and-found-1.0.0.jar
```

On macOS/Linux use `sh ./mvnw -Pswing clean verify` for the build. Use the same working directory to reopen the same `data` folder. Move the whole data root when moving users, threads and attachments together. v1.0.0 uses fresh data and provides no migration from previous versions.
