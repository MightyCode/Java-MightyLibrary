package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Reads one animation element (<animate>, <set>, <animateTransform>, <animateMotion>) into an SVGAnimation: its
// attribute among those supported, its timing (SMIL clock values, offsets, sync bases, indefinite), its values read in
// the type of the attribute, its calcMode, keyTimes, keySplines, keyPoints. What the renderer can't play is reported
// and the animation left out (null); an invalid timing attribute falls back to its default, reported.
final class SVGAnimationReader {
    static final Set<String> ELEMENTS = new HashSet<>(Arrays.asList(
            "animate", "set", "animateTransform", "animateMotion"));

    // Context of the tree builder: the path of the shape with this id for <mpath>, null when none
    interface IPaths {
        VectorPath pathOf(String id);
    }

    private static final Pattern SYNC_BASE = Pattern.compile("^(.+?)\\.(begin|end)\\s*(?:([+-])\\s*(.+))?$");
    private static final Pattern TIME_COUNT = Pattern.compile("^(\\d+(?:\\.\\d*)?|\\.\\d+)(h|min|s|ms)?$");

    private final SVGProblems problems;
    private final float viewportWidth, viewportHeight;
    private final IPaths paths;

    SVGAnimationReader(SVGProblems problems, float viewportWidth, float viewportHeight, IPaths paths) {
        this.problems = problems;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.paths = paths;
    }

    static boolean isAnimation(String name) {
        return ELEMENTS.contains(name);
    }

    // The attribute an animation element changes, null (reported) when not supported
    ESVGAnimatedAttribute attribute(SVGElement element) {
        if (element.name.equals("animateMotion"))
            return ESVGAnimatedAttribute.MOTION;
        String name = element.attribute("attributeName");
        if (name == null || name.trim().isEmpty()) {
            problems.report("animation without attributeName");
            return null;
        }
        name = name.trim();
        if (element.name.equals("animateTransform")) {
            if (name.equals("transform"))
                return ESVGAnimatedAttribute.TRANSFORM;
            if (name.equals("gradientTransform"))
                return ESVGAnimatedAttribute.GRADIENT_TRANSFORM;
            problems.report("animated attribute " + name);
            return null;
        }
        switch (name) {
            case "stroke-width":
                return ESVGAnimatedAttribute.STROKE_WIDTH;
            case "stroke-dasharray":
                return ESVGAnimatedAttribute.STROKE_DASHARRAY;
            case "d":
            case "points":
                return ESVGAnimatedAttribute.PATH;
            case "cx":
                return ESVGAnimatedAttribute.CX;
            case "cy":
                return ESVGAnimatedAttribute.CY;
            case "r":
                return ESVGAnimatedAttribute.R;
            case "rx":
                return ESVGAnimatedAttribute.RX;
            case "ry":
                return ESVGAnimatedAttribute.RY;
            case "x":
                return ESVGAnimatedAttribute.X;
            case "y":
                return ESVGAnimatedAttribute.Y;
            case "width":
                return ESVGAnimatedAttribute.WIDTH;
            case "height":
                return ESVGAnimatedAttribute.HEIGHT;
            case "x1":
                return ESVGAnimatedAttribute.X1;
            case "y1":
                return ESVGAnimatedAttribute.Y1;
            case "x2":
                return ESVGAnimatedAttribute.X2;
            case "y2":
                return ESVGAnimatedAttribute.Y2;
            case "fx":
                return ESVGAnimatedAttribute.FX;
            case "fy":
                return ESVGAnimatedAttribute.FY;
            case "stop-color":
                return ESVGAnimatedAttribute.STOP_COLOR;
            case "stop-opacity":
                return ESVGAnimatedAttribute.STOP_OPACITY;
            case "offset":
                return ESVGAnimatedAttribute.STOP_OFFSET;
            case "opacity":
                return ESVGAnimatedAttribute.OPACITY;
            case "fill-opacity":
                return ESVGAnimatedAttribute.FILL_OPACITY;
            case "stroke-opacity":
                return ESVGAnimatedAttribute.STROKE_OPACITY;
            case "fill":
                return ESVGAnimatedAttribute.FILL;
            case "stroke":
                return ESVGAnimatedAttribute.STROKE;
            case "stroke-dashoffset":
                return ESVGAnimatedAttribute.STROKE_DASHOFFSET;
            case "visibility":
                return ESVGAnimatedAttribute.VISIBILITY;
            case "display":
                return ESVGAnimatedAttribute.DISPLAY;
            default:
                problems.report("animated attribute " + name);
                return null;
        }
    }

