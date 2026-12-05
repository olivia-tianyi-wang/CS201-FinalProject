# Lost and Found

A COMPSCI201 project by two students. This first implementation provides the
backend and a small console demonstration. JavaFX screens and controllers come next.
The implementation follows `docs/backend-design-26.12.05.12.18.docx`.

The backend creates, lists and deletes whole threads, creates immutable plain-text
posts, supports replies to any earlier post in the same thread, and restores local
data after restart. It uses one administrator identified by NetID, without login.
Posts are displayed in ID/creation order rather than nested reply groups.

## Build and run on Windows

Install a JDK version 17 or newer with `java` available on PATH. The Maven Wrapper
downloads the project's Maven 3.9.11 on its first run; a separate Maven installation
is unnecessary. The first build also needs internet access to download build tools
and JUnit. Later builds reuse the local Maven cache.

Run these commands from the repository root in PowerShell:

```powershell
# Compile, run the tests, and build the JAR.
.\mvnw.cmd verify

# Run the automated demonstration using a sample NetID.
java -jar target/lost-and-found-0.1.0.jar demo123
```

The demo creates a new temporary data directory, creates a thread and two replies,
reloads the saved data, prints the posts, deletes its own thread, and confirms the
deletion after another reload. This is a scripted backend demonstration, not an
interactive application. Running the JAR without arguments prints its usage.

Other build commands:

```powershell
.\mvnw.cmd test          # Run backend tests without packaging.
.\mvnw.cmd clean verify  # Remove generated output, then rebuild and test.
```

On macOS/Linux, use `sh ./mvnw` instead of `.\mvnw.cmd`.

## What the directory changes mean

| Old location | New location | Purpose |
| --- | --- | --- |
| `src/lostfound/` | `src/main/java/lostfound/` | Application Java source; package names stay the same. |
| `resources/` | `src/main/resources/` | FXML, CSS and icons Maven will copy into the application. |
| No test directory | `src/test/java/lostfound/` | JUnit tests, separate from the shipped application. |
| No build configuration | `pom.xml` | Java version, test dependency and build/plugin configuration. |
| No shared Maven launcher | `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | Scripts/configuration for the same Maven version on both computers. |
| No generated output directory | `target/` | Compiled classes, test reports and the JAR; ignored by Git. |

`docs/` and `data/` remain at the repository root. Existing UI and enum placeholders
remain under the Java package tree. `data/users/` is an unused placeholder; the
single-user MVP has no user database. `.gitkeep` files preserve empty directories
in Git and are excluded from packaged resources.

FXML files will be accessible as classpath resources, for example
`getClass().getResource("/fxml/main.fxml")`. Do not hard-code a developer's absolute
path to a resource.

`.gitignore` keeps Maven output, local IDE settings and runtime Properties files out
of Git. `.gitattributes` specifies consistent text line endings and treats Word
documents as binary files.

## Calling the backend from a future controller

```java
User administrator = new User("yourNetID");
StorageService storage = new StorageService(Path.of("data"));
ThreadService service = new ThreadService(administrator, storage);

DiscussionThread thread = service.createThread("Lost umbrella", "A blue umbrella is missing.");
Post reply = service.createPost(thread.getThreadID(), null, "I found one near the library.");
service.createPost(thread.getThreadID(), reply.getPostID(), "Thank you!");
List<Post> posts = service.getPosts(thread.getThreadID());
```

Import the models from `lostfound.model`, services from `lostfound.service` and
`lostfound.storage`, and `Path`/`List` from the Java standard library. Use the actual
configured NetID; keep it the same when reopening an existing data directory.

`StorageService(Path.of("data"))` uses `data/threads/<threadID>.properties`.
Passing `null` as a new reply's parent means the main post; the saved reply stores
that main post's real ID. `IllegalArgumentException` reports invalid input or a
missing record. `IOException` reports failed storage or corrupted saved data.
Controllers should catch those errors and display a message.

Thread objects are immutable snapshots. After adding a reply, call `getThread` or
`getPosts` again to get the current state. Lists returned by the service are copies.
Read [the implementation guide](docs/backend-implementation.md) for the logic and
data structures.

## Verification and current limits

On December 5, 2026, the backend passed 36 JUnit test cases on Windows with JDK 27,
compiled for Java 17. The packaged console JAR also completed the demo. The tests
use temporary directories and include Unicode/multiline round trips, reply
validation, equal timestamps, ID gaps, deletion, damaged files, collection
encapsulation, and simulated/real I/O failures.

One application instance owns a data directory. Deleted IDs can be reused after
restart, as specified in the design. Saving needs filesystem support for atomic
file replacement; unsupported or failed replacement reports `IOException`.
The JavaFX GUI, its dependencies and final GUI JAR launch still need implementation
and verification before course submission.

## Git after the directory move

The initial directory/document files were already staged when implementation began.
The move changes their working-tree paths without rewriting that staged snapshot.
Review the result, then stage additions and removals together:

```powershell
git status
git add -A
git diff --cached --stat
git commit -m "Implement Maven backend MVP"
```

A local copy of the original files and staged patch was saved outside this
repository at `../tmp/backend-implementation-baseline-20261205/` before changes.
