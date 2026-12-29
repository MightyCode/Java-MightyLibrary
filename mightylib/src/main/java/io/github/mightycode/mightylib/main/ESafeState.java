package io.github.mightycode.mightylib.main;

/** What {@link SafeFile#read()} found. */
public enum ESafeState {
    /** Neither the file nor its copy. */
    ABSENT,
    /** The file itself. */
    VALID,
    /** The file is damaged or missing: the content is the one of its copy, the valid version before the last write. */
    BACKUP,
    /** Something was there, but neither the file nor its copy is valid: no content. */
    DAMAGED
}
