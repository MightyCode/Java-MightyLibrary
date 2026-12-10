package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.map.MapProperties;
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
     * A value of a given Tiled type ("bool", "int", "float", "string", "color", "file", "object", "class"); a custom
     * type (enum or class of the project) in customType.
     */
    static void put(MapProperties.Builder builder, String name, String type, String customType, Object value,
                    String file, TiledClasses classes) {
        String what = "property " + name;
        switch (type) {
            case "bool":
                builder.bool(name, value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value)));
                break;
            case "int":
                builder.integer(name, number(value, file, what).longValue(), customType);
                break;
            case "float":
                builder.decimal(name, number(value, file, what).doubleValue());
                break;
            case "color": {
                String text = value == null ? "" : String.valueOf(value);
                // An unset color is written ""
                if (!text.isEmpty())
                    builder.color(name, TiledFormat.color(text, file, what));
                break;
            }
            case "file": {
                String text = value == null ? "" : String.valueOf(value);
                if (!text.isEmpty())
                    builder.file(name, TiledFormat.path(file, text));
                break;
            }
            case "object":
                builder.object(name, number(value, file, what).intValue());
                break;
            case "class": {
                JSONObject members = value instanceof JSONObject ? (JSONObject) value : new JSONObject();
                builder.nested(name, classValue(customType, members, file, classes));
                break;
            }
            case "string":
            default:
                builder.string(name, value == null ? "" : String.valueOf(value), customType);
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
