# Lost and Found v1.2.0

The Java 17 desktop app opens at the Swing login screen. Enter a NetID and a display name to register or sign in. Signing in again with the same NetID and a new name updates the saved name. Earlier posts keep their published names. Log Out returns to the login screen.

## Build and launch

Run from the project directory in PowerShell:

~~~powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-1.2.0.jar
~~~

On macOS or Linux use `sh ./mvnw clean verify`. In an IDE, run `lostfound.Main`.
The default build includes the desktop app and its integration tests. Tests that open windows require a display.

Threads remain until a signed-in user completes or deletes them. Both actions immediately delete the thread, its replies and copied attachments. Delete asks for confirmation; Mark Completed acts immediately. There is no completed archive, expiration or timed deletion. A LOST thread can offer a reward chosen at creation and can have an empty location. FOUND threads require a location. Rewards cannot be edited afterward.

## Saved data

Run from the same working directory to reuse `data/users` and `data/threads`. Opening a thread leaves its metadata untouched. Java Properties files store complete threads and parent IDs; copied attachments use paths relative to the data root. Move the whole data directory to preserve those references. Personal records and uploaded attachments are excluded from Git.

Storage assumes intact app-generated records, with no manual data-folder edits or recovery of deleted records. It has no schema-version check or migration service. Normal file failures are still reported. Existing user-input and model/business-rule validation remains.

## Adding item tags

Edit `src/main/java/lostfound/enums/ItemTag.java` and rebuild. Each enum constant has a display label. Constants are separated by commas; the last ends with a semicolon. Creation checkboxes, filters, card labels and storage automatically include every constant. Keep existing constant names when using saved records.

## Backend demo

To package just the console demo and run backend tests, use `.\mvnw.cmd -Pbackend clean verify`. Running that JAR uses temporary data. To restore the desktop JAR, run the default clean build again.

## Design documents

See the complete [backend design](docs/backend-v1.2.0.md) and [frontend design](docs/frontend-v1.2.0.md). Earlier version documents describe their original releases and may include removed features.

Release verification: 55 passing cases, including five Swing checks, with no failures, errors or skips on the development machine. Four window-based tests require a display. The backend-only profile runs 50 cases. Tests for corrupted/edited records were removed to match the storage assumptions.

## Workflow suggestions

- Documentation: after updating a version, create the files `backend-vx.x.x.md` or `frontend-vx.x.x.md`, **depending on which part of the project you changed**. Try to be consistant in layout unless the nature of the change demands it. The files `backend-design.docx`, `backend-design-2.12.05.12.18.docx`, `backend-implementation.md`, `frontend&backenddesign-12.6.md` (should they exist) are documentations of very early versions that have inconsistent formatting. There is no need to treat these files specially. Focus on the documentation of the latest version with a backend update and any pure frontend updates after it. Read documentation of earlier versions only when absolutely necessary (making major changes, troubleshooting, etc) to save tokens (docx files seem to cost a lot of tokens for no reason). Use your judgment.
- Version control: remember to rename the version when commiting. Pure frontend updates merit only changes in the last `x` in `vx.x.x`. Only fully functional versions can lead with a non-zero number.
- Code: try to use layout and logic that is easy to read and is likely recommended by the class teacher. Add comments and annotations to the code because 1) the project will be graded on code readability 2) we will be asked questions about the code 3) we really want to learn how java projects work.
