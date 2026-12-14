package io.github.mightycode.mightylib.main.internal;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Label;
import jdk.jfr.Name;

/**
 * Java Flight Recorder event around the display of a frame (buffer swap excluded).
 * Nearly free when no recording is running. See docs/debug-tools.md (profiling) to record and read it.
 */
@Name("mightylib.Frame")
@Label("Frame")
@Category("MightyLibrary")
@Description("Display of a frame, buffer swap excluded")
public final class FrameEvent extends jdk.jfr.Event {
}
