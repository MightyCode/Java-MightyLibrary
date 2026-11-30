package io.github.mightycode.mightylib;

import io.github.mightycode.mightylib.resources.Resources;
import org.apiguardian.api.API;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guard of the API statuses (docs/architecture.md, "API publique"): every package of mightylib declares its status
 * in its package-info (@API of apiguardian), and a type or a member only declares a status less stable than the one
 * around it. INTERNAL types live in the packages named "internal", which the module does not export
 * (ModuleDescriptorTest): the compiler keeps any other module (the demo, a game) away from them. The compiler does
 * not keep it away from the members of exported types: no member of an exported type is INTERNAL, and no public
 * signature of an exported type names an internal type or a type of a module read without "requires transitive"
 * (checked here by reflection, -Xlint:exports at compilation).
 */
class ApiStatusTest {
    private static final String ROOT = "io.github.mightycode.mightylib";

    static Path classesFolder() throws URISyntaxException {
        return Paths.get(Resources.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    static List<String> classNames() throws IOException, URISyntaxException {
        Path folder = classesFolder();
        try (Stream<Path> files = Files.walk(folder.resolve(ROOT.replace('.', '/')))) {
            return files
                    .map(file -> folder.relativize(file).toString().replace('\\', '/'))
                    .filter(name -> name.endsWith(".class"))
                    .map(name -> name.substring(0, name.length() - ".class".length()).replace('/', '.'))
                    .collect(Collectors.toList());
        }
    }

    // Not initialized: no static block runs (GL, OpenAL)
    private static Class<?> load(String name) {
        try {
            return Class.forName(name, false, ApiStatusTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    static String packageOf(String className) {
        return className.substring(0, className.lastIndexOf('.'));
    }

    // Higher = more stable
    private static int rank(API.Status status) {
        switch (status) {
            case INTERNAL: return 0;
            case DEPRECATED: return 1;
            case EXPERIMENTAL: return 2;
            case MAINTAINED: return 3;
            default: return 4;
        }
    }

    private static API.Status declared(AnnotatedElement element) {
        API api = element.getAnnotation(API.class);
        return api == null ? null : api.status();
    }

    static API.Status packageStatus(String packageName) {
        Class<?> info = load(packageName + ".package-info");
        return info == null ? null : declared(info);
    }

    // The status of a type: its own, else the one of its enclosing type, else its package's
    private static API.Status status(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            API.Status own = declared(current);
            if (own != null)
                return own;
        }
        return packageStatus(type.getPackageName());
    }

    @Test
    void everyPackageDeclaresItsStatus() throws Exception {
        Set<String> missing = new TreeSet<>();
        for (String name : classNames()) {
            if (!name.endsWith("package-info") && packageStatus(packageOf(name)) == null)
                missing.add(packageOf(name));
        }

        assertTrue(missing.isEmpty(), "Packages without a package-info annotated with @API:\n"
                + String.join("\n", missing));
    }

    // A package named "internal" is INTERNAL, and every INTERNAL package is named "internal"
    @Test
    void internalPackagesAreExactlyThoseNamedInternal() throws Exception {
        Set<String> packages = new TreeSet<>();
        for (String name : classNames()) {
            if (!name.endsWith("package-info"))
                packages.add(packageOf(name));
        }

        List<String> problems = new ArrayList<>();
        for (String packageName : packages) {
            boolean named = packageName.endsWith(".internal");
            boolean internal = packageStatus(packageName) == API.Status.INTERNAL;
            if (named != internal)
                problems.add(packageName + (named ? ": named internal but not INTERNAL" : ": INTERNAL but not named internal"));
        }

        assertTrue(problems.isEmpty(), "Packages breaking the internal naming rule:\n" + String.join("\n", problems));
    }

    // An INTERNAL type goes into an internal package (not exported), never stays in an exported one; only members
    // may be INTERNAL in an exported type
    @Test
    void internalTypesAreInInternalPackages() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : classNames()) {
            if (name.endsWith("package-info"))
                continue;
            Class<?> type = load(name);
            if (type != null && !type.isSynthetic() && status(type) == API.Status.INTERNAL
                    && packageStatus(type.getPackageName()) != API.Status.INTERNAL)
                problems.add(name);
        }

        assertTrue(problems.isEmpty(), "INTERNAL types in an exported package:\n" + String.join("\n", problems));
    }

    @Test
    void annotationsAreNeverMoreStableThanAroundThem() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String name : classNames()) {
            if (name.endsWith("package-info"))
                continue;
            Class<?> type = load(name);
            if (type == null || type.isSynthetic())
                continue;

            API.Status own = declared(type);
            Class<?> enclosing = type.getEnclosingClass();
            API.Status around = enclosing != null ? status(enclosing) : packageStatus(type.getPackageName());
            if (own != null && around != null && rank(own) > rank(around))
                problems.add(name + ": " + own + " in " + around);

            API.Status typeStatus = status(type);
            List<AnnotatedElement> members = new ArrayList<>();
            members.addAll(List.of(type.getDeclaredMethods()));
            members.addAll(List.of(type.getDeclaredConstructors()));
            members.addAll(List.of(type.getDeclaredFields()));
            for (AnnotatedElement member : members) {
                API.Status memberStatus = declared(member);
                if (memberStatus != null && typeStatus != null && rank(memberStatus) > rank(typeStatus))
                    problems.add(name + "." + member + ": " + memberStatus + " in " + typeStatus);
            }
        }

        assertTrue(problems.isEmpty(), "Statuses more stable than their type or package:\n"
                + String.join("\n", problems));
    }