    // The animation of a target whose lengths are in user units and whose points, if any, are not closed
    SVGAnimation read(SVGElement element, ESVGAnimatedAttribute attribute, SVGStyle targetStyle) {
        return read(element, attribute, targetStyle, false, false);
    }

    /*
     * The animation of an element whose attribute is supported (attribute(element)), its target style giving
     * currentColor and the font size of its lengths; fractions: the lengths of the target are fractions of a
     * bounding box (a gradient in objectBoundingBox units); closed: its points make a closed path (a polygon). null
     * (reported) when its values can't be played
     */
    SVGAnimation read(SVGElement element, ESVGAnimatedAttribute attribute, SVGStyle targetStyle, boolean fractions,
                      boolean closed) {
        ESVGAnimationType type = type(element.name);
        for (String ignored : new String[]{"min", "max"}) {
            if (element.attribute(ignored) != null)
                problems.report("animation attribute " + ignored);
        }
        SVGTiming timing = timing(element, type);
        boolean transforms = attribute == ESVGAnimatedAttribute.TRANSFORM
                || attribute == ESVGAnimatedAttribute.GRADIENT_TRANSFORM;
        ESVGTransformType transformType = transforms ? transformType(element) : null;
        if (transforms && transformType == null)
            return invalid();
        if (attribute == ESVGAnimatedAttribute.STROKE_DASHARRAY || attribute == ESVGAnimatedAttribute.PATH)
            return readLists(element, type, attribute, timing, targetStyle, closed);

        VectorPath motionPath = null;
        ESVGMotionRotate rotate = ESVGMotionRotate.ANGLE;
        float angle = 0;
        if (type == ESVGAnimationType.MOTION) {
            motionPath = motionPath(element);
            if (motionPath == INVALID_PATH)
                return invalid();
            String rotateText = element.attribute("rotate");
            if (rotateText != null) {
                String trimmed = rotateText.trim();
                if (trimmed.equals("auto")) {
                    rotate = ESVGMotionRotate.AUTO;
                } else if (trimmed.equals("auto-reverse")) {
                    rotate = ESVGMotionRotate.AUTO_REVERSE;
                } else {
                    angle = SVGValues.number(trimmed);
                    if (Float.isNaN(angle)) {
                        problems.report("invalid value of rotate");
                        angle = 0;
                    }
                }
            }
        }

        // Values: values, else from/to/by; a motion along a path has none
        ESVGValueMode mode = ESVGValueMode.VALUES;
        float[] values;
        boolean additive = "sum".equals(trim(element.attribute("additive")));
        Context context = new Context(attribute, transformType, targetStyle, fractions);
        if (motionPath != null) {
            values = new float[0];
        } else if (type == ESVGAnimationType.SET) {
            values = context.value(element.attribute("to"));
            if (values == null)
                return element.attribute("to") == null ? noValues() : invalid();
        } else if (element.attribute("values") != null) {
            values = context.list(element.attribute("values"));
            if (values == null)
                return invalid();
        } else {
            String from = element.attribute("from");
            String to = element.attribute("to");
            String by = element.attribute("by");
            if (to != null) {
                float[] toValue = context.value(to);
                float[] fromValue = from == null ? null : context.value(from);
                if (toValue == null || (from != null && fromValue == null))
                    return invalid();
                if (from == null) {
                    mode = ESVGValueMode.TO;
                    values = toValue;
                } else {
                    values = concat(fromValue, toValue);
                }
            } else if (by != null) {
                float[] byValue = context.value(by);
                float[] fromValue = from == null ? null : context.value(from);
                if (byValue == null || (from != null && fromValue == null) || !summable(attribute, byValue)
                        || (fromValue != null && !summable(attribute, fromValue)))
                    return invalid();
                if (from == null) {
                    // A by animation adds to the value below: 0, then by
                    mode = ESVGValueMode.BY;
                    additive = true;
                    values = concat(new float[byValue.length], byValue);
                } else {
                    float[] sum = new float[byValue.length];
                    for (int i = 0; i < sum.length; i++)
                        sum[i] = fromValue[i] + byValue[i];
                    values = concat(fromValue, sum);
                }
            } else {
                return noValues();
            }
        }

        // keyPoints are fractions of a path: a motion between values follows the polyline of its values (SVG)
        if (type == ESVGAnimationType.MOTION && motionPath == null && element.attribute("keyPoints") != null) {
            if (mode != ESVGValueMode.VALUES)
                return invalid();
            VectorPath.Builder polyline = new VectorPath.Builder();
            polyline.moveTo(values[0], values[1]);
            for (int i = 2; i + 1 < values.length; i += 2)
                polyline.lineTo(values[i], values[i + 1]);
            motionPath = polyline.build();
        }
        // SMIL ignores additive for a to animation: it already starts from the value below
        if (mode == ESVGValueMode.TO)
            additive = false;
        ESVGCalcMode calcMode = calcMode(element, type, attribute, values);
        // A to animation goes from the value below to its value: two points
        int pointCount = motionPath != null ? motionPath.commandCount()
                : mode == ESVGValueMode.TO ? 2 : values.length / attribute.stride();
        float[] keyPoints = new float[0];
        if (type == ESVGAnimationType.MOTION && element.attribute("keyPoints") != null) {
            keyPoints = keyList(element.attribute("keyPoints"));
            if (keyPoints == null || !inUnit(keyPoints))
                return invalid();
            pointCount = keyPoints.length;
        }
        float[] keyTimes = new float[0];
        if (element.attribute("keyTimes") != null && calcMode != ESVGCalcMode.PACED) {
            keyTimes = keyList(element.attribute("keyTimes"));
            if (keyTimes == null || !validKeyTimes(keyTimes, pointCount, calcMode))
                return invalid();
        }
        if (keyPoints.length > 0 && keyTimes.length != keyPoints.length && calcMode != ESVGCalcMode.PACED)
            return invalid();
        float[] keySplines = new float[0];
        if (calcMode == ESVGCalcMode.SPLINE) {
            int intervals = (keyTimes.length > 0 ? keyTimes.length : pointCount) - 1;
            keySplines = keySplines(element.attribute("keySplines"));
            if (keySplines == null || intervals < 1 || keySplines.length != intervals * 4)
                return invalid();
        }
        boolean accumulate = "sum".equals(trim(element.attribute("accumulate")));
        if (attribute.discreteOnly() || type == ESVGAnimationType.SET) {
            additive = false;
            accumulate = false;
        }
        return new SVGAnimation(type, element.id(), attribute, timing, mode, values, null, null, transformType,
                calcMode, keyTimes, keySplines, keyPoints, additive, accumulate, motionPath, rotate, angle);
    }

