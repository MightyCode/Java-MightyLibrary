package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.renderer.RectangularFace;
import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.internal.FramePlacement;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4i;

/**
 * Draws the current frame of an animation on a rectangle, the origin of the frame at its position.
 */
public final class Animation2DRenderer extends MeshRenderer implements IFlashable, ITintable {
    private static final int[] INDICES = RectangularFace.IndicesForSquare();

    private final Vector2f referencePosition;
    private Animator animator;
    private String currentTextureName;
    // The set was loading when the frame was read: the one of the fallback, never drawn
    private boolean waitingForSet;
    private final int positionIndex;
    private final int textureIndex;
    private final int regionIndex;
    // The edges of the frame (left, right, top, bottom): its texture coordinates before the flips, and its region
    private final Vector4f texturePosition;

    private final Vector2f animationScale;

    private final Vector2f offsetRotation;

    private boolean horizontalFlip, verticalFlip;

    // What the mesh has, kept on the CPU for the batched draws
    private float[] positions;
    private final float[] textures;
    // The region of each vertex (the frame, 4 floats each), for the draw alone (texture2D)
    private final float[] regions = new float[16];
    // Box of the positions (view culling), reused
    private final float[] cullBox = new float[4];
    // Reused by each frame change (no allocation)
    private final Vector2i frameSize = new Vector2i();
    private final Vector2i origin = new Vector2i();
    private final Vector3f workVector = new Vector3f();
    private final Vector4i frameBox = new Vector4i();

    public Animation2DRenderer(String shaderName){
        super(shaderName, true);

        animationScale = new Vector2f(1);

        offsetRotation = new Vector2f(0, 0);

        texturePosition = RectangularFace.BasicTexturePosition();

        // The frame changes only write the copy: sent to the GPU only when drawn alone (Mesh.updateVbo)
        getMesh().keepCpuData();
        getMesh().setEboStorage(Mesh.STATIC_STORE);
        getMesh().setEbo(INDICES);
        positions = calculatePosition();
        textures = new float[8];
        texturePos(textures);
        positionIndex = getMesh().addVboFloat(positions, 2, Mesh.DYNAMIC_STORE);
        textureIndex = getMesh().addVboFloat(textures, 2, Mesh.DYNAMIC_STORE);
        regionsOfFrame();
        regionIndex = getMesh().addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, regions, 4, Mesh.DYNAMIC_STORE);

        referencePosition = new Vector2f();

