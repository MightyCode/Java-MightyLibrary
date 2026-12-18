package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;

import java.util.ArrayList;
import java.util.List;

// The GL elements a batch or an owner holds for its data (IGLElementSink of the engine, none without GL). Main thread
final class GLElementHolds {
    private GLElementHolds() {}

    // The elements of the data that have one, sent now (urgent) or after the urgent ones
    static List<GLElement> acquire(Resources resources, List<DataType> data, boolean urgent) {
        List<GLElement> elements = new ArrayList<>();
        IGLElementSink sink = resources.glElementSink();
        if (sink == null)
            return elements;

        for (DataType one : data) {
            GLElement element = sink.acquire(one, urgent);
            if (element != null)
                elements.add(element);
        }

        return elements;
    }

    // The element of the data, null if it has none or without GL
    static GLElement acquire(Resources resources, DataType data, boolean urgent) {
        IGLElementSink sink = resources.glElementSink();
        return sink == null ? null : sink.acquire(data, urgent);
    }

    // Gives back elements acquired with this urgency
    static void release(Resources resources, List<GLElement> elements, boolean urgent) {
        IGLElementSink sink = resources.glElementSink();
        if (sink == null)
            return;

        for (GLElement element : elements)
            sink.release(element, urgent);
    }

    static void release(Resources resources, GLElement element, boolean urgent) {
        IGLElementSink sink = resources.glElementSink();
        if (sink != null && element != null)
            sink.release(element, urgent);
    }
}
