package io.github.mightycode.mightylib.graphics.shader;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The version of a value: what keeps a copy of its content knows it changed without comparing it (when tracked)
class ShaderValueTest {
    @Test
    void setObjectCopyAndMarkChangedMakeANewVersion() {
        Matrix4f matrix = new Matrix4f();
        ShaderValue value = new ShaderValue("view", Matrix4f.class, matrix);
        int version = value.version();

        // Changed in place without notice: the version does not see it
        matrix.translate(1, 0, 0);
        assertEquals(version, value.version());

        value.markChanged();
        assertEquals(version + 1, value.version());
        value.setObject(new Matrix4f());
        assertEquals(version + 2, value.version());
        assertTrue(value.copyValueFrom(new ShaderValue("view", Matrix4f.class, new Matrix4f().scale(2))));
        assertEquals(version + 3, value.version());

        // A copy that is not made in place changes nothing
        assertFalse(value.copyValueFrom(new ShaderValue("view", Float.class, 1f)));
        assertEquals(version + 3, value.version());
    }

    // The last value sent to a program is kept in place: a color, a boolean or a pair of integers that changes allocates
    // no copy
    @Test
    void aColorABooleanAndAPairOfIntegersAreCopiedInPlace() {
        Color4f kept = new Color4f(0, 0, 0, 1);
        ShaderValue color = new ShaderValue("color", Color4f.class, kept);
        assertTrue(color.copyValueFrom(new ShaderValue("color", Color4f.class, new Color4f(0.25f, 0.5f, 0.75f, 1))));
        assertSame(kept, color.getObject());
        assertEquals(new Color4f(0.25f, 0.5f, 0.75f, 1), kept);

        ShaderValue flag = new ShaderValue("flag", Boolean.class, false);
        assertTrue(flag.copyValueFrom(new ShaderValue("flag", Boolean.class, true)));
        assertEquals(true, flag.getObject());

        // Changed in place by its owner, as the offset the light image is read with: not the same value any more
        Vector2i offset = new Vector2i(2, 3), sent = new Vector2i(2, 3);
        ShaderValue value = new ShaderValue("offset", Vector2i.class, offset);
        ShaderValue last = new ShaderValue("offset", Vector2i.class, sent);
        assertTrue(value.hasSameValue(last));
        offset.set(1, 3);
        assertFalse(value.hasSameValue(last));
        assertTrue(last.copyValueFrom(value));
        assertSame(sent, last.getObject());
        assertEquals(new Vector2i(1, 3), sent);
    }

    // A Float is given and read with its box or without it: the same value, equality and copy
    @Test
    void aFloatIsTheSameWithAndWithoutItsBox() {
        ShaderValue value = new ShaderValue("amount", Float.class, 1f);
        int version = value.version();
        value.setFloat(1f);
        assertEquals(version, value.version(), "the number it holds");
        value.setFloat(0.5f);
        assertEquals(version + 1, value.version());
        assertEquals(0.5f, value.getFloat());
        assertEquals(0.5f, value.getObject());
        assertEquals(0.5f, value.getObjectTyped(Float.class));

        ShaderValue boxed = new ShaderValue("amount", Float.class, 0f);
        assertFalse(value.hasSameValue(boxed));
        boxed.setObject(0.5f);
        assertEquals(0.5f, boxed.getFloat());
        assertTrue(value.hasSameValue(boxed));
        assertTrue(boxed.hasSameValue(value));
        assertFalse(value.hasSameValue(new ShaderValue("other", Float.class, 0.5f)));

        // As Float.equals
        value.setFloat(Float.NaN);
        boxed.setObject(Float.NaN);
        assertTrue(value.hasSameValue(boxed));
        version = value.version();
        value.setFloat(Float.NaN);
        assertEquals(version, value.version());
        value.setFloat(0f);
        boxed.setFloat(-0f);
        assertFalse(value.hasSameValue(boxed));

        // Copied by both ways, on its own then
        value.setFloat(3f);
        ShaderValue copy = value.copy();
        assertTrue(boxed.copyValueFrom(value));
        value.setFloat(4f);
        assertEquals(3f, copy.getFloat());
        assertEquals(3f, boxed.getFloat());
        assertEquals(3f, boxed.getObject());
    }

    @Test
    void aFloatValueWithoutNumberHoldsNone() {
        ShaderValue value = new ShaderValue("amount", Float.class, null);
        assertNull(value.getObject());
        assertThrows(IllegalStateException.class, value::getFloat);
        assertTrue(value.hasSameValue(new ShaderValue("amount", Float.class, null)));
        assertFalse(value.hasSameValue(new ShaderValue("amount", Float.class, 0f)));
        assertFalse(value.copyValueFrom(new ShaderValue("amount", Float.class, 0f)), "a copy is used instead");
        value.setFloat(0f);
        assertEquals(0f, value.getFloat());
        value.setObject(null);
        assertNull(value.getObject());
        assertThrows(IllegalStateException.class, value::getFloat);

        ShaderValue integer = new ShaderValue("count", Integer.class, 1);
        assertThrows(IllegalStateException.class, () -> integer.setFloat(1f));
        assertThrows(IllegalStateException.class, integer::getFloat);
    }

    // What a program does at each draw of a value that changes: compared with the last one sent, copied, read
    @Test
    void aFloatThatChangesAllocatesNothing() {
        ShaderValue value = new ShaderValue("amount", Float.class, 0f);
        ShaderValue last = value.copy();
        float[] sum = new float[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                value.setFloat(i + 0.5f);
                if (!value.hasSameValue(last) && last.copyValueFrom(value))
                    sum[0] += last.getFloat();
            }
        }, 5000);
        assertTrue(sum[0] > 0f);
    }

    @Test
    void aValueIsTrackedOnlyWhenItsOwnerSaysSo() {
        ShaderValue value = new ShaderValue("projection", Matrix4f.class, new Matrix4f());
        assertFalse(value.isTracked());
        assertSame(value, value.trackChanges());
        assertTrue(value.isTracked());
        // A copy belongs to whoever made it: not tracked
        assertFalse(value.copy().isTracked());
    }
}
