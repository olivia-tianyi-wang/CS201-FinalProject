# Frontend design v1.1.0

Main installs the Swing style and opens the NetID and name dialog. Cancel ends sign-in. A successful sign-in opens the browser for that user. Log Out closes the browser and its dialogs and returns to login.

The home window shows open threads in a responsive card grid. Apply Filters applies the selected type and tags. Cards show the item, location, status, tags and first readable image, with a placeholder when no image is available. LOST cards show the reward label when selected during creation. Selecting FOUND clears and disables the reward checkbox.

View Details shows the original description. Mark Completed credits the current user and removes the card from the home list. Delete asks for confirmation. Reply opens a separate dialog where comments are grouped by their top-level parent. Nested replies retain their actual target and display the author's saved name. Cancel clears the reply target and preserves the draft.