    // Members of exported types still to be moved out of the public API (docs/plan/passerelle-interne.md), named
    // "type#member" relative to the root package ("new" for a constructor, "supertypes" for the supertypes): must be
    // empty at the end. A name listed here without a problem left makes the test fail, to be removed with its member
    private static final Set<String> INTERNAL_MEMBERS_TO_MOVE = Set.of(
            "console.Console#getLog", "console.Console#new", "console.IConsoleService#getLog",
            "graphics.GLResources#isStrict", "graphics.GLResources#setStrict", "graphics.GLResources#shared",
            "graphics.debug.DebugDraw2D#delete", "graphics.debug.DebugDraw2D#drawFrame",
            "graphics.debug.DebugDraw2D#new", "graphics.debug.DebugDraw2D#updateStarted",
            "graphics.renderer.Material#batchPart",
            "graphics.renderer._2D.batch.DrawBatch2D#barrier", "graphics.renderer._2D.batch.DrawBatch2D#cullBounds",
            "graphics.renderer._2D.batch.DrawBatch2D#describe", "graphics.renderer._2D.batch.DrawBatch2D#discard",
            "graphics.renderer._2D.batch.DrawBatch2D#endView", "graphics.renderer._2D.batch.DrawBatch2D#new",
            "graphics.renderer._2D.batch.DrawBatch2D#stateTable", "graphics.renderer._2D.batch.DrawBatch2D#triangles",
            "graphics.renderer._2D.batch.ViewCullBounds#clear",
            "graphics.renderer._2D.batch.ViewCullBounds#pixelToWorld",
            "graphics.utils.GenDeleteResources#DeleteFramebuffers",
            "graphics.utils.GenDeleteResources#DeleteRenderBuffers",
            "graphics.utils.GenDeleteResources#DeleteVertexArrays",
            "main.Engine#consoleLog", "main.Engine#logFile", "main.Engine#problems",
            "main.PlayerData#awaitPending", "main.PlayerData#failures", "main.PlayerData#pending",
            "main.PlayerData#shutdown", "main.Window#createNewWindow", "main.Window#getGLContext",
            "resources.Resources#loaders", "resources.Resources#setGLElementSink",
            "resources.texture.Icon#getBuffer", "sounds.SoundDataType#readVorbis");

    private static final Set<String> SIGNATURES_TO_MOVE = Set.of(
            "console.Console#getLog", "console.Console#new", "console.IConsoleService#getLog",
            "graphics.GLResources#shared", "graphics.GLResources#supertypes",
            "graphics.renderer.Material#batchPart",
            "graphics.renderer._2D.batch.DrawBatch2D#new", "graphics.renderer._2D.batch.DrawBatch2D#stateTable",
            "graphics.utils.GenDeleteResources#DeleteFramebuffers",
            "graphics.utils.GenDeleteResources#DeleteRenderBuffers",
            "graphics.utils.GenDeleteResources#DeleteVertexArrays",
            "main.Engine#consoleLog", "main.Engine#logFile", "main.Engine#problems",
            "main.Window#createNewWindow", "main.Window#getGLContext",
            "resources.Resources#setGLElementSink", "resources.cubemap.CubeMapPlaceholders#supertypes",
            "resources.texture.Icon#getBuffer", "resources.texture.TexturePlaceholders#supertypes",
            "sounds.SoundDataType#readVorbis");

    // The name of a member in the lists above
    private static String key(Class<?> type, String member) {
        return type.getName().substring(ROOT.length() + 1) + "#" + member;
    }

