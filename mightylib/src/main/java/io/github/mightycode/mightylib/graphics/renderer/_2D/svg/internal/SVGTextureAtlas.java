package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetInteger;

/*
 * The textures of the SVG images (ISVGTextureBackend with OpenGL), main thread, main context: square pages of
 * min(2048, GL_MAX_TEXTURE_SIZE) texels shared by the images (SVGAtlasPacker: shelves, a margin of a texel around each
 * region), an image of more than half a page on an axis in a texture of its own at its size. Each page and texture has
 * its material (texture2D, premultiplied blending, linear filter, no mipmaps: they would blend the neighbour regions),
 * so the quads of a page and of a camera make one draw call. The textures belong to the share group of the contexts;
 * the framebuffer of the rasterization to the main context. A place given back is reused, and a page left empty
 * deleted, SVGAtlasPacker.FRAMES_BEFORE_REUSE frames later (the frames the GPU may still draw with it). Without page
 * nor texture left, the objects of the rasterization are deleted too (framebuffer, work textures, quad, programs),
 * made again by the next image.
 */
public final class SVGTextureAtlas implements ISVGTextureBackend {
    public static final int MAX_PAGE_SIZE = 2048;

    private final SVGAtlasPacker packer;
    private final SVGRasterizer rasterizer;
    private final int maxTextureSize;
    // By slot of the packer: the texture of the page and its material, 0 and null for a slot not used
    private final List<Page> pages = new ArrayList<>();
    // The large images, and those given back with their frame (deleted later)
    private final List<OwnTexture> ownTextures = new ArrayList<>();
    private final List<OwnTexture> releasedOwn = new ArrayList<>();
    private final List<Long> releasedFrames = new ArrayList<>();

    // With the main context current (the engine sets it up with OpenGL)
    // gradientRows: those of the cache of the geometries, sent before an image that reads them
    public SVGTextureAtlas(Engine engine, GLResources glResources, Resources resources, SVGGradientRows gradientRows) {
        maxTextureSize = glGetInteger(GL_MAX_TEXTURE_SIZE);
        packer = new SVGAtlasPacker(Math.min(MAX_PAGE_SIZE, maxTextureSize));
        rasterizer = new SVGRasterizer(engine, glResources, resources, gradientRows);
    }

    @Override
    public int maxTextureSize() {
        return maxTextureSize;
    }

    public int pageSize() {
        return packer.pageSize();
    }

    @Override
    public boolean place(SVGTextureImage image, long frame) {
        int width = image.width(), height = image.height();
        if (width > maxTextureSize || height > maxTextureSize)
            return false;
        if (!packer.fits(width, height)) {
            OwnTexture own = new OwnTexture(width, height, SVGRasterizer.NewTexture(width, height, GL_LINEAR));
            rasterizer.clearTexture(own.texture, width, height);
            own.material = NewMaterial(own);
            ownTextures.add(own);
            image.place(own, own.material, 0f, 0f, 1f, 1f);
            return true;
        }
        SVGAtlasPacker.Region region = packer.allocate(width, height, frame);
        Page page = page(region.page());
        float size = packer.pageSize();
        image.place(region, page.material, region.x() / size, region.y() / size, (region.x() + width) / size,
                (region.y() + height) / size);
        return true;
    }

    // The page of a slot, made when the packer opened it
    private Page page(int slot) {
        while (pages.size() <= slot)
            pages.add(null);
        Page page = pages.get(slot);
        if (page == null) {
            int size = packer.pageSize();
            page = new Page(slot, size, SVGRasterizer.NewTexture(size, size, GL_LINEAR));
            rasterizer.clearTexture(page.texture, size, size);
            page.material = NewMaterial(page);
            pages.set(slot, page);
        }
        return page;
    }

    private static Material NewMaterial(IRenderTextureBindable texture) {
        Material material = new Material(EngineResources.TEXTURE_2D);
        material.setMainTexture(texture);
        material.setBlendMode(EBlendMode.PREMULTIPLIED);
        material.retain();
        return material;
    }

    @Override
    public void release(SVGTextureImage image, long frame) {
        Object placement = image.placement();
        if (placement instanceof SVGAtlasPacker.Region) {
            packer.release((SVGAtlasPacker.Region) placement, frame);
        } else if (placement instanceof OwnTexture) {
            ownTextures.remove(placement);
            releasedOwn.add((OwnTexture) placement);
            releasedFrames.add(frame);
        }
    }

