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

// The command cutout (DEV) without a scene: its syntax, and every branch refused without a cutout image (an image
// needs GL: Cutout2DGLTest of the kit runs it on one)
@ExtendWith(BareEngineExtension.class)
class CutoutCommandsTest {
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new CutoutGenCom(() -> null), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    @Test
    void withoutImageEveryBranchIsRefused() {
        for (String line : List.of("cutout", "cutout show", "cutout show on", "cutout show off", "cutout edge 2",
                "cutout off", "cutout on")) {
            CommandResult result = commands.execute(line);
            assertFalse(result.isSuccess(), line);
            assertEquals(CutoutGenCom.NO_CUTOUT, result.getMessage(), line);
        }
    }

    @Test
    void theArgumentsAreChecked() {
        assertNotEquals(CutoutGenCom.NO_CUTOUT, commands.execute("cutout edge -1").getMessage(), "0 or more");
        assertNotEquals(CutoutGenCom.NO_CUTOUT, commands.execute("cutout edge").getMessage(), "a width");
        assertNotEquals(CutoutGenCom.NO_CUTOUT, commands.execute("cutout show maybe").getMessage());
    }

    @Test
    void completion() {
        assertTrue(commands.complete("cutout ").getCandidates().containsAll(List.of("show", "edge", "on", "off")));
        assertTrue(commands.complete("cutout show ").getCandidates().containsAll(List.of("on", "off")));
    }
}
