package io.github.mightycode.mightylib.utils.enginecommand.internal;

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

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command light (DEV) without a scene: its syntax, and every branch refused without a lighting (a lighting needs
// GL: Lighting2DGLTest of the kit runs it on one)
@ExtendWith(BareEngineExtension.class)
class LightCommandsTest {
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new LightGenCom(() -> null), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    @Test
    void withoutLightingEveryBranchIsRefused() {
        for (String line : List.of("light", "light ambient 0.2 0.2 0.2", "light dither on", "light off", "light on",
                "light shadows off", "light shadows on", "light edge hard", "light edge smooth", "light show occlusion",
                "light show occlusion on", "light show occlusion off")) {
            CommandResult result = commands.execute(line);
            assertFalse(result.isSuccess(), line);
            assertEquals(LightGenCom.NO_LIGHTING, result.getMessage(), line);
        }
    }

    @Test
    void theGpuTimeIsReadableBeforeItsFirstResult() {
        assertEquals("0.167 ms GPU", LightGenCom.GpuTime(0.1669));
        assertEquals("0.000 ms GPU", LightGenCom.GpuTime(0));
        assertEquals("GPU time not measured yet", LightGenCom.GpuTime(-1));
    }

    @Test
    void theArgumentsAreChecked() {
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light ambient 2 0 0").getMessage(),
                "refused by its syntax, from 0 to 1");
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light dither maybe").getMessage());
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light ambient 0.5").getMessage(), "three values");
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light shadows").getMessage(), "on or off");
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light edge").getMessage(), "hard or smooth");
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light edge soft").getMessage());
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light show lights").getMessage());
        assertNotEquals(LightGenCom.NO_LIGHTING, commands.execute("light show occlusion maybe").getMessage());
    }

    @Test
    void completion() {
        assertTrue(commands.complete("light ").getCandidates().containsAll(List.of("ambient", "dither", "on", "off")));
        assertTrue(commands.complete("light dither ").getCandidates().containsAll(List.of("on", "off")));
        assertTrue(commands.complete("light ").getCandidates().containsAll(List.of("shadows", "show", "edge")));
        assertTrue(commands.complete("light edge ").getCandidates().containsAll(List.of("hard", "smooth")));
        assertTrue(commands.complete("light show ").getCandidates().contains("occlusion"));
        assertTrue(commands.complete("light show occlusion ").getCandidates().containsAll(List.of("on", "off")));
    }
}
