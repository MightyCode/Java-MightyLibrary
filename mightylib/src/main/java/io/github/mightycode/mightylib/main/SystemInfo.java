package io.github.mightycode.mightylib.main;

import org.lwjgl.glfw.GLFW;

/**
 * Access to the system from a window: its clipboard.
 */
public final class SystemInfo {
    private final WindowInfo info;

    public SystemInfo(WindowInfo info){
        this.info = info;
    }

    public String getClipboardContent(){
        return GLFW.glfwGetClipboardString(info.getWindowId());
    }

    public void setClipboardContent(String str){
        GLFW.glfwSetClipboardString(info.getWindowId(), str);
    }
}
