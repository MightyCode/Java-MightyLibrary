package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources.EGraphicResources;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The tracking of the contexts and shared objects of a share group, without GL
class GLShareGroupTest {
    // Problems of the gl category sent during the action
    private static List<LogEntry> problemsOf(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(action);
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries.stream().filter(entry -> Logger.CATEGORY_GL.equals(entry.category())
                && entry.level().isProblem()).collect(Collectors.toList());
    }

    @Test
    void sharedObjectsAreFollowedByKind() {
        GLShareGroup group = new GLShareGroup();
        group.add(EGraphicResources.Texture, 3);
        group.add(EGraphicResources.Texture, 4);
        group.add(EGraphicResources.Program, 3);
        group.add(EGraphicResources.VertexBufferObject, 7);

        assertEquals(2, group.count(EGraphicResources.Texture));
        assertEquals(1, group.count(EGraphicResources.Program));
        assertEquals(1, group.count(EGraphicResources.VertexBufferObject));
        assertEquals(0, group.count(EGraphicResources.ElementBufferObject));
        assertTrue(group.ids(EGraphicResources.Texture).contains(4));

        List<LogEntry> problems = problemsOf(() -> assertTrue(group.remove(EGraphicResources.Texture, 3, "DeleteTexture")));
        assertTrue(problems.isEmpty(), problems.toString());
        assertEquals(1, group.count(EGraphicResources.Texture));
        assertEquals(1, group.count(EGraphicResources.Program), "the same id of another kind is kept");
    }

    @Test
    void anUnknownIdIsAnErrorAndRemovesNothing() {
        GLShareGroup group = new GLShareGroup();
        group.add(EGraphicResources.Texture, 3);

        List<LogEntry> problems = problemsOf(() -> {
            assertFalse(group.remove(EGraphicResources.Texture, 5, "DeleteTexture"));
            assertFalse(group.remove(EGraphicResources.Program, 3, "DeleteProgram"));
        });

        assertEquals(2, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertTrue(problems.get(0).message().startsWith("DeleteTexture: Texture 5 unknown to the current OpenGL "
                + "share group"), problems.get(0).message());
        assertEquals(1, group.count(EGraphicResources.Texture));
    }

    @Test
    void theObjectsOfAContextAreNotShared() {
        GLShareGroup group = new GLShareGroup();
        assertThrows(IllegalArgumentException.class, () -> group.add(EGraphicResources.VertexArrayBuffer, 1));
        assertFalse(GLShareGroup.isShared(EGraphicResources.FramebufferObject));
        assertTrue(GLShareGroup.isShared(EGraphicResources.PixelBufferObject));
    }

    @Test
    void theContextsOfTheGroupAreCountedTogether() {
        GLShareGroup group = new GLShareGroup();
        GLContext root = GLContext.WithoutGL("root", true, group);
        GLContext first = GLContext.WithoutGL("first", false, group);
        assertEquals(List.of(root, first), group.contexts());
        assertFalse(group.hasSeveralWindows(), "the root is not a window");

        GLContext second = GLContext.WithoutGL("second", false, group);
        assertTrue(group.hasSeveralWindows());
        first.addVertexArray(1);
        second.addVertexArray(1);
        second.addVertexArray(2);
        first.addFramebuffer(4);
        assertEquals(3, group.count(EGraphicResources.VertexArrayBuffer), "equal ids of two contexts are two objects");
        assertEquals(1, group.count(EGraphicResources.FramebufferObject));
        assertEquals(0, group.count(EGraphicResources.RenderBufferObject));

        GLShareGroup other = new GLShareGroup();
        GLContext.WithoutGL("other", false, other).addVertexArray(9);
        assertEquals(3, group.count(EGraphicResources.VertexArrayBuffer), "another group is not counted");

        second.destroy();
        assertEquals(List.of(root, first), group.contexts());
        assertEquals(1, group.count(EGraphicResources.VertexArrayBuffer));
        assertFalse(group.hasSeveralWindows());
    }

    @Test
    void theEndCountsTheObjectsLeftByKind() {
        GLShareGroup group = new GLShareGroup();
        GLContext.WithoutGL("root", true, group);
        group.add(EGraphicResources.Texture, 3);
        group.add(EGraphicResources.Texture, 4);
        group.add(EGraphicResources.Program, 1);
        assertEquals("2 Texture, 1 Program", group.remaining());

        List<LogEntry> problems = problemsOf(group::end);

        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
        assertTrue(problems.get(0).message().contains("objects never deleted: 2 Texture, 1 Program"),
                problems.get(0).message());
        assertTrue(group.hasEnded());
        assertEquals(0, group.count(EGraphicResources.Texture));
        assertTrue(group.contexts().isEmpty());
        assertThrows(IllegalStateException.class, () -> GLContext.WithoutGL("late", false, group));
    }

    @Test
    void anEmptyGroupEndsSilently() {
        GLShareGroup group = new GLShareGroup();
        group.add(EGraphicResources.Texture, 3);
        assertTrue(group.remove(EGraphicResources.Texture, 3, "DeleteTexture"));
        assertNull(group.remaining());

        assertTrue(problemsOf(group::end).isEmpty());
    }
}