        horizontalFlip = false;
        verticalFlip = false;
    }


    public void init(Animator animator){
        this.animator = animator;

        // The texture first: its pixels per unit size the first frame
        updateTextureChannel();
        updateInfoForFrame();
    }

    // The texture of the usable animation: it changes when the animation changes, or is loaded after its fallback
    private void updateTextureChannel() {
        waitingForSet = animator.getCurrentAnimation().isSetLoading();
        String textureName = animator.getCurrentAnimation().set().textureName();
        if (!textureName.equals(currentTextureName)) {
            currentTextureName = textureName;
            setMainTextureChannel(textureName);
        }
    }


    // Nothing while the set loads; its frame is read here when it ends loading without an update (a paused scene)
    @Override
    public void display() {
        if (waitingForSet) {
            AnimationSetData set = animator.getCurrentAnimation().requestedSet();
            if (set != null && ResourcesAccess.resources().isAwaited(set))
                return;
            updateTextureChannel();
            updateInfoForFrame();
        }

        super.display();
    }

    /** Advances the animation by the duration of the last tick of the engine of the current thread. */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Advances the animation by this time, seconds, and shows its current frame. */
    public void update(float seconds){
        animator.update(seconds);

        String previousTexture = currentTextureName;
        updateTextureChannel();

        if (animator.animationChanged() || !currentTextureName.equals(previousTexture)) {
            updateInfoForFrame();
        } else if (animator.isFrameChanged()){
            updateInfoForFrame();
        }

        animator.lateUpdate();
    }

    // The texture coordinates, position and scale of the current frame (no allocation)
    public void updateInfoForFrame(){
        animator.getCurrentAnimation().currentTexturePosition(texturePosition);
        updateTextures();

        updatePosition();
        this.setScale(this.animationScale);
    }

    public void setPosition(Vector2f position){
        referencePosition.x = position.x;
        referencePosition.y = position.y;

        updatePosition();
    }

    private void updatePosition(){
        Vector3f temp = workVector.set(referencePosition.x, referencePosition.y, 0.0f);

        // The origin of each frame is at the position
        if (animator != null) {
            Animation animation = animator.getCurrentAnimation();
            animation.currentOrigin(horizontalFlip, verticalFlip, origin);
            animation.getFrameSize(frameSize);

            // Frames in image pixels: divided by the pixels per unit of the texture of the animation, else of the camera
            float unit = 1f / imagePixelsPerUnit(getMainTexture());
            temp.x -= origin.x * animationScale.x * unit;
            temp.y -= origin.y * animationScale.y * unit;

            temp.x += frameSize.x * animationScale.x * offsetRotation.x * unit;
            temp.y += frameSize.y * animationScale.y * offsetRotation.y * unit;
        }

        // super call
        setPosition(temp);
    }

    public void setShiftRotation(EDirection direction){
        switch (direction){
            case RightUp:
                setShiftRotation(new Vector2f(0, 0));
                break;
            case Up:
                setShiftRotation(new Vector2f(0.5f, 0));
                break;
            case LeftUp:
                setShiftRotation(new Vector2f(1, 0));
                break;
            case Left:
                setShiftRotation(new Vector2f(1, 0.5f));
                break;
            case LeftDown:
                setShiftRotation(new Vector2f(1, 1));
                break;
            case Down:
                setShiftRotation(new Vector2f(0.5f, 1));
                break;
            case RightDown:
                setShiftRotation(new Vector2f(0, 1));
                break;
            case Right:
                setShiftRotation(new Vector2f(0, 0.5f));
                break;
            case None:
            default:
                setShiftRotation(new Vector2f(0.5f, 0.5f));
                break;
        }
    }

    public void setShiftRotation(Vector2f offsetRotation){
        this.offsetRotation.x = offsetRotation.x;
        this.offsetRotation.y = offsetRotation.y;

        positions = calculatePosition();
        getMesh().updateVbo(positions, positionIndex);
    }

    private void updateTextures() {
        texturePos(textures);
        getMesh().updateVbo(textures, textureIndex);
        regionsOfFrame();
        getMesh().updateVbo(regions, regionIndex);
    }

    // The region of the 4 vertices: the frame, whatever the flips
    private void regionsOfFrame() {
        for (int vertex = 0; vertex < 4; ++vertex) {
            regions[4 * vertex] = texturePosition.x;
            regions[4 * vertex + 1] = texturePosition.y;
            regions[4 * vertex + 2] = texturePosition.z;
            regions[4 * vertex + 3] = texturePosition.w;
        }
    }

    // Batched like a sprite when its shader has a batch equivalent and its depth test is off (see Renderer), read
    // only inside its frame
    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (!BatchGeometry2D.CanBatch(isDepthTest(), getMesh().getDrawMode()))
            return false;

        int place = batchPlace(batch);
        if (place < 0 || !BatchGeometry2D.TakesTriangles(batch, place))
            return false;
        if (viewCulled(batch, place))
            return true;

        int state = batchState(place);

        BatchGeometry2D.WriteTriangles(batch, state, getLayer(), getSortDepth(), modelMatrix(), positions, textures,
                null, positions.length / 2, batchColor(), INDICES, INDICES.length, texturePosition,
                batchFlash());
        return true;
    }

    // The quad of the frame, in the space of the model
    @Override
    protected boolean viewCullBounds(ViewCullBounds out) {
        if (!BatchGeometry2D.Box(positions, positions.length / 2, cullBox))
            return false;

        out.local(cullBox[0], cullBox[1], cullBox[2], cullBox[3]);
        return true;
    }

    private float[] calculatePosition(){
        return new float[]{
                0 - offsetRotation.x, 1 - offsetRotation.y,
                0 - offsetRotation.x, 0 - offsetRotation.y,
                1 - offsetRotation.x, 0 - offsetRotation.y,
                1 - offsetRotation.x, 1 - offsetRotation.y
        };
    }

    // The texture coordinates of the 4 vertices, flips applied, written in out (8 floats)
    private void texturePos(float[] out){
        float left = horizontalFlip ? texturePosition.y : texturePosition.x;
        float right = horizontalFlip ? texturePosition.x : texturePosition.y;
        float top = verticalFlip ? texturePosition.w : texturePosition.z;
        float bottom = verticalFlip ? texturePosition.z : texturePosition.w;

        out[0] = left;
        out[1] = bottom;
        out[2] = left;
        out[3] = top;
        out[4] = right;
        out[5] = top;
        out[6] = right;
        out[7] = bottom;
    }

    // The origin is mirrored in the frame: the frame moves at once
    public Animation2DRenderer setHorizontalFlip(boolean state){
        horizontalFlip = state;

        updateTextures();
        if (animator != null)
            updatePosition();

        return this;
    }

    public Animation2DRenderer setVerticalFlip(boolean state){
        verticalFlip = state;

        updateTextures();
        if (animator != null)
            updatePosition();

        return this;
    }


    public Vector2f getScale(){
        return animationScale;
    }

    public boolean isHorizontalFlip() {
        return horizontalFlip;
    }

    public boolean isVerticalFlip() {
        return verticalFlip;
    }

    // Points and boxes of the frames

    /**
     * The point of this index of the clip played ({@link AnimationClip#pointIndex}) in the current frame, in units of
     * the world: from the position of the renderer (the origin of the frame), by the pixels per unit of the texture,
     * the scale and the flips (the rotation of the renderer is not applied). No allocation.
     * @return false (out unchanged) when the current frame has not that point
     */
    public boolean point(int index, Vector2f out) {
        Animation animation = animator.getCurrentAnimation();
        return FramePlacement.PointOf(animation.currentFrameData(), index, referencePosition.x, referencePosition.y,
                animationScale.x, animationScale.y, unit(), horizontalFlip, verticalFlip, out);
    }

    /**
     * {@link #point(int, Vector2f)} by its name in the clip played (a search among the names of the clip: keep the
     * index for a point read at each tick).
     */
    public boolean point(String name, Vector2f out) {
        return point(animator.getCurrentAnimation().clipPlayed().pointIndex(name), out);
    }

    /**
     * The box of this index of the clip played ({@link AnimationClip#boxIndex}) in the current frame, in units of the
     * world: x, y of its top left corner, width, height; a flipped box is the rectangle mirrored around the origin.
     * Data only: what it means is the game's. No allocation.
     * @return false (out unchanged) when the current frame has not that box
     */
    public boolean box(int index, Vector4f out) {
        Animation animation = animator.getCurrentAnimation();
        return FramePlacement.BoxOf(animation.currentFrameData(), index, referencePosition.x, referencePosition.y,
                animationScale.x, animationScale.y, unit(), horizontalFlip, verticalFlip, frameBox, out);
    }

    /** {@link #box(int, Vector4f)} by its name in the clip played. */
    public boolean box(String name, Vector4f out) {
        return box(animator.getCurrentAnimation().clipPlayed().boxIndex(name), out);
    }

    /**
     * Multiplies the frames by this color (sRGB, copied; white: unchanged), alone and in the batch, where it does not
     * break the batch: a poisoned character. A white flash is {@link #setFlash}. Read by programs of texture
     * (texture2D); others ignore it.
     */
    @Override
    public Animation2DRenderer setTint(Color4f color) {
        setTintColor(color);
        return this;
    }

    /** See {@link #setTint}: not to be modified. */
    public Color4f getTint() {
        return tintColor();
    }

    /**
     * Mixes the frames towards this color, after the tint and before the light, alone and in the batch, where it does
     * not break the batch: a character hit turns white. Read by programs of texture (texture2D); others ignore it.
     */
    @Override
    public void setFlash(Color4f color, float amount) {
        setFlashColor(color, amount);
    }

    @Override
    public void clearFlash() {
        clearFlashColor();
    }

    // Stable colors of the points and boxes drawn for debug, by name
    private static final Color4f[] DEBUG_COLORS = {
            new Color4f(1f, 0.3f, 0.3f, 1f), new Color4f(0.3f, 1f, 0.3f, 1f), new Color4f(0.3f, 0.6f, 1f, 1f),
            new Color4f(1f, 1f, 0.3f, 1f), new Color4f(1f, 0.4f, 1f, 1f), new Color4f(0.3f, 1f, 1f, 1f),
            new Color4f(1f, 0.6f, 0.2f, 1f), new Color4f(0.8f, 0.8f, 0.8f, 1f)};
    private final Vector2f debugPoint = new Vector2f();
    private final Vector4f debugBox = new Vector4f();

    /**
     * Draws the points (crosses) and boxes (rectangles) of the current frame where {@link #point}/{@link #box} place
     * them, a stable color per name, for one frame (call it at each update). Nothing when the drawings are off.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (draw == null || !draw.isEnabled() || animator == null)
            return;

        AnimationClip clip = animator.getCurrentAnimation().clipPlayed();
        // Three pixels of the frame across
        float crossSize = 3f * unit() * Math.max(Math.abs(animationScale.x), Math.abs(animationScale.y));
        for (int i = 0; i < clip.pointCount(); ++i) {
            if (point(i, debugPoint))
                draw.cross(debugPoint.x, debugPoint.y, crossSize, DebugColor(clip.pointName(i)));
        }
        for (int i = 0; i < clip.boxCount(); ++i) {
            if (box(i, debugBox))
                draw.rect(debugBox.x, debugBox.y, debugBox.z, debugBox.w, DebugColor(clip.boxName(i)));
        }
    }

    // The same color for a name in every frame and every run
    static Color4f DebugColor(String name) {
        return DEBUG_COLORS[(name.hashCode() & 0x7FFFFFFF) % DEBUG_COLORS.length];
    }

    // Units of the world per pixel of the frames: by the pixels per unit of the texture of the animation, else of the
    // camera
    private float unit() {
        return 1f / imagePixelsPerUnit(getMainTexture());
    }

    public Animator getAnimator() {
        return  animator;
    }

    @Override
    public Vector3f position(){
        return new Vector3f(referencePosition.x, referencePosition.y, super.position().z);
    }

    public void setScale(Vector2f scale){
        this.animationScale.x = scale.x;
        this.animationScale.y = scale.y;

        Vector2i info = animator.getCurrentAnimation().getFrameSize(frameSize);

        // The frame in image pixels, divided by the pixels per unit of the texture of the animation, else of the camera
        // (read at each frame change)
        float unit = 1f / imagePixelsPerUnit(getMainTexture());
        super.setScale(workVector.set(info.x * animationScale.x * unit, info.y * animationScale.y * unit, 1f));
    }
}
