package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.GLObjectCounts;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources.EGraphicResources;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * Two share groups on one thread: the one of the engine and a second root created by hand (the kit refuses a second
 * engine). GenDeleteResources follows its objects in the group of the context current on the thread, each group counts
 * its own, and the end of a group reports what it still follows.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class GLShareGroupsGLTest {
    @Test
    void eachGroupFollowsTheObjectsCreatedInItsContexts(SceneRunner runner) {
        runner.frames(1);
        GLObjectCounts objects;
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            objects = Views.engine().glResources().objects();
        }
        GLContext engineContext = GLContext.current();
        GLShareGroup engineGroup = engineContext.group();
        int engineTextures = objects.count(EGraphicResources.Texture);

        GLContext second = GLContext.createRoot();
        try {
            assertSame(second, GLContext.current(), "a new root is current on this thread");
            GLShareGroup secondGroup = second.group();
            assertNotSame(engineGroup, secondGroup);

            // Created in the second group: an id the engine does not follow (the namespaces of the groups differ)
            List<Integer> secondTextures = new ArrayList<>();
            int foreign;
            do {
                foreign = GenDeleteResources.GenTexture();
                secondTextures.add(foreign);
            } while (engineGroup.ids(EGraphicResources.Texture).contains(foreign) && secondTextures.size() < 64);
            assertFalse(engineGroup.ids(EGraphicResources.Texture).contains(foreign));
            assertEquals(secondTextures.size(), secondGroup.count(EGraphicResources.Texture));
            assertEquals(engineTextures, objects.count(EGraphicResources.Texture), "the engine counts its group only");

            // makeCurrent changes the group GenDeleteResources works in; deleted at once, so that the engine never
            // follows the id of the foreign texture (the same number can name a texture in each group)
            engineContext.makeCurrent();
            int own = GenDeleteResources.GenTexture();
            assertEquals(engineTextures + 1, objects.count(EGraphicResources.Texture));
            assertEquals(secondTextures.size(), secondGroup.count(EGraphicResources.Texture));
            GenDeleteResources.DeleteTexture(own);
            assertEquals(engineTextures, objects.count(EGraphicResources.Texture));

            // Deleted under the wrong group: an ERROR, nothing deleted, still followed by its own group
            runner.engine().expectProblem(ELogLevel.ERROR,
                    "DeleteTexture: Texture " + foreign + " unknown to the current OpenGL share group.*");
            GenDeleteResources.DeleteTexture(foreign);
            assertEquals(secondTextures.size(), secondGroup.count(EGraphicResources.Texture));
            assertEquals(engineTextures, objects.count(EGraphicResources.Texture));

            // The second root ends with its textures: a WARNING counts them
            runner.engine().expectProblem(ELogLevel.WARNING, "The OpenGL share group ends with objects never "
                    + "deleted: " + secondTextures.size() + " Texture .*");
            second.destroyRoot();
            assertTrue(secondGroup.hasEnded());
            assertNull(GLContext.currentOrNull(), "the destroyed root is no longer current");
        } finally {
            if (!second.isDestroyed())
                second.destroyRoot();
            engineContext.makeCurrent();
        }

        assertSame(engineContext, GLContext.current());
        assertEquals(engineTextures, objects.count(EGraphicResources.Texture));
        runner.frames(1);
    }
}
