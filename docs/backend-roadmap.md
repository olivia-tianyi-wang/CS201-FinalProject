# Backend working roadmap

Planning baseline: December 2, 2026. Updated with the user's agreed MVP scope on the same date. The scope below supersedes the earlier proposed listing/search/edit/resolve feature set; implementation recommendations remain adjustable.

December 6 implementation update: the implemented contract is documented in
`backend-implementation.md` and README. The backend has immutable snapshots,
numeric IDs and one Properties file per thread. LOST/FOUND classification and
`listThreadsByType(ThreadType)` are implemented; REQUEST/OFFER, expiry and user
management are not. Mandatory location, user-provided eventTime and one original
absolute image path are now implemented. The backend never copies or deletes images;
missing images do not block loading. Old records missing required metadata need an
explicitly approved migration with real values. All business times now use Beijing LocalDateTime: user input is stored unchanged,
and automatic publication times use an Asia/Shanghai Clock. No user-time conversion
or zone/offset persistence is performed; old Instant strings require an approved
migration and are safely rejected. Manual required tags (ELECTRONICS, STUDENT_ID_CARD, DAILY_ITEM) and stateless
searchThreads(type, selectedTags) are implemented. Type and multi-tag filters are
independent and use AND logic. No keyword search is implemented. Missing/invalid
saved tags fail loading without migration. The source defines 118 tests. The Windows wrapper currently
fails before Maven starts; direct JUnit engine verification passed all 118 with
temporary-directory cleanup disabled for the restricted environment. Older design
and planning notes below are historical; classification and mandatory metadata extend the earlier MVP; location/date search
remain out of scope.

## Goal and working assumptions

Build a small lost-and-found application that both students can explain and demonstrate.
You own the backend. Your teammate can own the SceneBuilder layouts and controllers, with integration shared.
For the first version, assume one desktop application saving data on the same computer.
Here, "backend" means ordinary Java classes called by JavaFX controllers. A web server is outside this initial scope.
If shared access from multiple computers is required, revisit storage and architecture before implementation.

The December 1 notes are useful design candidates. They do not freeze the project structure, reply tree, HashMap index, Properties format, or class names.
The course requirements were checked against both pages of `C:/dev/COMPSCI201_final_project/CompSci_201_-_final_Project.pdf`.
They require meaningful use and explanation of appropriate data structures, without prescribing particular structures.

## Confirmed course requirements

- A Java GUI application focused on Kunshan, Suzhou, or DKU. Frame this project as a DKU campus lost-and-found app.
- A Windows-compatible application. Submit the complete project ZIP containing an executable JAR, and verify that `java -jar NameOfApplication.jar` opens the app on Windows.
- Application submission: **December 9, 2026, 11:50 PM**. Video and report: **December 9**. Use the deadline timezone shown in Canvas; the PDF does not specify one.
- A video of at most 60 seconds, with voice-over, and a PDF report of 2-3 pages.
- The report must cover the app, data structures, testing, at least two significant actual bugs/problems and their resolutions, AI use, and team collaboration/contribution differences.
- A **December 10** lab presentation lasting 5 minutes, followed by 2 minutes of Q&A. Both students must present. Include slides identifying key areas developed without AI; submit the PowerPoint by December 10.
- Declare AI tools, purposes, and representative significant interactions in the report and presentation. Both students must understand and explain all submitted code. The brief permits limited AI assistance as a learning/development aid.
- Grading: application 50 points, video/report 20, presentation 30. Reserve preparation time for all three.
- One group member submits; name the ZIP, video, and PDF using the two members' first names as `X_Y` with the appropriate extension.

Keep a brief evidence log from the start: actual bugs, how you found/fixed them, significant AI interactions, and each student's contribution. Identify student-written areas as you work so the required presentation slide is accurate.

## Calendar plan

| Date (2026) | Target | Evidence of completion |
| --- | --- | --- |
| Dec 2 | Freeze a small first-version scope and agree on fields/API. Begin build setup. | Shared feature list and API sketch; both students know their files. |
| Dec 3 | Finish starter build and the create/save/reopen thread flow. Prove Windows JAR launch early. | One thread and its main post survive restart; the packaged starter opens with `java -jar`. |
| Dec 4 | Add posts and replies, with chronological display. Integrate daily. | Replies to both the main post and other posts work through the UI without changing display order. |
| Dec 5 | Add manual thread deletion and finish persistence/error handling. | Full core workflow survives restart; deleted threads stay deleted; invalid actions are handled. |
| Dec 6 | Finish integration and freeze features. | Both students run the same complete demo; no core feature remains disconnected. |
| Dec 7 | Test from a fresh checkout and fix defects; draft report/slides. | Windows JAR and README verified; real bug examples and data-structure explanations recorded. |
| Dec 8 | Finish ZIP, 2-3 page report, <=60 second video, and presentation rehearsal. | Reviewable submission artifacts and a rehearsed live demo. |
| Dec 9 | Final launch/artifact checks and submit ahead of the deadline. | Canvas submissions confirmed by the designated group member. |
| Dec 10 | Submit slides and present during lab. | Both members present and can answer questions about their code. |

