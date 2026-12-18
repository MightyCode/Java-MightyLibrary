package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// Computed style of one element: starts from the parent (inherited properties) and the initial values (the others),
// receives the declarations from the lowest to the highest in the cascade (an invalid one is ignored, so the previous
// one stays), then resolves the lengths with its own font size and the references with the tree builder
final class SVGStyleBuilder {
    // Kind of a property name
    static final int HANDLED = 0;
    static final int SILENT = 1;
    // Ignored without report when "none" (or "normal"), reported otherwise
    static final int NONE_ONLY = 2;
    static final int UNKNOWN = 3;

    private static final Set<String> HANDLED_PROPERTIES = new HashSet<>(Arrays.asList(
            "fill", "fill-opacity", "fill-rule", "stroke", "stroke-opacity", "stroke-width", "stroke-linejoin",
            "stroke-linecap", "stroke-miterlimit", "stroke-dasharray", "stroke-dashoffset", "vector-effect",
            "color", "clip-path", "clip-rule", "paint-order", "opacity", "display", "visibility", "font-size",
            "stop-color", "stop-opacity"));

    // Without effect on what the tree describes: text (reported itself), rendering hints, filters (reported by
    // their element), editor properties
    private static final Set<String> SILENT_PROPERTIES = new HashSet<>(Arrays.asList(
            "font", "font-family", "font-weight", "font-style", "font-variant", "font-stretch", "font-size-adjust",
            "font-kerning", "font-feature-settings", "font-variation-settings", "font-variant-ligatures",
            "font-variant-caps", "font-variant-numeric", "font-variant-east-asian", "font-variant-alternates",
            "font-variant-position", "line-height", "letter-spacing", "word-spacing", "text-anchor", "text-align",
            "text-align-last", "text-decoration", "text-decoration-line", "text-decoration-style",
            "text-decoration-color", "text-transform", "text-indent", "text-orientation", "text-rendering",
            "writing-mode", "direction", "unicode-bidi", "dominant-baseline", "alignment-baseline", "baseline-shift",
            "white-space", "shape-inside", "shape-padding", "shape-margin", "inline-size", "shape-rendering",
            "color-rendering", "image-rendering", "color-interpolation", "color-interpolation-filters",
            "color-profile", "overflow", "isolation", "solid-color", "solid-opacity", "lighting-color",
            "flood-color", "flood-opacity", "enable-background", "cursor", "pointer-events", "clip",
            "glyph-orientation-horizontal", "glyph-orientation-vertical", "kerning"));

    private static final Set<String> NONE_ONLY_PROPERTIES = new HashSet<>(Arrays.asList(
            "filter", "mask", "marker", "marker-start", "marker-mid", "marker-end", "mix-blend-mode"));

    static int kind(String property) {
        if (HANDLED_PROPERTIES.contains(property))
            return HANDLED;
        if (SILENT_PROPERTIES.contains(property) || property.startsWith("-"))
            return SILENT;
        if (NONE_ONLY_PROPERTIES.contains(property))
            return NONE_ONLY;
        return UNKNOWN;
    }

    // A paint that refers to a gradient by its id, resolved by the tree builder
    static final class PaintReference {
        final String id;
        // Written after the reference: none, a color or currentColor; null when not written
        final SVGPaint fallback;

        PaintReference(String id, SVGPaint fallback) {
            this.id = id;
            this.fallback = fallback;
        }
    }

    // Resolution of the references (gradients, clip paths) by the tree builder
    interface IResolver {
        SVGPaint paint(PaintReference reference);

        SVGClipPath clipPath(String id);
    }

    private final SVGStyle parent;
    private final float viewportWidth, viewportHeight;
    private final SVGProblems problems;
    // Off when the element was already styled once (a copy of a <use>): its problems are already reported
    private final boolean report;