    /*
     * An animation whose values are lists of any length (stroke-dasharray) or paths (d, points): never added to the
     * value below (by is invalid); interpolated only between values of the same shape (lists of the same length,
     * paths of the same commands one by one), discrete otherwise, as SVG says; paced has no distance: linear, reported
     */
    private SVGAnimation readLists(SVGElement element, ESVGAnimationType type, ESVGAnimatedAttribute attribute,
                                   SVGTiming timing, SVGStyle style, boolean closed) {
        boolean path = attribute == ESVGAnimatedAttribute.PATH;
        ESVGValueMode mode = ESVGValueMode.VALUES;
        String[] texts;
        String to = element.attribute("to");
        if (type == ESVGAnimationType.SET) {
            if (to == null)
                return noValues();
            texts = new String[]{to};
        } else if (element.attribute("values") != null) {
            String[] parts = element.attribute("values").split(";", -1);
            int count = parts.length;
            if (count > 1 && parts[count - 1].trim().isEmpty())
                count--;
            texts = Arrays.copyOf(parts, count);
        } else if (to != null) {
            String from = element.attribute("from");
            if (from == null) {
                mode = ESVGValueMode.TO;
                texts = new String[]{to};
            } else {
                texts = new String[]{from, to};
            }
        } else {
            return element.attribute("by") != null ? invalid() : noValues();
        }

        int count = texts.length;
        VectorPath[] paths = path ? new VectorPath[count] : null;
        float[][] lists = path ? null : new float[count][];
        boolean points = path && "points".equals(trim(element.attribute("attributeName")));
        boolean sameShape = true;
        for (int i = 0; i < count; i++) {
            if (path) {
                paths[i] = points ? SVGBasicShapes.points(texts[i], closed, problems) : pathData(texts[i]);
                if (paths[i] == null)
                    return invalid();
                sameShape &= i == 0 || SameCommands(paths[i - 1], paths[i]);
            } else {
                lists[i] = dashes(texts[i], style);
                if (lists[i] == null)
                    return invalid();
                sameShape &= i == 0 || lists[i - 1].length == lists[i].length;
            }
        }
        float[] values = new float[0];
        int[] starts = null;
        if (!path) {
            starts = new int[count + 1];
            for (int i = 0; i < count; i++)
                starts[i + 1] = starts[i] + lists[i].length;
            values = new float[starts[count]];
            for (int i = 0; i < count; i++)
                System.arraycopy(lists[i], 0, values, starts[i], lists[i].length);
        }

        ESVGCalcMode calcMode = calcMode(element, type, attribute, new float[0]);
        if (calcMode == ESVGCalcMode.PACED) {
            problems.report(path ? "paced animation of a path, made linear" : "paced animation of dashes, made linear");
            calcMode = ESVGCalcMode.LINEAR;
        }
        if (!sameShape)
            calcMode = ESVGCalcMode.DISCRETE;
        int pointCount = mode == ESVGValueMode.TO ? 2 : count;
        float[] keyTimes = new float[0];
        if (element.attribute("keyTimes") != null) {
            keyTimes = keyList(element.attribute("keyTimes"));
            if (keyTimes == null || !validKeyTimes(keyTimes, pointCount, calcMode))
                return invalid();
        }
        float[] keySplines = new float[0];
        if (calcMode == ESVGCalcMode.SPLINE) {
            int intervals = (keyTimes.length > 0 ? keyTimes.length : pointCount) - 1;
            keySplines = keySplines(element.attribute("keySplines"));
            if (keySplines == null || intervals < 1 || keySplines.length != intervals * 4)
                return invalid();
        }
        return new SVGAnimation(type, element.id(), attribute, timing, mode, values, starts, paths, null, calcMode,
                keyTimes, keySplines, new float[0], false, false, null, ESVGMotionRotate.ANGLE, 0);
    }

