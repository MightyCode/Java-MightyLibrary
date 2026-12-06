package io.github.mightycode.mightylib.resources.svg;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// The CSS of SVG files: declarations of a style attribute, rules of a <style> element whose selectors are a type,
// a class, an id, "*" or a compound of them ("rect.icon#a"), in lists ("a, b"). Combinators, pseudo-classes,
// attribute selectors and at-rules are reported and their rules dropped.
final class SVGCss {
    static final class Declaration {
        final String property;
        final String value;
        final boolean important;

        Declaration(String property, String value, boolean important) {
            this.property = property;
            this.value = value;
            this.important = important;
        }
    }

    static final class Selector {
        // null for any type
        final String type;
        final String id;
        final String[] classes;
        final int specificity;

        Selector(String type, String id, String[] classes) {
            this.type = type;
            this.id = id;
            this.classes = classes;
            this.specificity = (id != null ? 10000 : 0) + classes.length * 100 + (type != null ? 1 : 0);
        }

        boolean matches(SVGElement element) {
            if (type != null && !type.equals(element.name))
                return false;
            if (id != null && !id.equals(element.id()))
                return false;
            for (String c : classes) {
                if (!element.hasClass(c))
                    return false;
            }
            return true;
        }
    }

    static final class Rule {
        final Selector selector;
        final List<Declaration> declarations;
        // Position in the style sheets of the file: the later wins at equal specificity
        final int order;

        Rule(Selector selector, List<Declaration> declarations, int order) {
            this.selector = selector;
            this.declarations = declarations;
            this.order = order;
        }
    }

    private SVGCss() {
    }

    static String removeComments(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                if (end < 0)
                    break;
                i = end + 2;
                builder.append(' ');
            } else if (text.startsWith("<!--", i)) {
                i += 4;
            } else if (text.startsWith("-->", i)) {
                i += 3;
            } else {
                builder.append(text.charAt(i++));
            }
        }
        return builder.toString();
    }

    // Declarations "name: value [!important]" separated by ";" (outside parentheses and quotes)
    static List<Declaration> declarations(String text, SVGProblems problems) {
        List<Declaration> declarations = new ArrayList<>();
        String body = removeComments(text);
        int start = 0;
        int depth = 0;
        char quote = 0;
        for (int i = 0; i <= body.length(); i++) {
            char c = i < body.length() ? body.charAt(i) : ';';
            if (quote != 0) {
                if (c == quote)
                    quote = 0;
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth = Math.max(0, depth - 1);
            } else if (c == ';' && depth == 0) {
                declaration(body.substring(start, Math.min(i, body.length())), declarations, problems);
                start = i + 1;
            }
        }
        return declarations;
    }

    private static void declaration(String text, List<Declaration> declarations, SVGProblems problems) {
        String trimmed = text.trim();
        if (trimmed.isEmpty())
            return;
        int colon = trimmed.indexOf(':');
        if (colon <= 0) {
            problems.report("invalid CSS declaration");
            return;
        }
        String property = trimmed.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String value = trimmed.substring(colon + 1).trim();
        boolean important = false;
        int bang = value.lastIndexOf('!');
        if (bang >= 0 && value.substring(bang + 1).trim().equalsIgnoreCase("important")) {
            important = true;
            value = value.substring(0, bang).trim();
        }
        declarations.add(new Declaration(property, value, important));
    }

    // Rules of a style sheet; firstOrder numbers them after the rules of the previous sheets
    static List<Rule> sheet(String text, int firstOrder, SVGProblems problems) {
        List<Rule> rules = new ArrayList<>();
        String body = removeComments(text);
        int order = firstOrder;
        int i = 0;
        int length = body.length();
        while (i < length) {
            char c = body.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '@') {
                int nameEnd = i + 1;
                while (nameEnd < length && (Character.isLetterOrDigit(body.charAt(nameEnd)) || body.charAt(nameEnd) == '-'))
                    nameEnd++;
                problems.report("CSS @" + body.substring(i + 1, nameEnd));
                i = skipAtRule(body, nameEnd);
                continue;
            }
            int open = body.indexOf('{', i);
            if (open < 0) {
                problems.report("invalid CSS rule");
                break;
            }
            int close = body.indexOf('}', open + 1);
            if (close < 0)
                close = length;
            String prelude = body.substring(i, open);
            List<Declaration> declarations = declarations(body.substring(open + 1, close), problems);
            for (String part : prelude.split(",")) {
                Selector selector = selector(part.trim(), problems);
                if (selector != null)
                    rules.add(new Rule(selector, declarations, order++));
            }
            i = close + 1;
        }
        return rules;
    }

    // After the name of an at-rule: up to its ";" or the end of its block (nested blocks included)
    private static int skipAtRule(String body, int from) {
        int depth = 0;
        for (int i = from; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == ';' && depth == 0)
                return i + 1;
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth <= 0)
                    return i + 1;
            }
        }
        return body.length();
    }

    // A compound selector without combinator, null when not supported (reported)
    static Selector selector(String text, SVGProblems problems) {
        if (text.isEmpty()) {
            problems.report("invalid CSS selector");
            return null;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == '>' || c == '+' || c == '~') {
                problems.report("CSS selector with a combinator");
                return null;
            }
            if (c == ':') {
                problems.report("CSS pseudo-class");
                return null;
            }
            if (c == '[') {
                problems.report("CSS attribute selector");
                return null;
            }
        }
        String type = null;
        String id = null;
        List<String> classes = new ArrayList<>();
        int i = 0;
        if (text.charAt(0) == '*') {
            i = 1;
        } else if (isNameChar(text.charAt(0))) {
            int end = nameEnd(text, 0);
            type = text.substring(0, end);
            i = end;
        }
        while (i < text.length()) {
            char c = text.charAt(i);
            int end = nameEnd(text, i + 1);
            if ((c != '.' && c != '#') || end == i + 1) {
                problems.report("invalid CSS selector");
                return null;
            }
            String name = text.substring(i + 1, end);
            if (c == '.') {
                classes.add(name);
            } else if (id == null || id.equals(name)) {
                id = name;
            } else {
                // Two different ids: matches nothing
                return null;
            }
            i = end;
        }
        return new Selector(type, id, classes.toArray(new String[0]));
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '-' || c == '_' || c > 127;
    }

    private static int nameEnd(String text, int from) {
        int i = from;
        while (i < text.length() && isNameChar(text.charAt(i)))
            i++;
        return i;
    }
}
