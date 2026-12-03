package io.github.mightycode.mightylib.graphics.text.internal;

import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the members of the package graphics.text reserved to it (AccessSlot). */
public final class TextAccess {
    private TextAccess() {}

    public interface IDrawnTextsAccess {
        // The texts drawn by a new engine
        DrawnTexts create();

        // At the start of each frame: the frame that ends becomes the last one
        void beginFrame(DrawnTexts texts);
    }

    private static final AccessSlot<IDrawnTextsAccess> DRAWN_TEXTS = new AccessSlot<>(DrawnTexts.class);

    public static IDrawnTextsAccess drawnTexts() { return DRAWN_TEXTS.get(); }

    public static void setDrawnTexts(IDrawnTextsAccess access) { DRAWN_TEXTS.set(access); }
}