    // The path of path data (empty for none or nothing), null when invalid
    private static VectorPath pathData(String text) {
        String data = text.trim();
        if (data.isEmpty() || data.equals("none"))
            return VectorPath.EMPTY;
        VectorPath.Builder builder = new VectorPath.Builder();
        return SVGPathParser.parse(data, builder) ? builder.build() : null;
    }

    // True when two paths have the same commands one by one: their coordinates can be interpolated
    static boolean SameCommands(VectorPath a, VectorPath b) {
        if (a.commandCount() != b.commandCount())
            return false;
        for (int i = 0; i < a.commandCount(); i++) {
            if (a.command(i) != b.command(i))
                return false;
        }
        return true;
    }

    /*
     * The dashes of a stroke-dasharray in user units: an odd list written twice, empty for none or for lengths that
     * are all 0 (no dashes), null when invalid
     */
    private float[] dashes(String text, SVGStyle style) {
        String value = text.trim();
        if (value.equals("none"))
            return new float[0];
        List<SVGLength> lengths = SVGValues.lengthList(value);
        if (lengths == null || lengths.isEmpty())
            return null;
        int count = lengths.size();
        float[] dashes = new float[count % 2 == 0 ? count : count * 2];
        float sum = 0;
        for (int i = 0; i < dashes.length; i++) {
            dashes[i] = lengths.get(i % count).toUser(SVGLength.AXIS_OTHER, viewportWidth, viewportHeight,
                    style.fontSize());
            if (dashes[i] < 0)
                return null;
            sum += dashes[i];
        }
        return sum > 0 ? dashes : new float[0];
    }

    private SVGAnimation invalid() {
        problems.report("invalid animation value");
        return null;
    }