    // SVGPaint or PaintReference
    private Object fill;
    private float fillOpacity;
    private EFillRule fillRule;
    private Object stroke;
    private float strokeOpacity;
    // Float or SVGLength
    private Object strokeWidth;
    private EStrokeJoin join;
    private EStrokeCap cap;
    private float miterLimit;
    // float[] (resolved, null for none) or List<SVGLength>
    private Object dashArray;
    private Object dashOffset;
    private boolean nonScaling;
    private int color;
    // SVGClipPath (inherited by the keyword), String id or null
    private Object clipPath;
    private EFillRule clipRule;
    private boolean strokeBeforeFill;
    private float opacity;
    private boolean displayed;
    private boolean visible;
    private float fontSize;
    private int stopColor;
    private boolean stopCurrentColor;
    private float stopOpacity;
    // SVGStyle.DECLARED_* of the properties declared by this element
    private int declared;

    SVGStyleBuilder(SVGStyle parent, float viewportWidth, float viewportHeight, SVGProblems problems, boolean report) {
        this.parent = parent;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.problems = problems;
        this.report = report;
        SVGStyle initial = SVGStyle.INITIAL;
        for (String property : HANDLED_PROPERTIES)
            copy(property, isInherited(property) ? parent : initial);
    }

    private static boolean isInherited(String property) {
        switch (property) {
            case "opacity":
            case "display":
            case "clip-path":
            case "vector-effect":
            case "stop-color":
            case "stop-opacity":
                return false;
            default:
                return true;
        }
    }

    private void report(String problem) {
        if (report)
            problems.report(problem);
    }

    private void invalid(String property) {
        report("invalid value of " + property);
    }

    // The value of a property from a computed style
    private void copy(String property, SVGStyle from) {
        switch (property) {
            case "fill":
                fill = from.fill();
                break;
            case "fill-opacity":
                fillOpacity = from.fillOpacity();
                break;
            case "fill-rule":
                fillRule = from.fillRule();
                break;
            case "stroke":
                stroke = from.stroke();
                break;
            case "stroke-opacity":
                strokeOpacity = from.strokeOpacity();
                break;
            case "stroke-width":
                strokeWidth = from.strokeWidth();
                break;
            case "stroke-linejoin":
                join = from.strokeLineJoin();
                break;
            case "stroke-linecap":
                cap = from.strokeLineCap();
                break;
            case "stroke-miterlimit":
                miterLimit = from.strokeMiterLimit();
                break;
            case "stroke-dasharray":
                dashArray = from.dashed() ? from.dashArray() : null;
                break;
            case "stroke-dashoffset":
                dashOffset = from.strokeDashOffset();
                break;
            case "vector-effect":
                nonScaling = from.nonScalingStroke();
                break;
            case "color":
                color = from.color();
                break;
            case "clip-path":
                clipPath = from.clipPath();
                break;
            case "clip-rule":
                clipRule = from.clipRule();
                break;
            case "paint-order":
                strokeBeforeFill = from.strokeBeforeFill();
                break;
            case "opacity":
                opacity = from.opacity();
                break;
            case "display":
                displayed = from.displayed();
                break;
            case "visibility":
                visible = from.visible();
                break;
            case "font-size":
                fontSize = from.fontSize();
                break;
            case "stop-color":
                stopColor = from.stopColor();
                stopCurrentColor = false;
                break;
            case "stop-opacity":
                stopOpacity = from.stopOpacity();
                break;
            default:
                break;
        }
    }

    // One declaration of the cascade; ignored (and reported) when invalid
    void apply(String property, String rawValue) {
        int kind = kind(property);
        String value = rawValue.trim();
        if (kind == SILENT)
            return;
        if (kind == NONE_ONLY) {
            if (!value.equalsIgnoreCase("none") && !value.equalsIgnoreCase("normal"))
                report("property " + property);
            return;
        }
        if (kind == UNKNOWN) {
            report("property " + property);
            return;
        }
        String keyword = value.toLowerCase(Locale.ROOT);
        if (keyword.equals("inherit")) {
            copy(property, parent);
            declared &= ~declaredBit(property);
            return;
        }
        if (keyword.equals("initial")) {
            copy(property, SVGStyle.INITIAL);
            declared |= declaredBit(property);
            return;
        }
        if (keyword.equals("unset")) {
            copy(property, isInherited(property) ? parent : SVGStyle.INITIAL);
            declared &= ~declaredBit(property);
            return;
        }
        if (applyValue(property, value, keyword))
            declared |= declaredBit(property);
        else
            invalid(property);
    }

