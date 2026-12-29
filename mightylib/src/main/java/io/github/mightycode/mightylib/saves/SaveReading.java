package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.util.Map;

// From the content of a file, already checked (SaveFormat.CHECK), to the save of this version of the game and of its
// mods, or to what refuses it. Any thread; nothing changes on the disk
final class SaveReading {
    // The code of a plugin refused its section
    private static final class SectionException extends Exception {
        private static final long serialVersionUID = 1L;

        final String namespace;

        SectionException(String namespace, String message, Throwable cause) {
            super(message, cause);
            this.namespace = namespace;
        }
    }

    private SaveReading() {}

    // Name: of the save in the log. Copy: the content is the one of the copy of the file
    static SaveResult Read(String name, byte[] content, boolean copy, SaveDeclarations declarations) {
        JSONObject json = SaveFormat.Parse(content);
        long format = SaveFormat.Of(json);
        // Also for the copy of a damaged file: an older save is never given in the place of a later one
        if (format > SaveFormat.CURRENT)
            return SaveResult.Without(ESaveState.TOO_RECENT, null, "The format of the file is " + format
                    + ", later than the one of this game (" + SaveFormat.CURRENT + ")");

        GameSave save = GameSave.FromJson(json, declarations);
        if (save.summary().problem() != null)
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The summary of the save " + name + " is read without what is wrong "
                    + "in it: " + save.summary().problem());
        // All of them before any code of the plugins
        for (SaveDeclaration declaration : declarations.all()) {
            SaveSection section = save.sections().get(declaration.namespace());
            if (section != null && section.version() > declaration.version())
                return SaveResult.Without(ESaveState.TOO_RECENT, declaration.namespace(), "The section "
                        + declaration.namespace() + " is of the version " + section.version()
                        + ", later than the one of its plugin (" + declaration.version() + ")");
        }

        boolean converted = false;
        try {
            for (SaveDeclaration declaration : declarations.all())
                converted |= Upgrade(save, declaration);
            for (SaveDeclaration declaration : declarations.all())
                ReadObjects(save, declaration);
        } catch (SectionException e) {
            Logger.Error(Logger.CATEGORY_PLAYER_DATA, "The save " + name + " can't be read, its file stays as it is. "
                    + e.getMessage(), e.getCause());
            return SaveResult.Without(ESaveState.FAILED, e.namespace, e.getMessage());
        }
        return SaveResult.With(copy ? ESaveState.BACKUP : ESaveState.VALID, save, converted ? content : null);
    }

    // True when Read would do steps on this content, a valid save
    static boolean IsToConvert(byte[] content, SaveDeclarations declarations) {
        JSONObject json = SaveFormat.Parse(content);
        if (SaveFormat.Of(json) > SaveFormat.CURRENT)
            return false;

        Map<String, SaveSection> sections = GameSave.FromJson(json, declarations).sections();
        boolean older = false;
        for (SaveDeclaration declaration : declarations.all()) {
            SaveSection section = sections.get(declaration.namespace());
            if (section == null)
                continue;
            if (section.version() > declaration.version())
                return false;
            older |= section.version() < declaration.version();
        }
        return older;
    }

    // True when a step was done
    private static boolean Upgrade(GameSave save, SaveDeclaration declaration) throws SectionException {
        String namespace = declaration.namespace();
        // Absent, the one of a plugin added since: born in the version of the plugin. Written even if it stays empty, or
        // the next version of the plugin would not know that the states of the save are older than it
        SaveSection section = save.section(namespace);
        int first = section.version();
        for (int from = first; from < declaration.version(); from++) {
            try {
                declaration.upgrade(from).upgrade(new SaveUpgrade(namespace, section, save.states()));
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                throw new SectionException(namespace, "The conversion of the section " + namespace + " from the version "
                        + from + " to the next one failed: " + e, e);
            }
            section.setVersion(from + 1);
        }
        return first < declaration.version();
    }

    // All of them now: an object that can't be read is known in the menu, not in the middle of the game
    private static void ReadObjects(GameSave save, SaveDeclaration declaration) throws SectionException {
        SaveSection section = save.section(declaration.namespace());
        for (SavedObject<?> object : declaration.objects()) {
            if (!section.unread().containsKey(object.identifier().path()))
                continue;
            try {
                section.get(object);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                throw new SectionException(declaration.namespace(), Describe(e), e);
            }
        }
    }

    private static String Describe(Throwable failure) {
        return failure instanceof IllegalStateException && failure.getMessage() != null ? failure.getMessage()
                : failure.toString();
    }
}
