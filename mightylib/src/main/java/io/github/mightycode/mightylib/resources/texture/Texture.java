package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.surface.IGLBindable;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL21.GL_SRGB8_ALPHA8;

/**
 * The OpenGL texture of a TextureData, sent in strips for a big one, sent again when its data is reloaded, transparent
 * while it loads, replaced by the fallback texture when it failed. A subclass for another data (a layered texture)
 * redefines the hooks fallbackDataType, getWidth and getHeight, and if needed load, reload and unload (calling super).
 */
public class Texture extends GLElement implements IGLBindable, IRenderTextureBindable {
    // 2D textures bigger than this are sent in several steps, by strips of rows, so a frame never waits for a whole texture
    private static final int BIG_TEXTURE_BYTES = 4 * 1024 * 1024;
    // Size of a strip: what the measured speed allows in the time left, within these bounds.
    // The minimum is sent even when no time is left, the maximum keeps a forced step short.
    private static final int MIN_STRIP_BYTES = 256 * 1024;
    private static final int MAX_STRIP_BYTES = 4 * 1024 * 1024;

    private final TextureData data;
    private int textureId;
    // Rows already sent, for a big texture sent by strips
    private int uploadedRows;
    // Version of the data in textureId
    private int uploadedVersion;
    // Size of the data in textureId: the data may already have the size of its next version
    private int uploadedWidth, uploadedHeight;
    // Hot reload: the new version is sent in this texture, which replaces textureId once complete
    private int pendingId = -1;
    private int pendingRows;
    private int pendingVersion;

    private int qualityType;

    private int textureType;

    // Belongs to the engine of the view that creates it (the explicit Resources constructors choose another)
    private final Resources resources;

    public Texture(String name) {
        this(Views.engine().resources(), name);
    }

    // A missing texture would wait forever to be loaded (and block a loading screen): the fallback replaces it
    public Texture(Resources resources, String name) {
        this(resources, resources.getResourceOrFallback(TextureData.class, name));
    }

    public Texture(TextureData data) {
        this(Views.engine().resources(), data);
    }

    public Texture(Resources resources, TextureData data) {
        this.resources = resources;
        this.data = data;
        if (data != null)
            addResourceDependency(data);

        textureId = -1;
    }

    public final void setAspectTexture(int aspectTexture){
        this.qualityType = aspectTexture;
    }

    public final void bindRenderTexture() {
        bindRenderTexture(0);
    }

    @Override
    public final void bindRenderTexture(int texturePos) {
        // Active the texture to right position
        GLContext.currentState().activeTexture(texturePos);
        if (isLoaded()){
            checkVersion();
            GLContext.currentState().bindTexture(textureType, textureId);

            // Called for each draw: avoid building the message when checks are disabled
            if (Logger.isGLErrorCheck())
                Logger.CheckOpenGLError("Bind texture : " + data.getDataName() + " , texture id : " + textureId + " , texture type : " + textureType);
        // Failed: the fallback texture instead; still loading: a transparent one
        } else {
            GLContext.currentState().bindTexture(GL_TEXTURE_2D, getFallbackId());
        }
    }

    /**
     * Storage of a texture: an sRGB picture is decoded to linear by the card when it is read (and filtered in
     * linear), a linear data map is read as it is.
     */
    public static int InternalFormat(ETextureColorSpace colorSpace) {
        return colorSpace == ETextureColorSpace.SRGB ? GL_SRGB8_ALPHA8 : GL_RGBA8;
    }

    // Its data was reloaded: sent again by GLResources, the current version is used meanwhile
    private void checkVersion() {
        if (data.isLoaded() && data.getVersion() != uploadedVersion)
            requestReload();
    }

