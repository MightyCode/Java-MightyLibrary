package com.example.coins;

import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.MainLoop;

// @start region=main
public final class Main {
    public static void main(String[] args) {
        // Runs the game until its window closes, then returns the exit code
        System.exit(MainLoop.run(createConfig()));
    }

    // The settings of the game, also used by its tests
    public static EngineConfig createConfig() {
        return new EngineConfig()
                .setProjectName("Coin Collector")
                .setWindowSize(800, 600)
                .setStartScene(CoinScene::new)
                // @start region=console
                // DEBUG: the console (key under Escape) and the debug commands. RELEASE before you ship.
                .setMode(EEngineMode.DEBUG);
                // @end
    }
}
// @end
