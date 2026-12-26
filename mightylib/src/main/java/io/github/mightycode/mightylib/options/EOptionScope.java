package io.github.mightycode.mightylib.options;

/** Who the value of an option belongs to: each scope has its own files, to copy or leave out on another machine. */
public enum EOptionScope {
    /** The player, on any machine (volumes, subtitles): the folder options/player. */
    PLAYER("options/player/"),
    /** This machine only (brightness, resolution): the folder options/machine. */
    MACHINE("options/machine/");

    // In the folder of the player, with its last "/"
    final String folder;

    EOptionScope(String folder) {
        this.folder = folder;
    }
}