    // The bit of an inherited property an animation may change, 0 for the others
    private static int declaredBit(String property) {
        switch (property) {
            case "fill":
                return SVGStyle.DECLARED_FILL;
            case "stroke":
                return SVGStyle.DECLARED_STROKE;
            case "fill-opacity":
                return SVGStyle.DECLARED_FILL_OPACITY;
            case "stroke-opacity":
                return SVGStyle.DECLARED_STROKE_OPACITY;
            case "visibility":
                return SVGStyle.DECLARED_VISIBILITY;
            case "stroke-dashoffset":
                return SVGStyle.DECLARED_STROKE_DASHOFFSET;
            case "stroke-width":
                return SVGStyle.DECLARED_STROKE_WIDTH;
            case "stroke-dasharray":
                return SVGStyle.DECLARED_STROKE_DASHARRAY;
            default:
                return 0;
        }
    }

    private boolean applyValue(String property, String value, String keyword) {
        switch (property) {
            case "fill": {
                Object paint = paint(value, keyword);
                if (paint == null)
                    return false;
                fill = paint;
                return true;
            }
            case "stroke": {
                Object paint = paint(value, keyword);
                if (paint == null)
                    return false;
                stroke = paint;
                return true;
            }
            case "fill-opacity":
            case "stroke-opacity":
            case "opacity":
            case "stop-opacity": {
                float parsed = opacity(value);
                if (Float.isNaN(parsed))
                    return false;
                if (property.equals("fill-opacity"))
                    fillOpacity = parsed;
                else if (property.equals("stroke-opacity"))
                    strokeOpacity = parsed;
                else if (property.equals("opacity"))
                    opacity = parsed;
                else
                    stopOpacity = parsed;
                return true;
            }
            case "fill-rule":
            case "clip-rule": {
                EFillRule rule = keyword.equals("nonzero") ? EFillRule.NON_ZERO
                        : keyword.equals("evenodd") ? EFillRule.EVEN_ODD : null;
                if (rule == null)
                    return false;
                if (property.equals("fill-rule"))
                    fillRule = rule;
                else
                    clipRule = rule;
                return true;
            }
            case "stroke-width": {
                SVGLength length = SVGLength.parse(value);
                if (length == null || length.value < 0)
                    return false;
                strokeWidth = length;
                return true;
            }
            case "stroke-linejoin":
                switch (keyword) {
                    case "miter":
                        join = EStrokeJoin.MITER;
                        return true;
                    case "round":
                        join = EStrokeJoin.ROUND;
                        return true;
                    case "bevel":
                        join = EStrokeJoin.BEVEL;
                        return true;
                    case "miter-clip":
                    case "arcs":
                        report("stroke-linejoin " + keyword);
                        join = EStrokeJoin.MITER;
                        return true;
                    default:
                        return false;
                }
            case "stroke-linecap":
                switch (keyword) {
                    case "butt":
                        cap = EStrokeCap.BUTT;
                        return true;
                    case "round":
                        cap = EStrokeCap.ROUND;
                        return true;
                    case "square":
                        cap = EStrokeCap.SQUARE;
                        return true;
                    default:
                        return false;
                }
            case "stroke-miterlimit": {
                float limit = SVGValues.number(value);
                if (!(limit >= 1))
                    return false;
                miterLimit = limit;
                return true;
            }
            case "stroke-dasharray": {
                if (keyword.equals("none")) {
                    dashArray = null;
                    return true;
                }
                List<SVGLength> lengths = SVGValues.lengthList(value);
                if (lengths == null || lengths.isEmpty())
                    return false;
                for (SVGLength length : lengths) {
                    if (length.value < 0)
                        return false;
                }
                dashArray = lengths;
                return true;
            }
            case "stroke-dashoffset": {
                SVGLength length = SVGLength.parse(value);
                if (length == null)
                    return false;
                dashOffset = length;
                return true;
            }
            case "vector-effect":
                if (keyword.equals("none")) {
                    nonScaling = false;
                    return true;
                }
                if (keyword.equals("non-scaling-stroke")) {
                    nonScaling = true;
                    return true;
                }
                report("vector-effect " + keyword);
                return true;
            case "color": {
                long parsed = SVGColors.parse(value);
                if (parsed == SVGColors.INVALID)
                    return false;
                color = parsed == SVGColors.CURRENT_COLOR ? parent.color() : (int) parsed;
                return true;
            }
            case "stop-color": {
                long parsed = SVGColors.parse(value);
                if (parsed == SVGColors.INVALID)
                    return false;
                stopCurrentColor = parsed == SVGColors.CURRENT_COLOR;
                stopColor = stopCurrentColor ? 0 : (int) parsed;
                return true;
            }
            case "clip-path": {
                if (keyword.equals("none")) {
                    clipPath = null;
                    return true;
                }
                String id = urlId(value);
                if (id == null) {
                    report("clip-path " + (keyword.startsWith("url(") ? "to another file" : "shape"));
                    return true;
                }
                clipPath = id;
                return true;
            }
            case "paint-order": {
                if (keyword.equals("normal")) {
                    strokeBeforeFill = false;
                    return true;
                }
                int fillIndex = -1;
                int strokeIndex = -1;
                String[] parts = keyword.split("\\s+");
                for (int i = 0; i < parts.length; i++) {
                    if (parts[i].equals("fill"))
                        fillIndex = i;
                    else if (parts[i].equals("stroke"))
                        strokeIndex = i;
                    else if (!parts[i].equals("markers"))
                        return false;
                }
                // Missing ones follow in the default order: fill, stroke, markers
                strokeBeforeFill = strokeIndex >= 0 && (fillIndex < 0 || strokeIndex < fillIndex);
                return true;
            }
            case "display":
                displayed = !keyword.equals("none");
                return true;
            case "visibility":
                switch (keyword) {
                    case "visible":
                        visible = true;
                        return true;
                    case "hidden":
                    case "collapse":
                        visible = false;
                        return true;
                    default:
                        return false;
                }
            case "font-size":
                return fontSize(value, keyword);
            default:
                return false;
        }
    }

