package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import org.lwjgl.BufferUtils;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;

/**
 * An image as a resource, for the icon of the windows.
 */
public final class Icon extends SingleSourceDataType {
    private int width;
    private int height;

    private BufferedImage tempImg;
    // RGBA, rows from the top; null until loaded
    private ByteBuffer pixels;

    public Icon(String dataName, String path) {
        super(TYPE_SET_UP.MAIN_CONTEXT, dataName, path);

        tempImg = null;
    }

    @Override
    protected DataType createReloadCopy() {
        return new Icon(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        Icon other = (Icon) copy;

        int otherWidth = other.width, otherHeight = other.height;
        other.width = width;
        other.height = height;
        width = otherWidth;
        height = otherHeight;

        ByteBuffer otherPixels = other.pixels;
        other.pixels = pixels;
        pixels = otherPixels;
    }

    public void setBufferedImage(BufferedImage img){
        tempImg = img;
    }

    @Override
    protected boolean internLoad() {
        int[] argb = new int[tempImg.getHeight() * tempImg.getWidth()];

        tempImg.getRGB(0, 0, tempImg.getWidth(), tempImg.getHeight(), argb, 0, tempImg.getWidth());

        ByteBuffer byteBuffer = BufferUtils.createByteBuffer(tempImg.getWidth() * tempImg.getHeight() * 4);

        this.width = tempImg.getWidth();
        this.height = tempImg.getHeight();

        for (int a = 0; a < height; ++a) {
            for (int b = 0; b < width; ++b) {
                int pixel = argb[a * width + b];
                byteBuffer.put((byte) ((pixel >> 16) & 0xFF));
                byteBuffer.put((byte) ((pixel >> 8)  & 0xFF));
                byteBuffer.put((byte) ((pixel        & 0xFF)));
                byteBuffer.put((byte) ((pixel >> 24) & 0xFF));
            }
        }

        byteBuffer.flip();
        tempImg = null;
        this.pixels = byteBuffer;

        return true;
    }

    public int getWidth(){ return width; }
    public int getHeight(){ return height; }

    /** The pixels, RGBA (a byte per channel), rows from the top, read only; null until loaded. */
    public ByteBuffer getPixels() {
        return pixels == null ? null : pixels.asReadOnlyBuffer();
    }

    @Override
    public void internUnload() {
        pixels = null;
    }
}