    private SVGAnimation noValues() {
        problems.report("animation without values");
        return null;
    }

    private static ESVGAnimationType type(String name) {
        switch (name) {
            case "set":
                return ESVGAnimationType.SET;
            case "animateTransform":
                return ESVGAnimationType.TRANSFORM;
            case "animateMotion":
                return ESVGAnimationType.MOTION;
            default:
                return ESVGAnimationType.ANIMATE;
        }
    }

    private static String trim(String text) {
        return text == null ? null : text.trim();
    }

    private static float[] concat(float[] a, float[] b) {
        float[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    // A value that can be added: not a keyword, not none
    private static boolean summable(ESVGAnimatedAttribute attribute, float[] value) {
        if (attribute.discreteOnly())
            return false;
        for (float v : value) {
            if (Float.isNaN(v))
                return false;
        }
        return true;
    }

    // ---- Timing ----

    private SVGTiming timing(SVGElement element, ESVGAnimationType type) {
        List<SVGTimeCondition> begins = conditions(element.attribute("begin"), "begin");
        if (begins.isEmpty())
            begins.add(element.attribute("begin") == null ? SVGTimeCondition.offset(0) : SVGTimeCondition.INDEFINITE);
        List<SVGTimeCondition> ends = conditions(element.attribute("end"), "end");

        float duration = Float.POSITIVE_INFINITY;
        String durText = trim(element.attribute("dur"));
        if (durText != null && !durText.equals("indefinite") && !durText.equals("media")) {
            float parsed = clock(durText);
            if (parsed > 0)
                duration = parsed;
            else
                problems.report("invalid value of dur");
        }
        float repeatCount = Float.NaN;
        String countText = trim(element.attribute("repeatCount"));
        if (countText != null) {
            if (countText.equals("indefinite")) {
                repeatCount = Float.POSITIVE_INFINITY;
            } else {
                float parsed = SVGValues.number(countText);
                if (parsed > 0)
                    repeatCount = parsed;
                else
                    problems.report("invalid value of repeatCount");
            }
        }
        float repeatDuration = Float.NaN;
        String repeatDurText = trim(element.attribute("repeatDur"));
        if (repeatDurText != null) {
            if (repeatDurText.equals("indefinite")) {
                repeatDuration = Float.POSITIVE_INFINITY;
            } else {
                float parsed = clock(repeatDurText);
                if (parsed > 0)
                    repeatDuration = parsed;
                else
                    problems.report("invalid value of repeatDur");
            }
        }
        ESVGRestart restart = ESVGRestart.ALWAYS;
        String restartText = trim(element.attribute("restart"));
        if (restartText != null) {
            if (restartText.equals("never"))
                restart = ESVGRestart.NEVER;
            else if (restartText.equals("whenNotActive"))
                restart = ESVGRestart.WHEN_NOT_ACTIVE;
            else if (!restartText.equals("always"))
                problems.report("invalid value of restart");
        }
        String fillText = trim(element.attribute("fill"));
        boolean freeze = "freeze".equals(fillText);
        if (fillText != null && !freeze && !fillText.equals("remove"))
            problems.report("invalid value of fill");
        return new SVGTiming(begins, ends, duration, repeatCount, repeatDuration, restart, freeze);
    }

    // The begin or end times of a list separated by ";": invalid ones reported and left out
    private List<SVGTimeCondition> conditions(String text, String attribute) {
        List<SVGTimeCondition> conditions = new ArrayList<>();
        if (text == null)
            return conditions;
        for (String part : text.split(";")) {
            String item = part.trim();
            if (item.isEmpty())
                continue;
            SVGTimeCondition condition = condition(item, attribute);
            if (condition != null)
                conditions.add(condition);
        }
        return conditions;
    }

    private SVGTimeCondition condition(String item, String attribute) {
        if (item.equals("indefinite"))
            return SVGTimeCondition.INDEFINITE;
        float offset = offset(item);
        if (!Float.isNaN(offset))
            return SVGTimeCondition.offset(offset);
        if (item.startsWith("wallclock(") || item.startsWith("accessKey(")) {
            problems.report(item.substring(0, item.indexOf('(')) + " " + attribute + ", made indefinite");
            return SVGTimeCondition.INDEFINITE;
        }
        Matcher sync = SYNC_BASE.matcher(item);
        if (sync.matches()) {
            float syncOffset = 0;
            if (sync.group(3) != null) {
                syncOffset = clock(sync.group(4).trim());
                if (Float.isNaN(syncOffset)) {
                    problems.report("invalid value of " + attribute);
                    return null;
                }
                if (sync.group(3).equals("-"))
                    syncOffset = -syncOffset;
            }
            ESVGTimeBase base = sync.group(2).equals("begin") ? ESVGTimeBase.BEGIN_OF : ESVGTimeBase.END_OF;
            return new SVGTimeCondition(base, sync.group(1).trim(), syncOffset);
        }
        // An event (click, mouseover, id.click, id.repeat(2)...): never given by the file, the game begins it
        if (Character.isLetter(item.charAt(0)) || item.indexOf('.') > 0) {
            problems.report("event " + attribute + ", made indefinite");
            return SVGTimeCondition.INDEFINITE;
        }
        problems.report("invalid value of " + attribute);
        return null;
    }

    // An offset: a clock value with an optional sign, NaN when it is not one
    static float offset(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty())
            return Float.NaN;
        char sign = trimmed.charAt(0);
        if (sign == '+' || sign == '-') {
            float value = clock(trimmed.substring(1).trim());
            return sign == '-' ? -value : value;
        }
        return clock(trimmed);
    }

    /*
     * A SMIL clock value in seconds, NaN when invalid: full ("01:02:03.5") or partial ("02:03.5") clock, or a time
     * count with an optional metric ("2", "1.5s", "500ms", "2min", "1h")
     */
    static float clock(String text) {
        if (text == null)
            return Float.NaN;
        String trimmed = text.trim();
        if (trimmed.indexOf(':') >= 0) {
            String[] parts = trimmed.split(":", -1);
            if (parts.length < 2 || parts.length > 3)
                return Float.NaN;
            double seconds = 0;
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                boolean last = i == parts.length - 1;
                if (part.isEmpty() || (!last && !part.chars().allMatch(Character::isDigit)))
                    return Float.NaN;
                double value;
                try {
                    value = Double.parseDouble(part);
                } catch (NumberFormatException e) {
                    return Float.NaN;
                }
                if (last && (!Character.isDigit(part.charAt(0)) || part.contains("e") || part.contains("E")))
                    return Float.NaN;
                seconds = seconds * 60 + value;
            }
            return (float) seconds;
        }
        Matcher matcher = TIME_COUNT.matcher(trimmed);
        if (!matcher.matches())
            return Float.NaN;
        double value = Double.parseDouble(matcher.group(1));
        String metric = matcher.group(2);
        if (metric == null || metric.equals("s"))
            return (float) value;
        switch (metric) {
            case "h":
                return (float) (value * 3600);
            case "min":
                return (float) (value * 60);
            default:
                return (float) (value / 1000);
        }
    }