    @Override
    public boolean rasterize(SVGTextureImage image, ISVGImageSource source) {
        Object placement = image.placement();
        if (placement instanceof SVGAtlasPacker.Region) {
            SVGAtlasPacker.Region region = (SVGAtlasPacker.Region) placement;
            return rasterizer.rasterize(image, source, pages.get(region.page()).texture, region.x(), region.y());
        }
        if (placement instanceof OwnTexture)
            return rasterizer.rasterize(image, source, ((OwnTexture) placement).texture, 0, 0);
        return false;
    }

    @Override
    public void beginFrame(long frame) {
        packer.collect(frame);
        for (int slot = 0; slot < pages.size(); ++slot) {
            Page page = pages.get(slot);
            if (page != null && !packer.pageUsed(slot)) {
                page.delete();
                pages.set(slot, null);
            }
        }
        while (!releasedOwn.isEmpty() && releasedFrames.get(0) + SVGAtlasPacker.FRAMES_BEFORE_REUSE <= frame) {
            releasedOwn.remove(0).delete();
            releasedFrames.remove(0);
        }
        // Nothing left: the objects of the rasterization too (made again by the next image)
        if (pageCount() == 0 && ownTextures.isEmpty() && releasedOwn.isEmpty())
            rasterizer.close();
    }

    @Override
    public long bytes() {
        long bytes = rasterizer.workBytes();
        for (Page page : pages) {
            if (page != null)
                bytes += 4L * page.size * page.size;
        }
        for (OwnTexture own : ownTextures)
            bytes += 4L * own.width * own.height;
        for (OwnTexture own : releasedOwn)
            bytes += 4L * own.width * own.height;
        return bytes;
    }

    @Override
    public int pageCount() {
        int count = 0;
        for (Page page : pages)
            count += page != null ? 1 : 0;
        return count;
    }

    @Override
    public int ownTextureCount() {
        return ownTextures.size() + releasedOwn.size();
    }

    public int workTextureCount() {
        return rasterizer.workTextureCount();
    }

    // The slots of the pages (used or not: pageExists)
    public int pageSlots() {
        return pages.size();
    }

    public boolean pageExists(int slot) {
        return slot >= 0 && slot < pages.size() && pages.get(slot) != null;
    }

    // The texels of the shelves of a page
    public long usedTexels(int slot) {
        return packer.usedTexels(slot);
    }

    public int regionCount() {
        return packer.regionCount();
    }

    /*
     * The texels of a page (RGBA from its first row, 4 bytes each, premultiplied as stored: sRGB values), main thread;
     * null for a slot without page
     */
    public ByteBuffer readPage(int slot) {
        if (!pageExists(slot))
            return null;
        return SVGRasterizer.Read(pages.get(slot).texture, packer.pageSize(), packer.pageSize());
    }

    // The texels of the texture of an image (its page or its own texture), its whole texture
    public ByteBuffer readImageTexture(SVGTextureImage image) {
        Object placement = image.placement();
        if (placement instanceof SVGAtlasPacker.Region)
            return readPage(((SVGAtlasPacker.Region) placement).page());
        if (placement instanceof OwnTexture) {
            OwnTexture own = (OwnTexture) placement;
            return SVGRasterizer.Read(own.texture, own.width, own.height);
        }
        return null;
    }

    @Override
    public void close() {
        for (Page page : pages) {
            if (page != null)
                page.delete();
        }
        pages.clear();
        for (OwnTexture own : ownTextures)
            own.delete();
        ownTextures.clear();
        for (OwnTexture own : releasedOwn)
            own.delete();
        releasedOwn.clear();
        releasedFrames.clear();
        rasterizer.close();
    }

    // A texture of the atlas, bound as the main texture of its material
    private abstract static class AtlasTexture implements IRenderTextureBindable {
        final int texture;
        final int width, height;
        Material material;

        AtlasTexture(int width, int height, int texture) {
            this.width = width;
            this.height = height;
            this.texture = texture;
        }

        @Override
        public void bindRenderTexture(int position) {
            GLContext.currentState().bindTexture(position, GL_TEXTURE_2D, texture);
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public int getRenderTextureId() {
            return texture;
        }

        void delete() {
            if (material != null) {
                material.release();
                material = null;
            }
            GenDeleteResources.DeleteTexture(texture);
        }
    }

    private static final class Page extends AtlasTexture {
        final int slot;
        final int size;

        Page(int slot, int size, int texture) {
            super(size, size, texture);
            this.slot = slot;
            this.size = size;
        }

        @Override
        public String toString() {
            return "SVG atlas page " + slot;
        }
    }

    private static final class OwnTexture extends AtlasTexture {
        OwnTexture(int width, int height, int texture) {
            super(width, height, texture);
        }

        @Override
        public String toString() {
            return "SVG texture " + width + " x " + height;
        }
    }
}
