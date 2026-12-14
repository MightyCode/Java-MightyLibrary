package io.github.mightycode.mightylib.inputs;

// No real gamepad: the option none, and the engines of the test kit (no library is started for them)
final class NoGamepadSource implements IGamepadSource {
    @Override public EGamepadBackend backend() { return EGamepadBackend.NONE; }
    @Override public void setConnectionCallback(IConnectionCallback callback) { /* Nothing ever connects */ }
    @Override public boolean isPresent(int slot) { return false; }
    @Override public boolean isGamepad(int slot) { return false; }
    @Override public String getName(int slot) { return ""; }
    @Override public String getGuid(int slot) { return ""; }
    @Override public boolean read(int slot, boolean[] buttons, float[] axes) { return false; }
    // Nothing to map
    @Override public boolean addMappings(String mappings) { return true; }
    @Override public void free() { /* Nothing started */ }
}
