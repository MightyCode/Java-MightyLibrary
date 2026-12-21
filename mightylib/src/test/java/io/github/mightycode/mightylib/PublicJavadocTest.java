package io.github.mightycode.mightylib;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guard of the published Javadoc (docs/bonnes-pratiques.md, read from the sources: working directory of the tests =
 * folder of the module): every public type of a STABLE package, nested ones included (a member of an interface is
 * public), has a Javadoc comment right before its declaration (annotations allowed between them); every package-info
 * of an exported package has one; no Javadoc comment of an exported package nor of module-info.java names docs/ (the
 * documents of the developers of the engine, not shipped with the jar); no file of src/main names the first game made
 * with the engine (the library knows no game).
 */
class PublicJavadocTest {
    private static final Path SOURCES = Paths.get("src/main/java");
    // The first game made with the engine, never named by the library (its examples stay neutral)
    private static final String GAME_NAME = "historia";
    private static final Pattern STATUS = Pattern.compile("status\\s*=\\s*(?:API\\.Status\\.)?(\\w+)");
    private static final Pattern DECLARATION = Pattern.compile(
            "(?<![\\w.@])((?:(?:public|protected|private|static|final|abstract|strictfp)\\s+)*)"
                    + "(class|interface|enum|@\\s*interface)\\s+(\\w+)");

    @Test
    void publicTypesOfStablePackagesHaveTheirJavadoc() throws IOException {
        List<String> missing = new ArrayList<>();
        for (Path file : javaFiles()) {
            String status = packageStatus(file.getParent());
            if (!"STABLE".equals(status) || file.getFileName().toString().endsWith("-info.java"))
                continue;
            for (String type : UndocumentedPublicTypes(read(file)))
                missing.add(relative(file) + ": " + type);
        }

        assertTrue(missing.isEmpty(), "Public types of STABLE packages without a Javadoc comment (its role in one or "
                + "two sentences, for the user of the jar):\n" + String.join("\n", missing));
    }

    @Test
    void exportedPackagesHaveTheirJavadoc() throws IOException {
        List<String> missing = new ArrayList<>();
        for (Path info : packageInfos()) {
            String status = packageStatus(info.getParent());
            Source source = Source.of(read(info));
            if (status != null && !"INTERNAL".equals(status)
                    && !source.javadocBefore(source.annotationsStart(source.code.indexOf("package "))))
                missing.add(relative(info));
        }

        assertTrue(missing.isEmpty(), "package-info of exported packages without a Javadoc comment:\n"
                + String.join("\n", missing));
    }

