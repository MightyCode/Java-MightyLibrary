package io.github.mightycode.mightylib.main;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** What a {@link SafeFile} held when it was read: its state and, for VALID and BACKUP, its content. Immutable. */
public final class SafeContent {
    private final ESafeState state;
    // Null for ABSENT and DAMAGED
    private final byte[] content;

    SafeContent(ESafeState state, byte[] content) {
        this.state = state;
        this.content = content;
    }

    public ESafeState state() {
        return state;
    }

    /** The content, copied at each call; empty for ABSENT and DAMAGED. */
    public Optional<byte[]> bytes() {
        return Optional.ofNullable(content).map(byte[]::clone);
    }

    /** The content as UTF-8 text; empty for ABSENT and DAMAGED. */
    public Optional<String> text() {
        return Optional.ofNullable(content).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
    }
}