    // ---- Values ----

    private ESVGTransformType transformType(SVGElement element) {
        String text = trim(element.attribute("type"));
        if (text == null)
            return ESVGTransformType.TRANSLATE;
        switch (text) {
            case "translate":
                return ESVGTransformType.TRANSLATE;
            case "scale":
                return ESVGTransformType.SCALE;
            case "rotate":
                return ESVGTransformType.ROTATE;
            case "skewX":
                return ESVGTransformType.SKEW_X;
            case "skewY":
                return ESVGTransformType.SKEW_Y;
            default:
                return null;
        }
    }

    // Marks an invalid path (distinct from no path)
    private static final VectorPath INVALID_PATH = new VectorPath.Builder().moveTo(0, 0).build();

    // The path of a motion: <mpath> first, then the path attribute; null when none, INVALID_PATH when invalid
    private VectorPath motionPath(SVGElement element) {
        for (SVGElement child : element.children) {
            if (!child.name.equals("mpath"))
                continue;
            String id = SVGStyleBuilder.hrefId(child.href());
            VectorPath path = id == null ? null : paths.pathOf(id);
            return path == null || path.isEmpty() ? INVALID_PATH : path;
        }
        String data = element.attribute("path");
        if (data == null)
            return null;
        VectorPath.Builder builder = new VectorPath.Builder();
        if (!SVGPathParser.parse(data, builder))
            return INVALID_PATH;
        VectorPath path = builder.build();
        return path.isEmpty() ? INVALID_PATH : path;
    }

