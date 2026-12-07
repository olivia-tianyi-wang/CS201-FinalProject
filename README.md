# Lost and Found v1.0.0

A Java 17 and Swing desktop project with local user records, LOST/FOUND threads,
replies, copied attachments, expiration labels, completion and optional LOST rewards.

The GitHub v1.0.0 snapshot contains the backend, backend tests, Maven wrapper and
both design documents. Swing source, its launcher, tests and icons remain local.

The local Swing app opens a **Name and NetID login window**. First login creates a user;
returning login requires the same case-sensitive name. NetIDs ignore capitalization,
and surrounding login whitespace is stripped. New users default to admin; the flag
gives no extra permissions. No passwords are used. Log Out closes the app; submitted
changes are already saved and unsubmitted form contents are discarded. LOST
locations may be blank.

Runtime data belongs under `data/users` and `data/threads/<threadID>` and is excluded
from Git.

## Build and run the backend

Install JDK 17 or newer, then run from this project directory in PowerShell:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-1.0.0.jar
```

The default `backend` Maven profile runs backend tests and packages a console demo.
The demo uses temporary data and demonstrates persistence without changing app records.
On macOS/Linux use `sh ./mvnw clean verify`. The first build needs internet access
for Maven and dependencies. v1.0.0 starts with fresh data; previous records are not migrated.

To build and launch the Swing app when the local frontend files are present:

```powershell
.\mvnw.cmd -Pswing clean verify
java -jar target/lost-and-found-1.0.0.jar
```

On macOS/Linux use `sh ./mvnw -Pswing clean verify`. Run from the same directory
to reuse the same app data. Use `clean` when switching profiles to remove old classes.

## Design documents

- [Backend design](docs/backend-v1.0.0.md): login rules, models, services,
  persistence and verification, keeping the previous seven-section layout.
- [Frontend design](docs/frontend-v1.0.0.md): Swing login/logout, screens,
  service calls, shared components and limits.

Earlier documents in `docs` are historical references. Source is under
`src/main/java`, tests under `src/test/java`, and generated output under `target`.

The optional console demo uses temporary data:

```powershell
java -cp target/lost-and-found-1.0.0.jar lostfound.demo.BackendDemo
```

## Workflow suggestions

- Documentation: after updating a version, create the files `backend-vx.x.x.md` or `frontend-vx.x.x.md`, **depending on which part of the project you changed**. Try to be consistant in layout unless the nature of the change demands it. The files `backend-design.docx`, `backend-design-2.12.05.12.18.docx`, `backend-implementation.md`, `frontend&backenddesign-12.6.md` (should they exist) are documentations of very early versions that have inconsistent formatting. There is no need to treat these files specially. Focus on the documentation of the latest version with a backend update and any pure frontend updates after it. Read documentation of earlier versions only when absolutely necessary (making major changes, troubleshooting, etc) to save tokens (docx files seem to cost a lot of tokens for no reason). Use your judgment.
- Version control: remember to rename the version when commiting. Pure frontend updates merit only changes in the last `x` in `vx.x.x`. Only fully functional versions can lead with a non-zero number.
- Code: try to use layout and logic that is easy to read and is likely recommended by the class teacher. Add comments and annotations to the code because 1) the project will be graded on code readability 2) we will be asked questions about the code 3) we really want to learn how java projects work.
