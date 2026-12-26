package io.github.mightycode.mightylib.utils.math.color;

import org.joml.Vector3f;
import org.joml.Vector4f;

import java.awt.*;

/**
 * An RGBA color, each component from 0 to 1.
 */
public final class Color4f extends Vector4f {

    public Color4f() {
        this(1.0f);
    }

    public Color4f(float color) {
        this(color, color, color, 1.0f);
    }

    public Color4f(Vector3f color, float alpha) {
        this(color.x, color.y, color.z, alpha);
    }

    public Color4f(float r, float g, float b, float a) {
        super(r, g, b, a);
    }

    public Color4f(Color awtColor) {
        super(
                awtColor.getRed() / 255.0f,
                awtColor.getGreen() / 255.0f,
                awtColor.getBlue() / 255.0f,
                awtColor.getAlpha() / 255.0f
        );
    }

    /**
     * The color of "#rrggbb" (opaque) or "#rrggbbaa", two hexadecimal digits by component, in either case.
     *
     * @throws IllegalArgumentException for another text
     */
    public Color4f(String hexCode) {
        super();
        if ((hexCode.length() != 7 && hexCode.length() != 9) || hexCode.charAt(0) != '#')
            throw notHex(hexCode);
        x = component(hexCode, 1);
        y = component(hexCode, 3);
        z = component(hexCode, 5);
        w = hexCode.length() == 9 ? component(hexCode, 7) : 1.0f;
    }

    // Digit by digit: Integer.parseInt also takes a sign ("+1")
    private static float component(String hexCode, int at) {
        int high = Character.digit(hexCode.charAt(at), 16);
        int low = Character.digit(hexCode.charAt(at + 1), 16);
        if (high < 0 || low < 0)
            throw notHex(hexCode);
        return (high * 16 + low) / 255f;
    }

    private static IllegalArgumentException notHex(String hexCode) {
        return new IllegalArgumentException("Expected #rrggbb or #rrggbbaa, got ->" + hexCode + "<-");
    }

    public float getR() {
        return x;
    }

    public void setR(float r) {
        this.x = r;
    }
    public void setR255(float r) { setR(r / 255); }

    public int getR255(){
        return (int) (x * 255);
    }

    public float getG() {
        return y;
    }

    public void setG(float g) {
        this.y = g;
    }
    public void setG255(float g) { setG(g / 255); }

    public int getG255(){
        return (int) (y * 255);
    }

    public float getB() {
        return z;
    }

    public void setB(float b) {
        this.z = b;
    }
    public void setB255(float b) { setB(b / 255); }

    public int getB255(){
        return (int) (z * 255);
    }

    public float getA() {
        return w;
    }

    public void setA(float a) {
        this.w = a;
    }
    public void setA255(float a) { setA(a / 255); }

    public int getA255(){
        return (int) (w * 255);
    }

    public void setColor(Vector4f color){
        set(color);
    }

    public void setColorBased256(Vector4f color){
        setColor(new Vector4f(color).div(255f));
    }

    public void setColor(Vector3f color){
        setColor(new Vector4f(color, 1.0f));
    }

    public void setColorBased256(Vector3f color){
        setColor(new Vector3f(color).div(255f));
    }

    public void setColor(float f){
        setColor(new Vector3f(f));
    }

    public void setColorBased256(float x){
        setColor(x / 255f);
    }

    public Color toColorAwt() {
        return new Color(
                clamp01(x) * 255.0f / 255.0f,
                clamp01(y) * 255.0f / 255.0f,
                clamp01(z) * 255.0f / 255.0f,
                clamp01(w) * 255.0f / 255.0f
        );
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    // From 0 to 255: a component out of its limits never spills over the next one of a packed color
    private static int toByte(float component) {
        return (int) (clamp01(component) * 255);
    }

    public Color4f blend(Color4f otherColor, float amount){
        return new Color4f(
                getR() * (1 - amount) + otherColor.getR() * amount,
                getG() * (1 - amount) + otherColor.getG() * amount,
                getB() * (1 - amount) + otherColor.getB() * amount,
                getA() * (1 - amount) + otherColor.getA() * amount);
    }

    /** {@code #RRGGBBAA}, each component limited to 0 and 1. */
    public String toHex() {
        return String.format("#%02X%02X%02X%02X", toByte(x), toByte(y), toByte(z), toByte(w));
    }

    public Vector3f toHSL() {
        float r = x;
        float g = y;
        float b = z;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float h, s, l = (max + min) / 2;

        if (max == min) {
            h = s = 0; // achromatic
        } else {
            float d = max - min;
            s = l > 0.5 ? d / (2 - max - min) : d / (max + min);

            if (max == r) {
                h = (g - b) / d + (g < b ? 6 : 0);
            } else if (max == g) {
                h = (b - r) / d + 2;
            } else {
                h = (r - g) / d + 4;
            }
            h /= 6;
        }

        return new Vector3f(h, s, l);
    }

    /** {@code 0xRRGGBB}, each component limited to 0 and 1. */
    public int toIntRGB() {
        return (toByte(x) << 16) | (toByte(y) << 8) | toByte(z);
    }

    /** {@code 0xRRGGBBAA}, each component limited to 0 and 1. */
    public int toIntRGBA() {
        return (toByte(x) << 24) | (toByte(y) << 16) | (toByte(z) << 8) | toByte(w);
    }

    public Color4f copy(){
        return new Color4f(x, y, z, w);
    }

    @Override
    public String toString() {
        return String.format("Color4f[r=%.2f, g=%.2f, b=%.2f, a=%.2f]", getR(), getG(), getB(), getA());
    }
}
