package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

// From the content of a file, already checked and parsed (SaveContent), to the save of this version of the game and of
// its mods, or to what refuses it. Any thread; nothing changes on the disk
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

    // Name: of the save in the log. Bytes: what was parsed. Copy: it is the copy of the file. The save of the content is
    // changed and given: for one reading
    static SaveResult Read(String name, SaveContent content, byte[] bytes, boolean copy,
                           SaveDeclarations declarations) {
        GameSave save = content.save();
        // Also for the copy of a damaged file: an older save is never given in the place of a later one
        if (save == null)
            return LaterFormat(content.format());

        WarnOfSummary(name, save);
        // All of them before any code of the plugins
        SaveResult refusal = LaterSection(save, declarations);
        if (refusal != null)
            return refusal;

        // Before the steps: they give a section to every plugin, and may move what the save holds
        List<String> missing = MissingPlugins(save, declarations);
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
        return SaveResult.With(copy ? ESaveState.BACKUP : ESaveState.VALID, save, converted ? bytes : null,
                missing);
    }

    // The same without any code of the plugins: neither converted nor its objects read, so never FAILED
    static SlotEntry ReadSummary(String name, SaveContent content, boolean copy, SaveDeclarations declarations) {
        GameSave save = content.save();
        if (save == null)
            return SlotEntry.Of(name, LaterFormat(content.format()), null, List.of());

        WarnOfSummary(name, save);
        SaveResult refusal = LaterSection(save, declarations);
        return SlotEntry.Of(name, refusal != null ? refusal
                : SaveResult.With(copy ? ESaveState.BACKUP : ESaveState.VALID, save, null, List.of()), save.summary(),
                MissingPlugins(save, declarations));
    }

    // The sections that hold something and whose plugin is not there, sorted. An empty one says nothing to a player:
    // every plugin has its section. The save as it was read: its objects are not read yet
    private static List<String> MissingPlugins(GameSave save, SaveDeclarations declarations) {
        if (declarations == SaveDeclarations.UNKNOWN)
            return List.of();

        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, SaveSection> entry : save.sections().entrySet()) {
            SaveSection section = entry.getValue();
            if (!declarations.has(entry.getKey()) && !(section.values().isEmpty() && section.unread().isEmpty()))
                missing.add(entry.getKey());
        }
        Collections.sort(missing);
        return Collections.unmodifiableList(missing);
    }

    private static void WarnOfSummary(String name, GameSave save) {
        if (save.summary().problem() != null)
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The summary of the save " + name + " is read without what is wrong "
                    + "in it: " + save.summary().problem());
    }

    private static SaveResult LaterFormat(long format) {
        return SaveResult.Without(ESaveState.TOO_RECENT, null, "The format of the file is " + format
                + ", later than the one of this game (" + SaveFormat.CURRENT + ")");
    }

    // Null when no section is later than its plugin
    private static SaveResult LaterSection(GameSave save, SaveDeclarations declarations) {
        for (SaveDeclaration declaration : declarations.all()) {
            SaveSection section = save.sections().get(declaration.namespace());
            if (section != null && section.version() > declaration.version())
                return SaveResult.Without(ESaveState.TOO_RECENT, declaration.namespace(), "The section "
                        + declaration.namespace() + " is of the version " + section.version()
                        + ", later than the one of its plugin (" + declaration.version() + ")");
        }
        return null;
    }

    // True when Read would do steps on this content, a valid save
    static boolean IsToConvert(SaveContent content, SaveDeclarations declarations) {
        if (content.save() == null)
            return false;

        Map<String, SaveSection> sections = content.save().sections();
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