If a milestone slips, cut optional features first. Keep the working Windows launch, core thread workflow, and submission materials protected.

## Agreed MVP scope

The user specified:

- Create threads and delete threads manually. There is no automatic expiry or deletion.
- Create plain-text posts and reply to existing posts. The main post has no reply target; every later post references the post it replies to.
- Display posts chronologically in one flat list. Replying to a post does not place the reply beside it or create nested display groups. Do not build a tree or child-node collections.
- Keep individual posts unchanged after creation. The phrase "No deleting or deleting posts" is interpreted as no editing or deleting individual posts; this is an interpretation of the typo, not a separately confirmed feature decision.
- Predefined-tag filtering is now implemented; keyword search remains excluded.
- One user with administrator privileges. Their user ID is their NetID. No password or login flow.

Supporting behavior recommended so the MVP is usable:

- A thread list, a thread detail screen, and a back/navigation action.
- Create a thread and its main post together, so no valid thread is empty.
- Give a thread a title and its main post a text body; validate blank input.
- Persist threads/posts locally and restore them on startup.
- Show which post a reply targets, using a short preview or ID, while preserving chronological order.
- Confirm manual thread deletion in the UI. Recommended semantics: remove the whole thread and its contained posts together, including saved data. This does not expose individual post deletion. Report success only when deletion succeeds.
- Configure the single administrator's NetID once; use it automatically for author IDs. The actual NetID is still to be supplied at implementation time.
- Keep ordering deterministic when creation times are equal, and show understandable missing-record and storage errors.

Historical exclusions have been extended: LOST/FOUND filters, required predefined tags,
combined type/tag filtering and original image paths are now implemented. Keyword
search, resolved status, post editing, multiple users and online synchronization remain
out of scope. Later implementation contracts above supersede older proposals below.

## Milestones

| Stage | Your backend work | Teammate / shared work | Completion gate |
| --- | --- | --- | --- |
| 1. Make the project runnable | Set up a reproducible build, a minimal Java entry point, and one backend test. Record chosen versions and commands. | Agree on thread/post fields and service methods. Load one FXML screen and package the starter. | Both computers run the starter; its executable JAR opens on Windows with `java -jar`. |
| 2. Build one complete thread flow | Implement thread/main-post creation, validation, retrieval, and a minimal save/load path. | Connect the create form, thread list, and detail screen. | Create a thread through the UI, restart, and reopen its main post with the same content and IDs. |
| 3. Add posts and replies | Validate reply targets and return posts in deterministic chronological order. Use the configured administrator as author. | Connect post creation and reply-target selection; show target references in the flat list. | Reply to the main post and an earlier reply; both appear at their chronological positions. |
| 4. Finish deletion and persistence | Implement manual whole-thread deletion; save/load all records; handle damaged files and failed writes/deletions. | Confirm thread deletion; show failures and preserve form contents. | Restart restores posts and reply references; deleted threads stay absent; failures never report success. |
| 5. Stabilize integration | Resolve API mismatches, check complete workflows, and fix backend defects. | Finish navigation, empty states, and readable error messages. | Both students can complete the same end-to-end demo on their computers. |
| 6. Prepare submission | Add sample data, meaningful tests, run instructions, and a short explanation of data structures and complexity. | Prepare the project ZIP/JAR, report, video, slides, and shared rehearsal. | A fresh checkout runs following the README; the submitted JAR opens on Windows; both students can explain and demonstrate the code. |

Stages 2 and 3 deliberately overlap with UI integration. Do not leave the first controller/service connection until the backend is finished.
At the end of each stage, commit a working result before expanding the scope.

## Suggested architecture

Keep the dependency direction simple:

```text
FXML screen -> controller -> service -> storage
                              |
                            models
```

- Models represent threads, posts, and the single administrator. They have no JavaFX control dependencies.
- Services own creation, reply validation, chronological retrieval, and manual thread deletion.
- Storage owns file formats, paths, and reading/writing.
- Controllers translate form input into service calls and display results or errors.

Start with a few concrete classes, tentatively `DiscussionThread`, `Post`, `User`, `ThreadService`, and `StorageService`. `DiscussionThread` avoids confusion with Java's built-in `Thread` class for concurrent execution.
Keep small fixed enums beside the models if convenient. A separate `enums` package is optional.
Add interfaces or extra layers only when they solve an actual integration or testing problem.

