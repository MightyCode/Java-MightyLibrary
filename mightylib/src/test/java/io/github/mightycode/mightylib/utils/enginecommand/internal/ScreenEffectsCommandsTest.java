package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.LutStrip;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command effects (DEV) without a scene: its syntax, every branch of the chain refused without one, and the
// neutral table written (a chain needs GL: ScreenEffects2DGLTest of the kit runs the command on one)
@ExtendWith(BareEngineExtension.class)
class ScreenEffectsCommandsTest {
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new ScreenEffectsGenCom(() -> null), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    @Test
    void withoutAChainEveryBranchIsRefused() {
        for (String line : List.of("effects", "effects on", "effects off", "effects effect blur off",
                "effects intensity blur 0.5", "effects preset night", "effects preset night 2")) {
            CommandResult result = commands.execute(line);
            assertFalse(result.isSuccess(), line);
            assertEquals(ScreenEffectsGenCom.NO_EFFECTS, result.getMessage(), line);
        }
    }

    @Test
    void theArgumentsAreChecked() {
        for (String line : List.of("effects intensity blur 2", "effects effect blur maybe", "effects effect blur",
                "effects preset night -1", "effects unknown"))
            assertNotEquals(ScreenEffectsGenCom.NO_EFFECTS, commands.execute(line).getMessage(), line);
        assertTrue(commands.complete("effects ").getCandidates().containsAll(
                List.of("on", "off", "effect", "intensity", "preset", "neutral")));
    }

    @Test
    void theNeutralTableIsWrittenToGradeIt(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("made").resolve("neutral.png");
        CommandResult result = commands.execute("effects neutral \"" + file.toString().replace('\\', '/')
                + "\" --size 8");
        assertTrue(result.isSuccess(), result.getMessage());
        BufferedImage image = ImageIO.read(file.toFile());
        assertEquals(8, LutStrip.SizeOf(image.getWidth(), image.getHeight()));
        assertEquals(0xFFFFFFFF, image.getRGB(63, 7));
        assertFalse(commands.execute("effects neutral --size 1").isSuccess());
    }
}
