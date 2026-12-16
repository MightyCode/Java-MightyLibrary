package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.map.MapProperties;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// The custom types of the Tiled projects of a game (classes and their members, enums), merged in their order: what a
// reader needs to complete an element with the defaults of its class. Immutable, read by the workers.
final class TiledClasses {
    static final TiledClasses NONE = new TiledClasses(Collections.emptyMap(), Collections.emptyMap());

    // A member of a class: its Tiled type, its enum or class, its default value as written in its project
    static final class Member {
        final String type;
        final String customType;
        final Object defaultValue;
        // The project file that writes it (a file value is relative to it)
        final String file;

        Member(String type, String customType, Object defaultValue, String file) {
            this.type = type;
            this.customType = customType;
            this.defaultValue = defaultValue;
            this.file = file;
        }
    }

    // A class: its members in the order of the project, what it can be used as ("map", "object", "tile"...)
    static final class ClassType {
        final Map<String, Member> members;
        final Set<String> useAs;

        ClassType(Map<String, Member> members, Set<String> useAs) {
            this.members = Collections.unmodifiableMap(new LinkedHashMap<>(members));
            this.useAs = Collections.unmodifiableSet(new LinkedHashSet<>(useAs));
        }
    }

    // An enum: its values, stored as text or as integers (their index), maybe as flags
    static final class EnumType {
        final List<String> values;
        final boolean storedAsInt;
        final boolean flags;

        EnumType(List<String> values, boolean storedAsInt, boolean flags) {
            this.values = Collections.unmodifiableList(new ArrayList<>(values));
            this.storedAsInt = storedAsInt;
            this.flags = flags;
        }
    }

    private final Map<String, ClassType> classes;
    private final Map<String, EnumType> enums;
    // Defaults of each class, made once
    private final Map<String, MapProperties> defaults = new ConcurrentHashMap<>();

    private TiledClasses(Map<String, ClassType> classes, Map<String, EnumType> enums) {
        this.classes = Collections.unmodifiableMap(new LinkedHashMap<>(classes));
        this.enums = Collections.unmodifiableMap(new LinkedHashMap<>(enums));
    }

    /**
     * The "propertyTypes" of a project (or of a file of property types exported by Tiled).
     * @param file the logical path of the project, for its errors and the file values of its members
     */
    static TiledClasses parse(JSONObject project, String file) {
        Map<String, ClassType> classes = new LinkedHashMap<>();
        Map<String, EnumType> enums = new LinkedHashMap<>();
        JSONArray types = project.optJSONArray("propertyTypes");
        if (types == null)
            return new TiledClasses(classes, enums);

        for (int i = 0; i < types.length(); ++i) {
            JSONObject type = types.getJSONObject(i);
            String name = type.optString("name", "");
            if (name.isEmpty())
                throw TiledFormat.error(file, "a custom type without name");

            String kind = type.optString("type", "");
            if ("class".equals(kind)) {
                Map<String, Member> members = new LinkedHashMap<>();
                JSONArray list = type.optJSONArray("members");
                for (int m = 0; list != null && m < list.length(); ++m) {
                    JSONObject member = list.getJSONObject(m);
                    String memberName = member.optString("name", "");
                    if (memberName.isEmpty())
                        throw TiledFormat.error(file, "a member of the class " + name + " without name");
                    members.put(memberName, new Member(member.optString("type", "string"),
                            member.optString("propertytype", ""), member.opt("value"), file));
                }
                Set<String> useAs = new LinkedHashSet<>();
                JSONArray uses = type.optJSONArray("useAs");
                for (int u = 0; uses != null && u < uses.length(); ++u)
                    useAs.add(uses.getString(u));
                classes.put(name, new ClassType(members, useAs));
            } else if ("enum".equals(kind)) {
                List<String> values = new ArrayList<>();
                JSONArray list = type.optJSONArray("values");
                for (int v = 0; list != null && v < list.length(); ++v)
                    values.add(list.getString(v));
                enums.put(name, new EnumType(values, "int".equals(type.optString("storageType", "string")),
                        type.optBoolean("valuesAsFlags", false)));
            } else {
                throw TiledFormat.error(file, "custom type " + name + " of an unknown kind \"" + kind + "\"");
            }
        }

        return new TiledClasses(classes, enums);
    }

    // The types of several projects in their order: a class or an enum of a later one replaces the one of that name
    static TiledClasses merge(List<TiledClasses> projects) {
        if (projects.isEmpty())
            return NONE;
        if (projects.size() == 1)
            return projects.get(0);

        Map<String, ClassType> classes = new LinkedHashMap<>();
        Map<String, EnumType> enums = new LinkedHashMap<>();
        for (TiledClasses project : projects) {
            classes.putAll(project.classes);
            enums.putAll(project.enums);
        }
        return new TiledClasses(classes, enums);
    }

    Set<String> classNames() {
        return classes.keySet();
    }

    Set<String> enumNames() {
        return enums.keySet();
    }

    ClassType classType(String className) {
        return classes.get(className);
    }

    EnumType enumType(String enumName) {
        return enums.get(enumName);
    }

    // The member of a class, null for an unknown class or member
    Member member(String className, String memberName) {
        ClassType type = classes.get(className);
        return type == null ? null : type.members.get(memberName);
    }

    // The default values of a class (EMPTY for "" or an unknown class: an unknown class is not an error)
    MapProperties defaults(String className) {
        if (className.isEmpty() || !classes.containsKey(className))
            return MapProperties.EMPTY;

        MapProperties known = defaults.get(className);
        if (known != null)
            return known;

        MapProperties.Builder builder = MapProperties.builder().className(className);
        for (Map.Entry<String, Member> entry : classes.get(className).members.entrySet()) {
            Member member = entry.getValue();
            TiledProperties.put(builder, entry.getKey(), member.type, member.customType, member.defaultValue,
                    member.file, this);
        }
        MapProperties made = builder.build();
        defaults.put(className, made);
        return made;
    }
}