Before the two students implement their assigned parts, write a short API sketch together. Candidate operations are `createThread(title, mainPostText)`, `listThreads()`, `getThread(threadId)`, `getPosts(threadId)`, `createPost(threadId, replyToPostId, text)`, and `deleteThread(threadId)`.
Both main-post replies and replies to other posts use `createPost`; only `createThread` creates a post with no reply target. Resolve the author from the single configured user rather than a login form or caller-supplied author field.
Agree on inputs, returned data, and failure behavior. The UI should receive ordinary model objects or lists and should not read files or modify service collections directly.
Return a copy or read-only view when exposing collections, so a controller cannot bypass validation by changing them.

## Build and reuse choices

Recommended starting point: Maven with the conventional directories below and a Maven Wrapper so both students use the same project build entry point.
Maven is a build tool: its configuration records dependencies and how the project is compiled and tested.
Choose compatible JDK and JavaFX versions together, checking course requirements and both computers before pinning them.
The current shell can run Java, but `mvn` was not available on PATH during inspection; no wrapper exists in this repository yet.
Treat JAR packaging as part of setup. Verify JavaFX dependencies/native libraries and the launcher on the target Windows computer using the exact required `java -jar` command. Running only from an IDE or Maven is insufficient for this requirement.

```text
src/main/java/lostfound/model/
src/main/java/lostfound/service/
src/main/java/lostfound/storage/
src/main/java/lostfound/ui/
src/main/resources/fxml/
src/main/resources/css/
src/test/java/lostfound/
data/                              # runtime data
docs/                              # project notes
```

The existing directories are placeholders. Move them when the build is set up; this roadmap does not perform that migration.
Use JavaFX/FXML for screens, standard Java collections and file APIs for backend work, and JUnit for behavioral tests.
Adapt a small official starter example if useful, keep its attribution, and ensure both students understand the adapted code.

Official references for implementation:

- [Maven directory layout](https://maven.apache.org/guides/introduction/introduction-to-the-standard-directory-layout.html)
- [JavaFX getting started and FXML setup](https://openjfx.io/openjfx-docs/)
- [Java Properties API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Properties.html)
- [Java HashMap API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/HashMap.html)

## Data structures and storage

Recommend an `ArrayList<Post>` per thread for chronological posts and a `HashMap<String, Post>` for finding reply targets by ID. Keep both collections referencing the same post objects. Use a similar ID map for threads if useful.
A HashMap associates a key with a value, such as a post ID with its post object. It is an index, not a tree. Explain this structure if it is new to you.
The list has a meaningful role in chronological display and the map in reply lookup. No search index or tree is needed.

Proposed record fields:

- Thread: `id`, `title`, `mainPostId`, `createdAt`.
- Post: `id`, `threadId`, `authorId`, `replyToPostId`, `text`, `createdAt`, `creationOrder`.
- User: `id` equal to NetID. Administrator privileges are inherent in the single-user MVP; a role hierarchy is unnecessary.

`replyToPostId` is absent only for the main post. Reject missing or cross-thread reply targets. A new post can reply only to an already existing post; reply links never change.
Use creation time with a persisted per-thread creation-order number to break ties. Do not depend on file enumeration or map iteration order. Preserve chronology after restart.
On load, validate unique IDs, one main post, correct thread/author references, and reply targets that precede the replying post. These checks protect reference integrity without reconstructing a tree.

Keep Properties files as the initial persistence candidate from the discussion. Implement a tiny save/load example before committing to the full record layout.
Use explicit UTF-8 readers/writers, unique stable IDs, and one source for each parent relationship. Rebuild derived indexes after loading.
Centralize file operations in storage. Use try-with-resources and propagate failures so the service and UI can respond.
For individual file updates, write to a temporary file and replace the previous record only after the write succeeds; check what the filesystem supports. This alone does not make a multi-file operation atomic.
There is no individual post deletion or automatic cleanup. For manual whole-thread deletion, include all contained records and design failure handling so partial removal cannot be silently treated as success.

Keep personal runtime data and generated output out of Git. Put intentionally shareable sample data in a separate documented location.

## Verification and teamwork

Backend tests should cover thread/main-post creation, replies to main and later posts, rejection of missing/cross-thread targets, chronological ordering including timestamp ties, manual thread deletion, and save/load round trips in a temporary directory.
Include Unicode and multiline text, malformed saved records, a write/deletion failure, and confirmation that deleted threads stay absent after restart. Confirm every created post receives the configured NetID.
UI checks should cover empty lists, validation messages, navigation, reply-target display, deletion cancellation/confirmation, and a complete create/reply/restart/delete/restart workflow.

Use small feature branches and short commits. Each student owns their assigned files; coordinate before both edit a model or API used by the other.
A pull request is a proposed set of changes your teammate reviews before merging. Keep each one small enough to explain and try locally.
Record each completed milestone, its run/test command, and remaining issues in the README or GitHub issues.

## Next working session

1. Provide the administrator's NetID and agree on each student's responsibilities.
2. Agree on thread/post fields and sketch the controller/service API together.
3. Configure the build and verify one FXML screen, one backend test, and a Windows executable JAR.
4. Implement the create/save/reopen thread and main-post flow as the first complete feature.