    private ESVGCalcMode calcMode(SVGElement element, ESVGAnimationType type, ESVGAnimatedAttribute attribute,
                                  float[] values) {
        ESVGCalcMode mode = type == ESVGAnimationType.MOTION ? ESVGCalcMode.PACED : ESVGCalcMode.LINEAR;
        String text = trim(element.attribute("calcMode"));
        if (text != null) {
            switch (text) {
                case "discrete":
                    mode = ESVGCalcMode.DISCRETE;
                    break;
                case "linear":
                    mode = ESVGCalcMode.LINEAR;
                    break;
                case "paced":
                    mode = ESVGCalcMode.PACED;
                    break;
                case "spline":
                    mode = ESVGCalcMode.SPLINE;
                    break;
                default:
                    problems.report("invalid value of calcMode");
                    break;
            }
        }
        if (type == ESVGAnimationType.SET || attribute.discreteOnly())
            return ESVGCalcMode.DISCRETE;
        // A value that can't be interpolated (a paint none) makes the whole animation discrete, as in SMIL
        for (float value : values) {
            if (Float.isNaN(value))
                return ESVGCalcMode.DISCRETE;
        }
        return mode;
    }

    // Numbers separated by ";" (a last ";" allowed), null when invalid
    private static float[] keyList(String text) {
        String[] parts = text.split(";", -1);
        int count = parts.length;
        if (count > 1 && parts[count - 1].trim().isEmpty())
            count--;
        float[] values = new float[count];
        for (int i = 0; i < count; i++) {
            values[i] = SVGValues.number(parts[i]);
            if (Float.isNaN(values[i]))
                return null;
        }
        return values;
    }

    private static boolean inUnit(float[] values) {
        for (float value : values) {
            if (value < 0 || value > 1)
                return false;
        }
        return true;
    }

    // As many as the values, increasing from 0; ending at 1 unless discrete
    private static boolean validKeyTimes(float[] keyTimes, int count, ESVGCalcMode mode) {
        if (keyTimes.length != count || count == 0 || keyTimes[0] != 0)
            return false;
        for (int i = 1; i < count; i++) {
            if (keyTimes[i] < keyTimes[i - 1])
                return false;
        }
        if (keyTimes[count - 1] > 1)
            return false;
        return mode == ESVGCalcMode.DISCRETE || keyTimes[count - 1] == 1 || count == 1;
    }

    // Four numbers in [0, 1] by curve, the curves separated by ";"; null when invalid
    private static float[] keySplines(String text) {
        if (text == null)
            return null;
        String[] parts = text.split(";", -1);
        int count = parts.length;
        if (count > 1 && parts[count - 1].trim().isEmpty())
            count--;
        float[] values = new float[count * 4];
        for (int i = 0; i < count; i++) {
            float[] curve = SVGValues.numberList(parts[i]);
            if (curve == null || curve.length != 4 || !inUnit(curve))
                return null;
            System.arraycopy(curve, 0, values, i * 4, 4);
        }
        return values;
    }

    // Reads the values of one attribute
    private final class Context {
        final ESVGAnimatedAttribute attribute;
        final ESVGTransformType transformType;
        final SVGStyle style;
        final boolean fractions;

        Context(ESVGAnimatedAttribute attribute, ESVGTransformType transformType, SVGStyle style, boolean fractions) {
            this.attribute = attribute;
            this.transformType = transformType;
            this.style = style;
            this.fractions = fractions;
        }

        // The values of a list separated by ";" (a last ";" allowed), null when one is invalid
        float[] list(String text) {
            String[] parts = text.split(";", -1);
            int count = parts.length;
            if (count > 1 && parts[count - 1].trim().isEmpty())
                count--;
            int stride = attribute.stride();
            float[] values = new float[count * stride];
            for (int i = 0; i < count; i++) {
                float[] value = value(parts[i]);
                if (value == null)
                    return null;
                System.arraycopy(value, 0, values, i * stride, stride);
            }
            return values;
        }

