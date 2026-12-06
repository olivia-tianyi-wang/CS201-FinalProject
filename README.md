# Lost and Found

A university CS201 project using Java 17, Java Swing, an existing Java backend,
and Maven. It helps students record lost and found items and discuss them through replies.

The backend supports thread creation and deletion, Lost/Found classification,
three predefined tags, location, Beijing local event times, original image paths,
and replies to any earlier post. Properties files in `data/threads` preserve data
between runs. Images remain at their original paths.

## Current status

The entry point is `lostfound.Main`. It asks for the administrator NetID, loads
real data through StorageService and ThreadService, and opens a Swing startup
window showing the saved thread count. Use the same NetID for existing data.
This is a startup shell: interactive creation, browsing, replies, deletion, image
display, and filter screens are still under development. These backend features
are not yet available through the graphical interface.

The future search screen must have exactly two single-selection JComboBox filters:
All/Lost/Found and All Tags/Electronics/Student ID Card/Daily Items. It must call
`searchThreads(type, tags)` with null type for All and an empty set for All Tags,
or a singleton set for the selected tag. Both conditions apply together; a thread
with several tags matches when it contains the selected tag. No keyword search
is planned. Creation must retain multiple tag selection and require at least one tag.
The existing backend already supports these calls; its multi-tag API is preserved.

## Structure and data structures

- `src/main/java/lostfound/Main.java`: Swing startup and backend initialization.
- `model`: thread, post, and user objects; `enums`: types and tags.
- `service/ThreadService.java`: operations and filtering; a HashMap indexes threads by ID.
- `storage/StorageService.java`: reads and writes local Properties files.
- ArrayLists hold posts and sorted search results; HashSets hold overlapping tags.
- `src/test/java`: JUnit backend tests.
- `demo/BackendDemo.java`: optional scripted backend demonstration, not the default entry point.
- `pom.xml` and Maven Wrapper: build and packaging; `target`: generated output.

## Build and launch

Install JDK 17 or newer. From the project root in PowerShell:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-0.1.0.jar
```

The first build needs internet access for Maven and dependencies. On macOS/Linux,
use `sh ./mvnw clean verify`. Run from the same directory to reuse the same `data`
folder. No IDE, separate backend process, database, or runtime library is required.
Invalid or incompatible saved data produces a startup error and is not migrated.
Only one application instance should use a data directory at a time.
