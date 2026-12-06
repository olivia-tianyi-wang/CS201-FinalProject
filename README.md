# Lost and Found v0.3.0

A Java 17 and Swing desktop project with local user records, LOST/FOUND threads,
replies, copied attachments, expiration labels, completion and optional LOST rewards.

The current frontend starts as **Test Admin (`demo123`)**. Admin status is stored
explicitly and gives no extra permissions in this version. Runtime data belongs
under `data/users` and `data/threads/<threadID>` and is excluded from Git.

## Build and launch

Install JDK 17 or newer, then run from this project directory in PowerShell:

```powershell
.\mvnw.cmd clean verify
java -jar target/lost-and-found-0.3.0.jar
```

On macOS/Linux use `sh ./mvnw clean verify`. The first build needs internet access
for Maven and dependencies. Run from the same directory to reuse the same data.
The v0.3.0 format requires fresh data; older flat thread records are not migrated.

## Design documents

- [Backend design](docs/backend-v0.3.0.md): models, services, persistence and checks,
  following the December 5 backend document's structure.
- [Frontend design](docs/frontend-v0.3.0.md): Swing screens, service calls and limits.

Earlier documents in `docs` are historical references. Source is under
`src/main/java`, tests under `src/test/java`, and generated output under `target`.

The optional console demo uses temporary data:

```powershell
java -cp target/lost-and-found-0.3.0.jar lostfound.demo.BackendDemo
```

## Workflow suggestions

- Documentation: after updating a version, create the files `backend-vx.x.x.md` or `frontend-vx.x.x.md`, **depending on which part of the project you changed**. Try to be consistant in layout unless the nature of the change demands it. The files `backend-design.docx`, `backend-design-2.12.05.12.18.docx`, `backend-implementation.md`, `frontend&backenddesign-12.6.md` (should they exist) are documentations of very early versions that have inconsistent formatting. There is no need to treat these files specially. Focus on the documentation of the latest version with a backend update and any pure frontend updates after it. Read documentation of earlier versions only when absolutely necessary (making major changes, troubleshooting, etc) to save tokens (docx files seem to cost a lot of tokens for no reason). Use your judgment.
- Version control: remember to rename the version when commiting. Pure frontend updates merit only changes in the last `x` in `vx.x.x`. Only fully functional versions can lead with a non-zero number.
- Code: try to use layout and logic that is easy to read and is likely recommended by the class teacher. Add comments and annotations to the code because 1) the project will be graded on code readability 2) we will be asked questions about the code 3) we really want to learn how java projects work.