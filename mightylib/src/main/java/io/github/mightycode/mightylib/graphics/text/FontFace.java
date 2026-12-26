package io.github.mightycode.mightylib.graphics.text;

import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.joml.Vector2f;

/**
 * A font as a resource: its atlas texture and its characters, which measure and place a text.
 */
public final class FontFace extends SingleSourceDataType {
    // Folder of the fonts, in the folder of the resources
    static final String FONTS_FOLDER = "textures/fonts/";
    private final String name;
    private final TextureData fontAtlas;
    private FontFile fontFile;

    // Reload copy: same atlas, the font file read again
    private FontFace(FontFace original) {
        super(TYPE_SET_UP.THREAD_CONTEXT, original.getDataName(), original.path());
        name = original.name;
        fontAtlas = original.fontAtlas;
        fontFile = createFile();
    }

    @Override
    protected DataType createReloadCopy() {
        return validPath() ? new FontFace(this) : null;
    }

    @Override
    protected void swapContent(DataType copy) {
        FontFace other = (FontFace) copy;
        FontFile otherFile = other.fontFile;
        other.fontFile = fontFile;
        fontFile = otherFile;
    }

    FontFace(Resources resources, String fontFaceName, String textureName, String infoPath) {
        super(TYPE_SET_UP.THREAD_CONTEXT, fontFaceName, FONTS_FOLDER + infoPath);

        name = fontFaceName;
        // A texture of colors, as textures.json declares it (srgb by default): the coverage of the characters is in
        // its alpha, never decoded, and a colored atlas is read like a sprite (textureIn), alone or batched
        fontAtlas = resources.getResource(TextureData.class, textureName);
        if (fontAtlas == null)
            throw new IllegalArgumentException("The font " + fontFaceName + " names an unknown texture: " + textureName);

        fontFile = createFile();
    }

    private FontFile createFile() {
        FontFile file = new FontFile(path());
        file.setNearest(fontAtlas.getDefaultAspectTexture() == TextureParameters.PIXEL_ART_PARAMETERS);
        return file;
    }

    // Fallback font (FontLoader.createFallback): no file, the characters are given
    FontFace(TextureData atlas, FontFile generatedFile) {
        super(TYPE_SET_UP.THREAD_CONTEXT, Resources.FALLBACK_NAME, null);

        name = Resources.FALLBACK_NAME;
        fontAtlas = atlas;

        fontFile = generatedFile;
    }

    /**
     * Compute the size of given text
     * @param text Text's size to compute
     * @param fontSize Size of the font
     *
     * @return A vector representing the size of the text (in px)
     */
    public Vector2f computeSize(String text, float fontSize){
        Vector2f result = new Vector2f();
        Vector2f currentCharOffset = new Vector2f();

        char chr;
        int numberLine = 1;

        for (int i = 0; i < text.length(); i++) {
            chr = text.charAt(i);

            if (chr == '\n'){
                result.x = Math.max(result.x, currentCharOffset.x);
                currentCharOffset.x = 0;
                ++numberLine;
            } else {
                currentCharOffset.x += (float) (getFontFile().getCharacter(chr).getxAdvance() * fontSize);
            }
        }

        result.x = Math.max(result.x, currentCharOffset.x);

        result.y += (float) (getFontFile().getLineHeight() * fontSize * numberLine);

        return result;
    }

    public String getFontName(){
        return name;
    }

    /**
     * Get font atlas texture.
     *
     * @return fontAtlas.
     */
    public TextureData getTexture() {
        return fontAtlas;
    }

    /**
     * Get font file.
     *
     * @return fontFile.
     */
    public FontFile getFontFile() {
        return fontFile;
    }

    @Override
    protected boolean internLoad() { return true; }

    @Override
    public void internUnload() {}
}