    @Override
    protected boolean reload(int remainingMilliseconds) {
        // Being read again in place (no reload copy): the current version stays until the data is loaded
        if (!data.isLoaded())
            return true;

        int version = data.getVersion();
        if (pendingId == -1 && version == uploadedVersion)
            return true;

        // Changed again while being sent: start again with the latest version
        if (pendingId != -1 && pendingVersion != version)
            deletePending();

        if (pendingId == -1) {
            pendingId = GenDeleteResources.GenTexture();
            pendingVersion = version;
            GLContext.currentState().bindTexture(textureType, pendingId);

            if (isSentByStrips()) {
                glTexImage2D(textureType, 0, InternalFormat(data.getColorSpace()), data.getWidth(), data.getHeight(), 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
                pendingRows = 0;
            } else {
                glTexImage2D(textureType, 0, InternalFormat(data.getColorSpace()), data.getWidth(), data.getHeight(), 0, GL_RGBA, GL_UNSIGNED_BYTE, data.getData());
                pendingRows = data.getHeight();
            }
            Logger.CheckOpenGLError("Send texture again : " + data.getDataName());
        } else {
            GLContext.currentState().bindTexture(textureType, pendingId);
        }

        if (pendingRows < data.getHeight())
            pendingRows = sendStrips(pendingRows, remainingMilliseconds);

        if (pendingRows < data.getHeight())
            return false;

        GenDeleteResources.DeleteTexture(textureId);
        textureId = pendingId;
        pendingId = -1;
        uploadedVersion = pendingVersion;
        uploadedWidth = data.getWidth();
        uploadedHeight = data.getHeight();
        finishLoad();

        return true;
    }

    private void deletePending() {
        if (pendingId != -1) {
            GenDeleteResources.DeleteTexture(pendingId);
            pendingId = -1;
        }
    }

    /**
     * The data type whose fallback element is bound when this texture failed (see GLResources.fallback):
     * the type of its data by default. A texture made from a data owned by another one (the picture a data builds)
     * gives the type of the owner, to show the fallback of the owner.
     */
    protected Class<? extends DataType> fallbackDataType() {
        return data != null ? data.getClass() : TextureData.class;
    }

    // Failed: the texture of the fallback of its data type (the checkerboard for TextureData), transparent until that
    // one is sent. Still loading: transparent
    private int getFallbackId() {
        if (!isPending()) {
            GLElement element = glResources().fallback(fallbackDataType());
            if (element instanceof Texture && element != this && element.isLoaded())
                return ((Texture) element).textureId;
        }

        return placeholders().placeholderId();
    }

    // Shared by the textures of the GLResources: placeholders, upload buffers
    private TexturePlaceholders placeholders() {
        return GraphicsAccess.glResources().shared(glResources(), TexturePlaceholders.class, TexturePlaceholders::new);
    }

    // Data giving the size: the fallback one while this one is not loaded
    private TextureData sizeData() {
        return resources.usable(TextureData.class, data);
    }

    private boolean isSentByStrips() {
        return textureType == GL_TEXTURE_2D && (long) data.getWidth() * data.getHeight() * 4 > BIG_TEXTURE_BYTES;
    }

    /**
     * Small textures are sent at once. Big ones are sent by strips of rows while time is left in the frame
     * (at least one strip): false is returned until the last strip, the loading continues at the next frame.
     */
    @Override
    public boolean load(int remainingMilliseconds) {
        if (data == null) {
            return false;
        }

        // Called again on a loaded texture: send it again
        if (isLoaded())
            unload(remainingMilliseconds);

        // Reloaded while being sent by strips: start again with the latest version
        if (textureId != -1 && data.getVersion() != uploadedVersion)
            unload(remainingMilliseconds);

        try {
            if (textureId == -1) {
                qualityType = data.defaultAspectTexture;
                textureType = data.defaultTextureType;

                // Made with the first texture of the engine, not by the scene that first draws one still loading
                placeholders().placeholderId();
                textureId = GenDeleteResources.GenTexture();
                uploadedRows = 0;
                uploadedVersion = data.getVersion();
                uploadedWidth = data.getWidth();
                uploadedHeight = data.getHeight();

                GLContext.currentState().bindTexture(this.textureType, textureId);
                Logger.CheckOpenGLError("Bind texture : " + data.getDataName() + " , texture id : " + textureId + " , texture type : " + textureType + " , quality type : " + qualityType + " , path : " + data.path() + " width : " + data.getWidth() + " , height : " + data.getHeight());

                if (!isSentByStrips()) {
                    glTexImage2D(this.textureType, 0, InternalFormat(data.getColorSpace()), data.getWidth(), data.getHeight(), 0, GL_RGBA, GL_UNSIGNED_BYTE, data.getData());
                    Logger.CheckOpenGLError("Set texture data : " + data.getDataName());

                    finishLoad();
                    return true;
                }

                // Memory reserved now, filled by the strips
                glTexImage2D(this.textureType, 0, InternalFormat(data.getColorSpace()), data.getWidth(), data.getHeight(), 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
                Logger.CheckOpenGLError("Reserve texture : " + data.getDataName());
            } else {
                GLContext.currentState().bindTexture(this.textureType, textureId);
            }

            uploadedRows = sendStrips(uploadedRows, remainingMilliseconds);

            if (uploadedRows < data.getHeight())
                return false;

            finishLoad();
            return true;
        } catch (Exception e) {
            Logger.LogException("Can't create the texture " + data.path(), e);
            GenDeleteResources.DeleteTexture(textureId);
            textureId = -1;

            return false;
        }
    }

    // Send rows of the data from this one to the bound texture while time is left (at least one strip): the next row
    private int sendStrips(int fromRow, int remainingMilliseconds) {
        int width = data.getWidth();
        int height = data.getHeight();
        int rowBytes = width * 4;
        int sentRows = fromRow;
        long start = System.nanoTime();
        // Its loadingIdle frees the upload buffers once nothing is left to send
        placeholders();
        // The upload of the engine of the current context: its mode, its buffers, its measured speed
        TextureUploader uploader = TextureUploader.current();

        do {
            double leftMilliseconds = remainingMilliseconds - (System.nanoTime() - start) / 1e6;
            long stripBytes = (long) Math.max(MIN_STRIP_BYTES,
                    Math.min(MAX_STRIP_BYTES, uploader.bytesPerMillisecond() * leftMilliseconds));
            int rows = (int) Math.max(1, Math.min(height - sentRows, stripBytes / rowBytes));

            ByteBuffer strip = data.getData().duplicate();
            strip.position(sentRows * rowBytes);
            strip.limit((sentRows + rows) * rowBytes);

            long stripStart = System.nanoTime();
            uploader.uploadRows(textureType, sentRows, width, rows, strip);
            Logger.CheckOpenGLError("Send texture strip : " + data.getDataName());
            sentRows += rows;

            double stripMilliseconds = Math.max(0.01, (System.nanoTime() - stripStart) / 1e6);
            uploader.measured((long) rows * rowBytes, stripMilliseconds);
        } while (sentRows < height && (System.nanoTime() - start) / 1e6 < remainingMilliseconds);

        return sentRows;
    }

    private void finishLoad() {
        TextureParameters.applyParameters(this);
        TextureParameters.wrapParameters(this, data.getWrap());
        Logger.CheckOpenGLError("Set texture parameters : " + data.getDataName());
    }

    @Override
    public final int getQualityType(){
        return qualityType;
    }

    public final void setTextureType(int textureType){
        this.textureType = textureType;
    }

    @Override
    public final int getTextureType(){
        return this.textureType;
    }

    @Override
    public final int getRenderTextureId() {
        if (!isLoaded())
            return getFallbackId();

        checkVersion();
        return textureId;
    }

    /**
     * Image pixels per world unit of the data of this texture (TextureData.getPixelsPerUnit), 0 when it is not declared
     * or the texture has no data.
     */
    public final float getPixelsPerUnit() {
        return data == null ? 0f : data.getPixelsPerUnit();
    }

    @Override
    public int getWidth() {
        return isLoaded() ? uploadedWidth : sizeData().getWidth();
    }

    /**
     * Shown with the latest version of its data (false while the new version is sent, or not loaded yet).
     * What is computed from the texture (texture coordinates, sizes) waits for it, not for the data. Asks for the new
     * version to be sent when it is not: what waits for it may draw nothing with it meanwhile (tiles out of the view).
     */
    public final boolean isUpToDate() {
        if (!isLoaded())
            return false;
        checkVersion();
        return data.getVersion() == uploadedVersion;
    }

    @Override
    public int getHeight() {
        return isLoaded() ? uploadedHeight : sizeData().getHeight();
    }

    @Override
    public void unload(int remainingMilliseconds) {
        // The GL texture exists independently of its CPU data, which can already be unloaded
        if (textureId != -1) {
            GenDeleteResources.DeleteTexture(textureId);
            textureId = -1;
        }

        deletePending();
        uploadedRows = 0;
    }
}
