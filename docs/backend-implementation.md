# Reading the backend implementation

The input design is `backend-design-26.12.05.12.18.docx`. The Word documents were
preserved. This guide describes the code and a few small implementation choices;
optional features in the design have not been added.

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
6. The two test classes under `src/test/java`: examples of valid inputs, rejected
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
  clock; tests supply a fixed clock so equal timestamps can be reproduced.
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

Run `.\mvnw.cmd verify` from the repository root. JUnit runs 36 cases, counting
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