    // Opacity: a number or a percentage, clamped to [0, 1]; NaN when invalid
    private static float opacity(String value) {
        float result;
        String trimmed = value.trim();
        if (trimmed.endsWith("%"))
            result = SVGValues.number(trimmed.substring(0, trimmed.length() - 1)) / 100f;
        else
            result = SVGValues.number(trimmed);
        if (Float.isNaN(result))
            return Float.NaN;
        return Math.max(0, Math.min(1, result));
    }

    private boolean fontSize(String value, String keyword) {
        float parentSize = parent.fontSize();
        switch (keyword) {
            case "xx-small":
                fontSize = 9;
                return true;
            case "x-small":
                fontSize = 10;
                return true;
            case "small":
                fontSize = 13;
                return true;
            case "medium":
                fontSize = 16;
                return true;
            case "large":
                fontSize = 18;
                return true;
            case "x-large":
                fontSize = 24;
                return true;
            case "xx-large":
                fontSize = 32;
                return true;
            case "larger":
                fontSize = parentSize * 1.2f;
                return true;
            case "smaller":
                fontSize = parentSize / 1.2f;
                return true;
            default:
                break;
        }
        SVGLength length = SVGLength.parse(value);
        if (length == null || length.value < 0)
            return false;
        // em, ex and percentages of the font size of the parent
        if (length.unit == SVGLength.EUnit.PERCENT)
            fontSize = length.value / 100f * parentSize;
        else
            fontSize = length.toUser(SVGLength.AXIS_OTHER, viewportWidth, viewportHeight, parentSize);
        return true;
    }

