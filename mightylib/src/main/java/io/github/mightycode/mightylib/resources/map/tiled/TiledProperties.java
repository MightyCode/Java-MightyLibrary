package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

// The "properties" of an element of Tiled, completed by the defaults of its class in the project
final class TiledProperties {
    private TiledProperties() {}

    /**
     * The defaults of the class, then the properties of the element (its "properties" array): an element writes only
     * the values that differ from its class.
     */
    static MapProperties read(JSONObject element, String className, String file, TiledClasses classes) {
        MapProperties.Builder builder = MapProperties.builder().className(className)
                .putAll(classes.defaults(className));
        JSONArray properties = element.optJSONArray("properties");
        if (properties != null) {
            for (int i = 0; i < properties.length(); ++i)
                put(builder, properties.getJSONObject(i), file, classes);
        }
        return builder.build();
    }

    // One property {name, type, propertytype, value} of a "properties" array
    static void put(MapProperties.Builder builder, JSONObject property, String file, TiledClasses classes) {
        String name = property.optString("name", "");
        if (name.isEmpty())
            throw TiledFormat.error(file, "a property without name");

        put(builder, name, property.optString("type", "string"), property.optString("propertytype", ""),
                property.opt("value"), file, classes);
    }

    /**
     * A value of a given Tiled type ("bool", "int", "float", "string", "color", "file", "object", "class", "list");
     * a custom type (enum or class of the project) in customType.
     */
    static void put(MapProperties.Builder builder, String name, String type, String customType, Object value,
                    String file, TiledClasses classes) {
        put(new NamedSink(builder, name), "property " + name, type, customType, value, file, classes);
    }

    // Where a value read goes: a property by its name, or the next element of a list
    private interface ISink {
        void bool(boolean value);

        void integer(long value, String customType);

        void decimal(double value);

        void string(String value, String customType);

        void color(int argb);

        void file(String logicalPath);

        void object(int objectId);

        void nested(MapProperties nested);

        void list(MapPropertyList list);

        // An unset color or file (written ""): no value for a property, an empty text for an element (its index kept)
        void unset();
    }

    private static final class NamedSink implements ISink {
        private final MapProperties.Builder builder;
        private final String name;

        NamedSink(MapProperties.Builder builder, String name) {
            this.builder = builder;
            this.name = name;
        }

        @Override public void bool(boolean value) { builder.bool(name, value); }
        @Override public void integer(long value, String customType) { builder.integer(name, value, customType); }
        @Override public void decimal(double value) { builder.decimal(name, value); }
        @Override public void string(String value, String customType) { builder.string(name, value, customType); }
        @Override public void color(int argb) { builder.color(name, argb); }
        @Override public void file(String logicalPath) { builder.file(name, logicalPath); }
        @Override public void object(int objectId) { builder.object(name, objectId); }
        @Override public void nested(MapProperties nested) { builder.nested(name, nested); }
        @Override public void list(MapPropertyList list) { builder.list(name, list); }
        @Override public void unset() {}
    }

    private static final class ListSink implements ISink {
        private final MapPropertyList.Builder builder;

        ListSink(MapPropertyList.Builder builder) {
            this.builder = builder;
        }

        @Override public void bool(boolean value) { builder.bool(value); }
        @Override public void integer(long value, String customType) { builder.integer(value, customType); }
        @Override public void decimal(double value) { builder.decimal(value); }
        @Override public void string(String value, String customType) { builder.string(value, customType); }
        @Override public void color(int argb) { builder.color(argb); }
        @Override public void file(String logicalPath) { builder.file(logicalPath); }
        @Override public void object(int objectId) { builder.object(objectId); }
        @Override public void nested(MapProperties nested) { builder.nested(nested); }
        @Override public void list(MapPropertyList list) { builder.list(list); }
        @Override public void unset() { builder.string(""); }
    }

    private static void put(ISink sink, String what, String type, String customType, Object value, String file,
                            TiledClasses classes) {
        switch (type) {
            case "bool":
                sink.bool(value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value)));
                break;
            case "int":
                sink.integer(number(value, file, what).longValue(), customType);
                break;
            case "float":
                sink.decimal(number(value, file, what).doubleValue());
                break;
            case "color": {
                String text = value == null ? "" : String.valueOf(value);
                // An unset color is written ""
                if (text.isEmpty())
                    sink.unset();
                else
                    sink.color(TiledFormat.color(text, file, what));
                break;
            }
            case "file": {
                String text = value == null ? "" : String.valueOf(value);
                if (text.isEmpty())
                    sink.unset();
                else
                    sink.file(TiledFormat.path(file, text));
                break;
            }
            case "object":
                sink.object(number(value, file, what).intValue());
                break;
            case "class": {
                JSONObject members = value instanceof JSONObject ? (JSONObject) value : new JSONObject();
                sink.nested(classValue(customType, members, file, classes));
                break;
            }
            case "list":
                if (!(value instanceof JSONArray))
                    throw TiledFormat.error(file, what + ": a list needs an array of values, not " + value);
                sink.list(listValue((JSONArray) value, what, file, classes));
                break;
            case "string":
            default:
                sink.string(value == null ? "" : String.valueOf(value), customType);
                break;
        }
    }

    // A value of a class: its defaults, then the members the file writes (typed by the class when it is known)
    static MapProperties classValue(String className, JSONObject members, String file, TiledClasses classes) {
        MapProperties.Builder builder = MapProperties.builder().className(className)
                .putAll(classes.defaults(className));
        Iterator<String> names = members.keys();
        while (names.hasNext()) {
            String member = names.next();
            Object value = members.get(member);
            TiledClasses.Member declared = classes.member(className, member);
            if (declared != null)
                put(builder, member, declared.type, declared.customType, value, file, classes);
            else
                put(builder, member, guessedType(value), "", value, file, classes);
        }
        return builder.build();
    }

    /**
     * The elements of a list, each {type, propertytype, value} (Tiled writes no name); an element without type is
     * guessed from its JSON value, as an unknown class member.
     */
    private static MapPropertyList listValue(JSONArray elements, String what, String file, TiledClasses classes) {
        MapPropertyList.Builder builder = MapPropertyList.builder();
        ListSink sink = new ListSink(builder);
        for (int i = 0; i < elements.length(); ++i) {
            Object element = elements.get(i);
            String whatElement = what + "[" + i + "]";
            if (element instanceof JSONObject && ((JSONObject) element).has("type")) {
                JSONObject typed = (JSONObject) element;
                put(sink, whatElement, typed.optString("type", "string"), typed.optString("propertytype", ""),
                        typed.opt("value"), file, classes);
            } else {
                put(sink, whatElement, guessedType(element), "", element, file, classes);
            }
        }
        return builder.build();
    }

    // The type of a value of an unknown class member, from its JSON value
    private static String guessedType(Object value) {
        if (value instanceof Boolean)
            return "bool";
        if (value instanceof Integer || value instanceof Long)
            return "int";
        if (value instanceof Number)
            return "float";
        if (value instanceof JSONObject)
            return "class";
        if (value instanceof JSONArray)
            return "list";
        return "string";
    }

    private static Number number(Object value, String file, String what) {
        if (value instanceof Number)
            return (Number) value;

        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            throw TiledFormat.error(file, what + ": " + value + " is not a number");
        }
    }
}
