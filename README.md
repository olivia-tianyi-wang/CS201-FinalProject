# Lost and Found v1.1.0

The Java 17 desktop app opens at the Swing login screen. Enter a NetID and a display name to register or sign in. Signing in again with the same NetID and a new name updates the saved name. Earlier posts keep their published names. Log Out returns to the login screen.

## Build and launch

Run from the project directory in PowerShell:

~~~powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-1.1.0.jar
~~~

On macOS or Linux use `sh ./mvnw clean verify`. In an IDE, run `lostfound.Main`.
The default build includes the desktop app and its integration tests. Tests that open windows require a display.

Threads stay open until someone completes or deletes them. A completed thread disappears from the home screen and stays on disk. Any signed-in user can complete or delete a thread. A LOST thread can offer a reward and can have an empty location. FOUND threads require a location.

## Saved data

Run from the same working directory to reuse `data/users` and `data/threads`. The app reads thread folders from versions 0.3.0, 1.0.0 and 1.1.0. Opening a thread leaves its metadata untouched. Creating or updating one writes format 1.1.0, which older builds cannot read. Replies retain their parent IDs and images stay in their thread folders. Keep the whole data directory together when moving it. Personal records and uploaded attachments are excluded from Git.

## Backend demo

To package just the console demo and run backend tests, use `.\mvnw.cmd -Pbackend clean verify`. Running that JAR uses temporary data. To restore the desktop JAR, run the default clean build again.

## Design documents

See the [backend design](docs/backend-v1.1.0.md) and [frontend design](docs/frontend-v1.1.0.md). Earlier version documents describe their original releases.

## Workflow suggestions

- Documentation: after updating a version, create the files `backend-vx.x.x.md` or `frontend-vx.x.x.md`, **depending on which part of the project you changed**. Try to be consistant in layout unless the nature of the change demands it. The files `backend-design.docx`, `backend-design-2.12.05.12.18.docx`, `backend-implementation.md`, `frontend&backenddesign-12.6.md` (should they exist) are documentations of very early versions that have inconsistent formatting. There is no need to treat these files specially. Focus on the documentation of the latest version with a backend update and any pure frontend updates after it. Read documentation of earlier versions only when absolutely necessary (making major changes, troubleshooting, etc) to save tokens (docx files seem to cost a lot of tokens for no reason). Use your judgment.
- Version control: remember to rename the version when commiting. Pure frontend updates merit only changes in the last `x` in `vx.x.x`. Only fully functional versions can lead with a non-zero number.
- Code: try to use layout and logic that is easy to read and is likely recommended by the class teacher. Add comments and annotations to the code because 1) the project will be graded on code readability 2) we will be asked questions about the code 3) we really want to learn how java projects work.
