# Lost-and-Found Frontend v1.2.0

Release implementation, December 8, 2026

This document describes the complete current Swing interface. It uses the seven-section organization of v1.0.0 and fills in the short v1.1.0 notes. The backend rules and storage behavior are documented in [backend-v1.2.0.md](backend-v1.2.0.md).

## 1. Startup and current user

`Main` schedules startup on Swing's Event Dispatch Thread (EDT), installs `UiStyle` and opens `LoginDialog`. The dialog collects a NetID and name; both must contain text. Log In or Enter submits the fields. Cancel or closing the dialog ends that sign-in attempt.

After submission, `Main` creates `StorageService(Path.of("data"))`, loads `UserService`, signs in and constructs `ThreadService` for the registered user. A new NetID creates an admin user. Existing NetIDs ignore capitalization and can update their display name. Display names may repeat, and earlier posts keep their published names.

There is no password or remembered session. Invalid NetID input or startup/storage failures produce a message and reopen sign-in. The admin flag gives no additional controls.

Log Out disposes the browser and its owned dialogs, then opens a new login dialog. Submitted operations have already been saved; unsubmitted drafts are discarded. Closing the main browser exits the application. Sign in again to switch users while using the same working directory and data root.

## 2. Thread browser

`MainWindow` displays the current user's name and NetID, New Thread, Log Out, type/tag filters, cards and a matching-thread count. The card grid adjusts between one and three columns according to the viewport width. A short final row retains the card width.

The type selector offers All, Lost and Found. `TagPanel` creates a checkbox for every `ItemTag` enum constant in declaration order. Apply Filters applies the type and selected tags together; a thread must contain every selected tag. No selected tags means no tag restriction. Changing controls does not change the active filter until Apply Filters is clicked.

Each `ThreadCard` shows the type, title, original author's published name, Beijing publication time, location, OPEN label, selected tags and the reward label when applicable. The OPEN text is a presentation label for an existing thread, not a stored status. Marking completed removes the thread entirely.

The preview uses the first readable image among copied attachments. Threads with no readable image show a placeholder. General document attachments are saved even when they cannot provide an image preview. The simplified interface has no attachment-opening action.

View Details opens the original description. Reply opens the separate replies dialog. The browser refreshes after relevant operations and filter application; it has no expiration timer or overdue labels.

## 3. Creating a thread

`CreateThreadDialog` collects:

- Lost or Found type;
- a nonblank item title and description;
- location, optional for LOST and required for FOUND;
- optional attachments;
- at least one predefined tag;
- whether a LOST thread offers a reward.

Choose Attachments uses a multi-selection `JFileChooser`. Repeated selections add paths without duplicating an already selected path. Clear Attachments clears the pending list and count; it does not delete source files. The backend copies files only on submission.

Switching to FOUND clears and disables the reward checkbox. Switching to LOST enables it. Once the thread is created, the reward choice is fixed. There is no expiration field, event date or later reward editor.

Submit sends the fields to `ThreadService.createThread`. Models reject blank text, missing tags, blank FOUND locations and invalid reward/type combinations. Creation automatically assigns IDs and a shared publication time to the thread and its main post. Success refreshes the browser and closes the form. An input or file error shows a message and leaves the form available for correction.

## 4. Thread details and deletion actions

`ThreadDetailsDialog` shows the original author's published name, Beijing publication time and a read-only, wrapped description in a scroll pane. It does not contain the older metadata editor, attachment list or reply tree.

Both actions are available to every signed-in user:

| Action | Behavior |
| --- | --- |
| Mark Completed | Immediately deletes the thread, all posts and copied attachments. No separate confirmation, completion credit or archived record is saved. |
| Delete | Asks for Yes/No confirmation, then performs the same deletion when confirmed. |

Successful deletion refreshes the browser and closes the details dialog. A file-operation failure is reported, and the service retains its in-memory thread entry. Deletion does not restore files already removed before an error. Source files uploaded during creation are unaffected.

There is no completed-thread view or undo action. Existing threads have no expiration and remain until a user chooses one of these actions.