    @Test
    void publishedJavadocNeverNamesTheDocsOfTheEngine() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path file : javaFiles()) {
            boolean moduleInfo = file.getFileName().toString().equals("module-info.java");
            String status = moduleInfo ? "STABLE" : packageStatus(file.getParent());
            if (status == null || "INTERNAL".equals(status))
                continue;
            for (int line : JavadocLinesNaming(read(file), "docs/"))
                found.add(relative(file) + ":" + line);
        }

        assertTrue(found.isEmpty(), "Javadoc comments of the exported packages that name docs/ (written for the "
                + "developers of the engine: a // comment, or the explanation itself):\n" + String.join("\n", found));
    }

    @Test
    void sourcesOfTheLibraryNeverNameTheGameItServesFirst() throws IOException {
        Path main = Paths.get("src/main");
        assertTrue(Files.isDirectory(main), "No sources at " + main.toAbsolutePath());
        List<String> found = new ArrayList<>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(main)) {
            files = walk.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
        for (Path file : files) {
            byte[] bytes = Files.readAllBytes(file);
            // A binary file (image, sound, font) is not read
            if (IsBinary(bytes))
                continue;
            String[] lines = new String(bytes, StandardCharsets.UTF_8).split("\n", -1);
            for (int i = 0; i < lines.length; ++i) {
                if (lines[i].toLowerCase(Locale.ROOT).contains(GAME_NAME))
                    found.add(main.relativize(file).toString().replace('\\', '/') + ":" + (i + 1));
            }
        }

        assertTrue(found.isEmpty(), "Sources of the library that name the game " + GAME_NAME + " (the engine knows no "
                + "game: a neutral example, mygame:, Player:takeKey()):\n" + String.join("\n", found));
    }

    private static boolean IsBinary(byte[] bytes) {
        for (byte b : bytes) {
            if (b == 0)
                return true;
        }
        return false;
    }

    // The scanner itself, on small sources

    @Test
    void scannerFindsTheUndocumentedPublicTypes() {
        String source = "package p;\n"
                + "/** Documented. */\n"
                + "@API(status = STABLE)\n"
                + "@SuppressWarnings(\"unused\") // why\n"
                + "public final class Documented {\n"
                + "    public static class NestedPublic {}\n"
                + "    /** Nested and documented. */\n"
                + "    public enum NestedDocumented { A }\n"
                + "    private static class NestedPrivate {}\n"
                + "    static class NestedPackagePrivate { public static class Hidden {} }\n"
                + "    void method() { class Local {} String s = \"class Fake {\"; Object o = Documented.class; }\n"
                + "    public interface Api { class ImplicitlyPublic {} }\n"
                + "}\n"
                + "/* Not Javadoc. */\n"
                + "class PackagePrivate {}\n"
                + "/* Not Javadoc. */\n"
                + "public interface Undocumented {}\n";

        assertEquals(List.of("Documented.NestedPublic", "Documented.Api", "Documented.Api.ImplicitlyPublic",
                "Undocumented"), UndocumentedPublicTypes(source));
    }

    @Test
    void scannerFindsTheJavadocLinesThatNameAText() {
        String source = "/**\n * See docs/later.md.\n */\n// docs/decisions.md in a line comment\n"
                + "/* docs/ in a block comment */\nclass A { String s = \"/** docs/ */\"; }\n";

        assertEquals(List.of(2), JavadocLinesNaming(source, "docs/"));
    }

    // Names (Outer.Inner) of the public types of a source without a Javadoc comment, in the order of the source
    static List<String> UndocumentedPublicTypes(String text) {
        Source source = Source.of(text);
        List<TypeDeclaration> types = new ArrayList<>();
        Matcher matcher = DECLARATION.matcher(source.code);
        while (matcher.find()) {
            int body = source.code.indexOf('{', matcher.end());
            if (body < 0)
                continue;
            TypeDeclaration type = new TypeDeclaration(matcher.group(3),
                    matcher.group(2).startsWith("@") ? "interface" : matcher.group(2),
                    matcher.group(1).contains("public"), matcher.start(), body, source.closing(body));
            type.enclosing = enclosing(types, type.start);
            // A local type (in a method) or a type of a hidden one is not published
            if (type.enclosing != null && source.depth(type.start) != source.depth(type.enclosing.body) + 1)
                continue;
            types.add(type);
        }

        List<String> missing = new ArrayList<>();
        for (TypeDeclaration type : types) {
            if (type.visible() && !source.javadocBefore(source.annotationsStart(type.start)))
                missing.add(type.name());
        }
        return missing;
    }

    // Lines (from 1) of the Javadoc comments that contain the text
    static List<Integer> JavadocLinesNaming(String text, String named) {
        Source source = Source.of(text);
        List<Integer> lines = new ArrayList<>();
        for (int[] comment : source.javadocs) {
            String body = text.substring(comment[0], comment[1]);
            for (int at = body.indexOf(named); at >= 0; at = body.indexOf(named, at + 1)) {
                int line = Source.lineOf(text, comment[0] + at);
                if (!lines.contains(line))
                    lines.add(line);
            }
        }
        return lines;
    }

    private static TypeDeclaration enclosing(List<TypeDeclaration> types, int position) {
        TypeDeclaration found = null;
        for (TypeDeclaration type : types) {
            if (type.body < position && position < type.end)
                found = type;
        }
        return found;
    }

    private static final class TypeDeclaration {
        final String simpleName;
        final String kind;
        final boolean declaredPublic;
        final int start;
        final int body;
        final int end;
        TypeDeclaration enclosing;

        TypeDeclaration(String simpleName, String kind, boolean declaredPublic, int start, int body, int end) {
            this.simpleName = simpleName;
            this.kind = kind;
            this.declaredPublic = declaredPublic;
            this.start = start;
            this.body = body;
            this.end = end;
        }

        boolean visible() {
            if (enclosing == null)
                return declaredPublic;
            return (declaredPublic || "interface".equals(enclosing.kind)) && enclosing.visible();
        }

        String name() {
            return enclosing == null ? simpleName : enclosing.name() + "." + simpleName;
        }
    }

    // A source with its comments and literals blanked (same length, same lines): what the regular expressions read
    private static final class Source {
        final String text;
        final String code;
        // [start, end) of the comments: all, and the Javadoc ones
        final List<int[]> comments = new ArrayList<>();
        final List<int[]> javadocs = new ArrayList<>();

        private Source(String text) {
            this.text = text;
            StringBuilder code = new StringBuilder(text);
            int i = 0;
            while (i < text.length()) {
                char c = text.charAt(i);
                int end;
                if (text.startsWith("//", i)) {
                    end = text.indexOf('\n', i);
                    end = end < 0 ? text.length() : end;
                    comments.add(new int[]{i, end});
                } else if (text.startsWith("/*", i)) {
                    end = text.indexOf("*/", i + 2);
                    end = end < 0 ? text.length() : end + 2;
                    int[] comment = {i, end};
                    comments.add(comment);
                    if (text.startsWith("/**", i) && !text.startsWith("/**/", i))
                        javadocs.add(comment);
                } else if (c == '"' || c == '\'') {
                    end = i + 1;
                    while (end < text.length() && text.charAt(end) != c && text.charAt(end) != '\n')
                        end += text.charAt(end) == '\\' ? 2 : 1;
                    end = Math.min(end + 1, text.length());
                } else {
                    i++;
                    continue;
                }
                for (int at = i; at < end; at++) {
                    if (text.charAt(at) != '\n')
                        code.setCharAt(at, ' ');
                }
                i = end;
            }
            this.code = code.toString();
        }

        static Source of(String text) {
            return new Source(text);
        }

        static int lineOf(String text, int position) {
            int line = 1;
            for (int at = 0; at < position; at++) {
                if (text.charAt(at) == '\n')
                    line++;
            }
            return line;
        }

        int depth(int position) {
            int depth = 0;
            for (int at = 0; at < position; at++) {
                char c = code.charAt(at);
                if (c == '{')
                    depth++;
                else if (c == '}')
                    depth--;
            }
            return depth;
        }

        // The brace that closes the one at open
        int closing(int open) {
            int depth = 0;
            for (int at = open; at < code.length(); at++) {
                char c = code.charAt(at);
                if (c == '{')
                    depth++;
                else if (c == '}' && --depth == 0)
                    return at;
            }
            return code.length();
        }

        // The start of the annotations right before position (position itself without any)
        int annotationsStart(int position) {
            int start = position;
            int at = skipSpacesBackward(position);
            while (at > 0) {
                int end = at;
                if (code.charAt(end - 1) == ')') {
                    int depth = 0;
                    while (end > 0) {
                        char c = code.charAt(--end);
                        if (c == ')')
                            depth++;
                        else if (c == '(' && --depth == 0)
                            break;
                    }
                    end = skipSpacesBackward(end);
                }
                int name = end;
                while (name > 0 && isNamePart(code.charAt(name - 1)))
                    name--;
                if (name == end || name == 0 || code.charAt(name - 1) != '@')
                    break;
                start = name - 1;
                at = skipSpacesBackward(start);
            }
            return start;
        }

        private static boolean isNamePart(char c) {
            return Character.isJavaIdentifierPart(c) || c == '.';
        }

        private int skipSpacesBackward(int position) {
            while (position > 0 && Character.isWhitespace(code.charAt(position - 1)))
                position--;
            return position;
        }

        // Whether the last block comment between the previous code and position is a Javadoc comment
        boolean javadocBefore(int position) {
            int from = skipSpacesBackward(position);
            int[] last = null;
            for (int[] comment : comments) {
                boolean block = text.startsWith("/*", comment[0]);
                if (block && comment[0] >= from && comment[1] <= position)
                    last = comment;
            }
            return last != null && javadocs.contains(last);
        }
    }

    private static List<Path> javaFiles() throws IOException {
        assertTrue(Files.isDirectory(SOURCES), "No sources at " + SOURCES.toAbsolutePath());
        try (Stream<Path> walk = Files.walk(SOURCES)) {
            return walk.filter(path -> path.toString().endsWith(".java")).sorted().collect(Collectors.toList());
        }
    }

    private static List<Path> packageInfos() throws IOException {
        return javaFiles().stream().filter(path -> path.getFileName().toString().equals("package-info.java"))
                .collect(Collectors.toList());
    }

    // The status of the package of a folder, from its package-info (null without one)
    private static String packageStatus(Path folder) throws IOException {
        Path info = folder.resolve("package-info.java");
        if (!Files.isRegularFile(info))
            return null;
        Matcher matcher = STATUS.matcher(read(info));
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static String relative(Path file) {
        return SOURCES.relativize(file).toString().replace('\\', '/');
    }
}