        // One value in the type of the attribute, null when invalid
        float[] value(String text) {
            if (text == null)
                return null;
            String value = text.trim();
            switch (attribute) {
                case OPACITY:
                case FILL_OPACITY:
                case STROKE_OPACITY:
                case STOP_OPACITY:
                case STOP_OFFSET: {
                    float number = value.endsWith("%") ? SVGValues.number(value.substring(0, value.length() - 1))
                            / 100f : SVGValues.number(value);
                    return Float.isNaN(number) ? null : new float[]{number};
                }
                case STROKE_DASHOFFSET: {
                    SVGLength length = SVGLength.parse(value);
                    return length == null ? null : new float[]{length.toUser(SVGLength.AXIS_OTHER, viewportWidth,
                            viewportHeight, style.fontSize())};
                }
                case STROKE_WIDTH: {
                    SVGLength length = SVGLength.parse(value);
                    if (length == null || length.value < 0)
                        return null;
                    return new float[]{length.toUser(SVGLength.AXIS_OTHER, viewportWidth, viewportHeight,
                            style.fontSize())};
                }
                case CX:
                case RX:
                case X:
                case WIDTH:
                case X1:
                case X2:
                case FX:
                    return length(value, SVGLength.AXIS_X);
                case CY:
                case RY:
                case Y:
                case HEIGHT:
                case Y1:
                case Y2:
                case FY:
                    return length(value, SVGLength.AXIS_Y);
                case R:
                    return length(value, SVGLength.AXIS_OTHER);
                case FILL:
                case STROKE:
                case STOP_COLOR: {
                    if (value.equalsIgnoreCase("none"))
                        return attribute == ESVGAnimatedAttribute.STOP_COLOR ? null
                                : new float[]{Float.NaN, Float.NaN, Float.NaN, Float.NaN};
                    long parsed = SVGColors.parse(value);
                    if (parsed == SVGColors.INVALID)
                        return null;
                    int color = parsed == SVGColors.CURRENT_COLOR ? style.color() : (int) parsed;
                    return new float[]{(color >>> 24) / 255f, ((color >>> 16) & 0xFF) / 255f,
                            ((color >>> 8) & 0xFF) / 255f, (color & 0xFF) / 255f};
                }
                case VISIBILITY:
                    if (value.equals("visible"))
                        return new float[]{1};
                    if (value.equals("hidden") || value.equals("collapse"))
                        return new float[]{0};
                    return null;
                case DISPLAY:
                    return value.isEmpty() || value.equals("inherit") ? null
                            : new float[]{value.equals("none") ? 0 : 1};
                case MOTION: {
                    float[] point = SVGValues.numberList(value);
                    return point == null || point.length != 2 ? null : point;
                }
                case TRANSFORM:
                case GRADIENT_TRANSFORM:
                    return transform(value);
                default:
                    return null;
            }
        }

        // A length of a basic shape (user units; NaN for the auto of rx and ry) or of a gradient
        private float[] length(String value, int axis) {
            if ((attribute == ESVGAnimatedAttribute.RX || attribute == ESVGAnimatedAttribute.RY)
                    && value.equalsIgnoreCase("auto"))
                return new float[]{Float.NaN};
            SVGLength length = SVGLength.parse(value);
            if (length == null)
                return null;
            return new float[]{fractions ? length.toFraction()
                    : length.toUser(axis, viewportWidth, viewportHeight, style.fontSize())};
        }

        // The arguments of one transformation of the type, with their defaults
        private float[] transform(String text) {
            float[] arguments = SVGValues.numberList(text);
            if (arguments == null || arguments.length == 0)
                return null;
            int count = arguments.length;
            switch (transformType) {
                case TRANSLATE:
                    return count > 2 ? null : new float[]{arguments[0], count > 1 ? arguments[1] : 0, 0};
                case SCALE:
                    return count > 2 ? null : new float[]{arguments[0], count > 1 ? arguments[1] : arguments[0], 0};
                case ROTATE:
                    if (count == 1)
                        return new float[]{arguments[0], 0, 0};
                    return count == 3 ? arguments : null;
                default:
                    return count == 1 ? new float[]{arguments[0], 0, 0} : null;
            }
        }
    }
}
