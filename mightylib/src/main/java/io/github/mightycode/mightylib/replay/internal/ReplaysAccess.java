package io.github.mightycode.mightylib.replay.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.replay.Replays;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.json.JSONObject;

import java.nio.file.Path;

/** What the engine tells the replays, and what it asks them (AccessSlot). Main thread. */
public final class ReplaysAccess {
    private ReplaysAccess() {}

    public interface IReplaysAccess {
        // recording: each scene is recorded from the first one on
        Replays create(Engine engine, boolean recording);

        // ---- In a tick ----

        // Before anything of the tick: the real nanoseconds it lasts in the replay, -1 for the clock
        long beginTick(Replays replays);

        // The inputs of the tick are read, nobody used them yet
        void inputsRead(Replays replays);

        void endTick(Replays replays);

        // After a tick: another one at once (a replay played faster), workNanos spent in the ticks of this turn
        boolean isTickDue(Replays replays, long workNanos);

        // ---- The scenes of the main context ----

        // Between the unload of the previous scene (none for the first one) and the start of this one
        void sceneChanging(Replays replays, Scene next, String[] args);

        // Just before launch
        void sceneLaunching(Replays replays, Scene scene);

        // Its loading is over: its first tick is the next one
        void sceneShown(Replays replays, Scene scene);

        // ---- The engine ----

        // The ticks are those of a replay
        boolean isReplaying(Replays replays);

        // The focus of the main window in the tick replayed, while isReplaying
        boolean isReplayFocused(Replays replays);

        // The engine stops on this exception (null without one): the run written in the folder of the player; null
        // when nothing was recorded or it can't be written
        Path failed(Replays replays, Throwable error);

        // The engine stops, nothing is unloaded yet: the replay ends, the player has their save and options again. True
        // when the scene in progress is the one of a replay
        boolean stopping(Replays replays);

        // At the end of the last tick of a replay: the change of scene its scene asks is not done. The next scene would
        // start with the save of the player, not the one the replay had
        boolean isLastTick(Replays replays);

        // What the title of the window says of the replay in progress, empty without any
        String title(Replays replays);

        // Of a replay, for the command
        JSONObject describe(Replay replay);
    }

    private static final AccessSlot<IReplaysAccess> REPLAYS = new AccessSlot<>(Replays.class);

    public static IReplaysAccess replays() { return REPLAYS.get(); }

    public static void setReplays(IReplaysAccess access) { REPLAYS.set(access); }
}