    private static String memberName(Member member) {
        return member instanceof Constructor ? "new" : member.getName();
    }

    private static boolean exportedPackage(String packageName) {
        return packageStatus(packageName) != API.Status.INTERNAL;
    }

    // The types of the exported packages (compiled, including the ones another module cannot see)
    private static List<Class<?>> exportedTypes() throws IOException, URISyntaxException {
        List<Class<?>> types = new ArrayList<>();
        for (String name : classNames()) {
            if (name.endsWith("package-info") || name.endsWith("module-info") || !exportedPackage(packageOf(name)))
                continue;
            Class<?> type = load(name);
            if (type != null && !type.isSynthetic())
                types.add(type);
        }
        return types;
    }

    // Seen by another module: public (protected for a nested type), as every type around it
    private static boolean visible(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (current.isAnonymousClass() || current.isLocalClass() || current.isSynthetic())
                return false;
            int modifiers = current.getModifiers();
            boolean nested = current.getEnclosingClass() != null;
            if (!Modifier.isPublic(modifiers) && !(nested && Modifier.isProtected(modifiers)))
                return false;
        }
        return true;
    }

    // Seen by another module through a visible type: public, or protected in a type it can extend
    private static boolean visible(Class<?> type, int modifiers) {
        return Modifier.isPublic(modifiers)
                || (Modifier.isProtected(modifiers) && !Modifier.isFinal(type.getModifiers()));
    }

    private static List<Member> members(Class<?> type) {
        List<Member> members = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (!method.isSynthetic() && !method.isBridge())
                members.add(method);
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (!constructor.isSynthetic())
                members.add(constructor);
        }
        for (Field field : type.getDeclaredFields()) {
            if (!field.isSynthetic())
                members.add(field);
        }
        return members;
    }

    // Compares the problems found with the list of names still to move, both ways
    private static void assertOnlyListed(Map<String, List<String>> problems, Set<String> listed, String what) {
        List<String> unlisted = new ArrayList<>();
        problems.forEach((name, descriptions) -> {
            if (!listed.contains(name))
                unlisted.addAll(descriptions);
        });
        Set<String> stale = new TreeSet<>(listed);
        stale.removeAll(problems.keySet());

        assertTrue(unlisted.isEmpty(), what + ":\n" + String.join("\n", unlisted));
        assertTrue(stale.isEmpty(), "Names to remove from the list, their problem is gone:\n"
                + String.join("\n", stale));
    }

    // No member of an exported type is INTERNAL: what serves another package of the engine is package-private, in an
    // internal package, or reached through the access class of its package
    @Test
    void noInternalMemberInExportedTypes() throws Exception {
        Map<String, List<String>> problems = new TreeMap<>();
        for (Class<?> type : exportedTypes()) {
            for (Member member : members(type)) {
                if (declared((AnnotatedElement) member) == API.Status.INTERNAL)
                    problems.computeIfAbsent(key(type, memberName(member)), k -> new ArrayList<>())
                            .add(member.toString());
            }
        }

        assertOnlyListed(problems, INTERNAL_MEMBERS_TO_MOVE, "INTERNAL members of exported types");
    }

    // The modules another module reads through the engine: java.base and the closure of its "requires transitive"
    private static Set<String> transitiveModules() throws IOException, URISyntaxException {
        ModuleDescriptor engine;
        try (InputStream input = Files.newInputStream(classesFolder().resolve("module-info.class"))) {
            engine = ModuleDescriptor.read(input);
        }
        Set<String> modules = new HashSet<>(Set.of("java.base", engine.name()));
        Deque<ModuleDescriptor> toVisit = new ArrayDeque<>(List.of(engine));
        while (!toVisit.isEmpty()) {
            for (ModuleDescriptor.Requires requires : toVisit.pop().requires()) {
                if (!requires.modifiers().contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE)
                        || !modules.add(requires.name()))
                    continue;
                // JDK modules: their own closure (java.desktop -> java.xml...)
                ModuleLayer.boot().findModule(requires.name()).ifPresent(module -> toVisit.add(module.getDescriptor()));
            }
        }
        return modules;
    }

    private static final Map<Path, Optional<String>> JAR_MODULES = new HashMap<>();

    private static Optional<String> moduleOfJar(Path jar) {
        try {
            return ModuleFinder.of(jar).findAll().stream().findFirst()
                    .map(ModuleReference::descriptor).map(ModuleDescriptor::name);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    // The module of a type: its named module (JDK), else the one of its jar on the classpath (automatic name included)
    private static Optional<String> moduleOf(Class<?> type) throws URISyntaxException {
        if (type.getModule().isNamed())
            return Optional.of(type.getModule().getName());
        CodeSource source = type.getProtectionDomain().getCodeSource();
        if (source == null)
            return Optional.empty();
        return JAR_MODULES.computeIfAbsent(Paths.get(source.getLocation().toURI()), ApiStatusTest::moduleOfJar);
    }

    // Every class a generic type names (arrays, arguments, bounds, owners)
    private static void collect(Type type, Set<Class<?>> classes, Set<Type> seen) {
        if (type == null || !seen.add(type))
            return;
        if (type instanceof Class) {
            Class<?> raw = (Class<?>) type;
            while (raw.isArray())
                raw = raw.getComponentType();
            if (!raw.isPrimitive())
                classes.add(raw);
        } else if (type instanceof ParameterizedType) {
            ParameterizedType parameterized = (ParameterizedType) type;
            collect(parameterized.getRawType(), classes, seen);
            collect(parameterized.getOwnerType(), classes, seen);
            for (Type argument : parameterized.getActualTypeArguments())
                collect(argument, classes, seen);
        } else if (type instanceof WildcardType) {
            for (Type bound : ((WildcardType) type).getUpperBounds())
                collect(bound, classes, seen);
            for (Type bound : ((WildcardType) type).getLowerBounds())
                collect(bound, classes, seen);
        } else if (type instanceof TypeVariable) {
            for (Type bound : ((TypeVariable<?>) type).getBounds())
                collect(bound, classes, seen);
        } else if (type instanceof GenericArrayType) {
            collect(((GenericArrayType) type).getGenericComponentType(), classes, seen);
        }
    }

    // The types a member's signature names: parameters, return or field type, exceptions, type parameters
    private static List<Type> signature(Member member) {
        List<Type> types = new ArrayList<>();
        if (member instanceof Field) {
            types.add(((Field) member).getGenericType());
            return types;
        }
        Executable executable = (Executable) member;
        types.addAll(List.of(executable.getGenericParameterTypes()));
        types.addAll(List.of(executable.getGenericExceptionTypes()));
        types.addAll(List.of(executable.getTypeParameters()));
        if (executable instanceof Method)
            types.add(((Method) executable).getGenericReturnType());
        return types;
    }

    // Why another module cannot use this type through the engine's API, or null if it can
    private static String hidden(Class<?> named, Set<String> transitive) throws URISyntaxException {
        if (named.getName().startsWith(ROOT + "."))
            return exportedPackage(named.getPackageName()) ? null : "internal " + named.getName();
        Optional<String> module = moduleOf(named);
        if (module.isEmpty())
            return "unknown module of " + named.getName();
        return transitive.contains(module.get()) ? null
                : named.getName() + " (module " + module.get() + ", not transitive)";
    }

    private static void checkTypes(String name, String where, List<Type> types, Set<String> transitive,
                                   Map<String, List<String>> problems) throws URISyntaxException {
        Set<Class<?>> named = new LinkedHashSet<>();
        Set<Type> seen = new HashSet<>();
        for (Type type : types)
            collect(type, named, seen);
        for (Class<?> type : named) {
            String reason = hidden(type, transitive);
            if (reason != null)
                problems.computeIfAbsent(name, k -> new ArrayList<>()).add(where + " names " + reason);
        }
    }

    // A visible type of an exported package names, in what another module sees (supertypes, type parameters, public
    // or protected members), only types of exported packages or of a module read through "requires transitive"
    @Test
    void publicSignaturesNameOnlyVisibleTypes() throws Exception {
        Set<String> transitive = transitiveModules();
        Map<String, List<String>> problems = new TreeMap<>();
        for (Class<?> type : exportedTypes()) {
            if (!visible(type))
                continue;

            List<Type> supertypes = new ArrayList<>();
            supertypes.add(type.getGenericSuperclass());
            supertypes.addAll(List.of(type.getGenericInterfaces()));
            supertypes.addAll(List.of(type.getTypeParameters()));
            checkTypes(key(type, "supertypes"), type.getName(), supertypes, transitive, problems);

            for (Member member : members(type)) {
                if (visible(type, member.getModifiers()))
                    checkTypes(key(type, memberName(member)), member.toString(), signature(member), transitive,
                            problems);
            }
        }

        assertOnlyListed(problems, SIGNATURES_TO_MOVE, "Public signatures of exported types naming a hidden type");
    }
}