    // none, a color, currentColor, or url(#id) followed by a fallback; null when invalid
    private Object paint(String value, String keyword) {
        if (keyword.equals("none"))
            return SVGPaint.NONE;
        if (keyword.startsWith("url(")) {
            int close = value.indexOf(')');
            if (close < 0)
                return null;
            String id = urlId(value.substring(0, close + 1));
            String rest = value.substring(close + 1).trim();
            SVGPaint fallback = null;
            if (!rest.isEmpty()) {
                Object parsed = paint(rest, rest.toLowerCase(Locale.ROOT));
                if (!(parsed instanceof SVGPaint))
                    return null;
                fallback = (SVGPaint) parsed;
            }
            if (id == null) {
                report("paint from another file");
                return fallback != null ? fallback : SVGPaint.NONE;
            }
            return new PaintReference(id, fallback);
        }
        if (keyword.equals("context-fill") || keyword.equals("context-stroke")) {
            report("paint " + keyword);
            return SVGPaint.NONE;
        }
        long parsed = SVGColors.parse(value);
        if (parsed == SVGColors.INVALID)
            return null;
        if (parsed == SVGColors.CURRENT_COLOR)
            return SVGPaint.CURRENT_COLOR;
        return SVGPaint.color((int) parsed);
    }

    // The id of "url(#id)" (quotes allowed), null when it is not a local reference
    static String urlId(String value) {
        String trimmed = value.trim();
        if (!trimmed.regionMatches(true, 0, "url(", 0, 4) || !trimmed.endsWith(")"))
            return null;
        String inner = trimmed.substring(4, trimmed.length() - 1).trim();
        if (inner.length() >= 2 && (inner.charAt(0) == '"' || inner.charAt(0) == '\'')
                && inner.charAt(inner.length() - 1) == inner.charAt(0))
            inner = inner.substring(1, inner.length() - 1).trim();
        if (inner.length() < 2 || inner.charAt(0) != '#')
            return null;
        return inner.substring(1);
    }

    // The fragment of an href ("#id"), null when it is not a local reference
    static String hrefId(String href) {
        if (href == null)
            return null;
        String trimmed = href.trim();
        if (trimmed.length() < 2 || trimmed.charAt(0) != '#')
            return null;
        return trimmed.substring(1);
    }

    float fontSize() {
        return fontSize;
    }

    int color() {
        return color;
    }

    // Color of a <stop>, its currentColor resolved with its color property
    int stopColor() {
        return stopCurrentColor ? color : stopColor;
    }

    float stopOpacity() {
        return stopOpacity;
    }

    SVGStyle build(IResolver resolver) {
        SVGPaint fillPaint = fill instanceof PaintReference ? resolver.paint((PaintReference) fill) : (SVGPaint) fill;
        SVGPaint strokePaint = stroke instanceof PaintReference ? resolver.paint((PaintReference) stroke)
                : (SVGPaint) stroke;
        SVGClipPath clip = clipPath instanceof String ? resolver.clipPath((String) clipPath) : (SVGClipPath) clipPath;
        return new SVGStyle(fillPaint, fillOpacity, fillRule, strokePaint, strokeOpacity, resolve(strokeWidth),
                join, cap, miterLimit, dashes(), resolve(dashOffset), nonScaling, color, clip, clipRule,
                strokeBeforeFill, opacity, displayed, visible, fontSize, stopColor(), stopOpacity, declared);
    }

    private float resolve(Object length) {
        if (length instanceof SVGLength)
            return ((SVGLength) length).toUser(SVGLength.AXIS_OTHER, viewportWidth, viewportHeight, fontSize);
        return (Float) length;
    }

    // Dash lengths in user units: none when they add up to 0, repeated once when their number is odd
    private float[] dashes() {
        if (!(dashArray instanceof List))
            return (float[]) dashArray;
        @SuppressWarnings("unchecked")
        List<SVGLength> lengths = (List<SVGLength>) dashArray;
        int count = lengths.size();
        float[] values = new float[count % 2 == 0 ? count : count * 2];
        float sum = 0;
        for (int i = 0; i < values.length; i++) {
            values[i] = lengths.get(i % count).toUser(SVGLength.AXIS_OTHER, viewportWidth, viewportHeight, fontSize);
            sum += values[i];
        }
        return sum > 0 ? values : null;
    }
}