## 5. Replies

`ReplyDialog` displays the reply count and a hierarchy of replies. The main post supplies the root relationship but is not included in the reply count. With no replies, the dialog displays an empty-state message.

Each reply shows the saved author name, publication time and wrapped plain text. Reply buttons select the actual post ID as the parent for the next submission. Without a selection, the new post targets the main post. The target label identifies the selected author. Cancel clears the target and preserves the draft text.

Replies are grouped by parent ID and displayed with a depth-first traversal: each reply appears before its children. Siblings retain increasing post-ID order. Each nested level is indented, and connector lines show parent relationships. Nested reply labels name the post being answered.

Post Reply calls `ThreadService.createPost`. A successful save clears the draft, resets the target, rebuilds the history and reveals the new reply at its position in the tree. The dialog waits for Swing layout before scrolling. Blank text or a save failure displays an error; there is no reply editing or individual reply deletion.

Reply widths are recalculated when the viewport changes so long text wraps to the available width. The backend stores parent IDs and publication order; the UI alone constructs and paints the displayed hierarchy.

## 6. Components and maintenance

| Component | Responsibility |
| --- | --- |
| `Main` | EDT startup, sign-in and service construction. |
| `LoginDialog` | Filled NetID/name fields and cancellation result. |
| `MainWindow` | Browser, applied filters, card layout and logout. |
| `ThreadCard` | Copied-image preview and thread summary. |
| `CreateThreadDialog` | Creation fields and pending attachment paths. |
| `ThreadDetailsDialog` | Description and completion/deletion actions. |
| `ReplyDialog` | Parent selection, nested presentation and posting. |
| `TagPanel` | Shared category checkboxes. |
| `UiStyle`, `RoundedBorder` | Shared styles, timestamps and rounded borders. |

The implementation uses standard Swing layouts and components. `BorderLayout` divides major areas, `GridLayout` aligns cards/fields/actions, `FlowLayout` arranges compact controls and `BoxLayout` stacks variable-height reply rows. `HashMap` links post IDs to child lists and display components. Recursive traversal renders nested replies; custom painting adds connectors.

To add a category, edit `src/main/java/lostfound/enums/ItemTag.java` and rebuild:

```java
ELECTRONICS("Electronics"),
STUDENT_ID_CARD("Student ID Card"),
DAILY_ITEM("Daily Item"),
STATIONARY("Stationary"),
BOOKS("Books");
```

This example adds Books; it is not an existing release category. Constants are separated by commas, and only the last ends with a semicolon. Checkboxes, card labels, filtering and storage use the enum automatically. Display labels can be changed without changing saved constant names. Renaming/removing an enum constant already stored in records requires separate data handling, which this release does not provide.

Keep Swing work on the EDT. Retrieve fresh snapshots after saving. Do not write Properties files from the UI or add backend fields solely to reproduce a display label.

## 7. Verification and remaining limits

The release's full Maven build has 55 passing cases, including five Swing checks. These cover creation and image preview, reward reset for FOUND, deletion on completion, login/logout, every enum tag's selection and display, reply targets, nested branches, timestamps, wrapping and scrolling to a newly added reply. Four window-based checks skip when no display is available; the tag component check does not require a window. The release verification ran with a display and no skips.

Tests write rendered UI images under `target/ui-check`. These are development artifacts and are excluded from Git. The release keeps the established layout and controls; this session's frontend changes connect the simplified backend and generate categories from the enum.

Build and launch from the project root in PowerShell:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-1.2.0.jar
```

In Bash use `sh ./mvnw clean verify` for the build. Run from the same working directory to reuse `data`; use JDK 17 or newer. The JAR name remains `lost-and-found-1.2.0.jar`.

Remaining limits are intentional: no password-based identity proof, keyword search, thread editing, post editing, attachment opening/editor, completed archive, recovery workflow or network sharing. File operations and image decoding run on the EDT. Standard file-chooser interaction is not automated by the test suite. Saved records are assumed intact and app-generated; the backend document explains that assumption and file-error behavior.
