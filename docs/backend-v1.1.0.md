# Backend design v1.1.0

UserService loads registered identities at startup. It looks up NetIDs without regard to case. New NetIDs are stored in lowercase. Existing users keep their NetID and admin flag when they sign in with an updated name. An unchanged sign-in needs no write.

ThreadService saves each replacement thread before updating its in-memory map. A signed-in user can reply, complete an open thread or delete a thread. Completion records the registered completer and time and keeps the original author. The creator can edit the reward on an open LOST thread. Type and tag filters match all selected tags.

StorageService reads numeric thread folders written by v0.3.0 and v1.0.0 as well as v1.1.0. It ignores obsolete deadline fields. Each new or updated thread uses format 1.1.0. Posts store a parent ID and an author-name snapshot. Older posts without that snapshot display their saved NetID. Attachment paths remain relative to the data root. Metadata is replaced atomically. Deletion first renames the thread folder, so a locked attachment cannot leave a partially deleted visible thread.
