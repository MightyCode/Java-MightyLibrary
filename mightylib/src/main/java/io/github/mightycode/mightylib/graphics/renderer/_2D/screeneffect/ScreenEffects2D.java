package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.graphics.internal.SavedViewport;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.GlowImage;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.ScreenEffectAccess;
import io.github.mightycode.mightylib.graphics.renderer.internal.FullScreenPass;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GpuTimer;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The chain of full screen effects of a view (Scene.enableScreenEffects2D): its effects are applied to the image of
 * the surface of the view, one after the other in the order of the list, at the size of that surface; what they count
 * in pixels is in virtual pixels, even on a surface as fine as its window (ESurfaceResolution.WINDOW). Applied when the
 * view ends drawing its surface, over everything; a view that calls {@link #apply} earlier in its frame (after its
 * world, before its interface) keeps what it draws afterwards out of the effects. An empty chain, or one whose effects
 * are all skipped, costs nothing: no surface, no pass. Main thread.
 */
public final class ScreenEffects2D {
    static {
        ScreenEffectAccess.setEffects(new Access());
    }

    private final IView view;
    // The surface of the view: read by the first pass, written by the last one
    private final FrameBuffer surface;
    private final ScreenEffectList effects = new ScreenEffectList(this);
    private final ScreenEffectPasses passes = new ScreenEffectPasses();
    private final Predicate<ScreenEffect2D> ready = ScreenEffect2D::ready;
    private final ScreenEffectFade fade = new ScreenEffectFade();
    private final ScreenEffectPresets presets = new ScreenEffectPresets();
    private boolean enabled = true;
    private IClock clock;

    // The surfaces of the chain, of the size and the format of the surface of the view, without depth: made at the
    // first frame that needs them
    private FrameBuffer first;
    private FrameBuffer second;
    // Copies the result of a single pass back into the surface of the view
    private FullScreenPass copy;
    // The image given to an effect and what glows, reduced to one pixel per virtual pixel: made at the first frame whose
    // work surfaces read them from a surface finer than that
    private FrameBuffer reducedInput;
    private FrameBuffer reducedGlow;
    private FullScreenPass reduction;
    private final ShaderValue reductionScale = new ShaderValue("mlReduceScale", Integer.class, 1);
    // What the draws of the view give as glowing, made when one does and an effect reads it
    private final GlowImage glow;
    private boolean lastGlow;

    // Since the view started this surface: what is drawn then, waiting in a batch or not, is out of the effects
    private boolean applied;
    private boolean applying;
    private boolean misuseReported;
    private int lastPasses;
    private final SavedViewport viewport = new SavedViewport();
    private final GpuTimer gpuTimer = new GpuTimer("screen effects");
    private long lastNanos;
    private boolean released;

    private ScreenEffects2D(IView view, FrameBuffer surface) {
        this.view = view;
        this.surface = surface;
        glow = new GlowImage(surface, this::readsGlow);
    }

    // ---- Effects ----

    /**
     * Adds the effect at the end of the chain: applied after the others.
     * @throws IllegalArgumentException when the effect is in a chain already, or when its name is taken in this one
     * @throws IllegalStateException when this chain was released with its view
     */
    public ScreenEffects2D add(ScreenEffect2D effect) {
        return add(effects.size(), effect);
    }

    /**
     * Adds the effect at this place of the order (0: applied first).
     * @throws IllegalArgumentException when the effect is in a chain already, or when its name is taken in this one
     * @throws IllegalStateException when this chain was released with its view
     */
    public ScreenEffects2D add(int index, ScreenEffect2D effect) {
        checkAlive();
        checkNotApplying();
        effects.add(index, effect);
        effect.openTweaks();
        return this;
    }

    /** Takes the effect out of the chain (its GL objects and its work surfaces deleted); false when it was not in it. */
    public boolean remove(ScreenEffect2D effect) {
        checkNotApplying();
        if (!effects.remove(effect))
            return false;

        fade.forget(effect);
        effect.closeTweaks();
        effect.releasePass();
        return true;
    }

    /** The effect of this name, null when the chain has none. */
    public ScreenEffect2D effect(String name) {
        return effects.get(name);
    }

    /** The effects in the order they are applied, read only. */
    public List<ScreenEffect2D> effects() {
        return effects.effects();
    }

    /** Turned off, no effect is applied: the image of the view is left as drawn. */
    public ScreenEffects2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * The clock the effects follow at each tick of the view: the game clock of the engine by default (nothing moves
     * while the game is paused).
     */
    public ScreenEffects2D setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        return this;
    }

    // ---- Presets ----

    /**
     * Gives the parameters named by the preset its values: at once when seconds is 0 or less, else by a fade from
     * their current values over that many seconds of the clock of the chain, at each tick of the view. A number, a
     * vector or a color is interpolated; a color lookup table is mixed with the one it leaves (two tables of
     * different sizes: switched without a fade, with a warning). The parameters it does not name keep their value,
     * or go on with the fade of an earlier preset. A value whose effect or parameter is not in the chain, or is of
     * another kind, is left out with a warning.
     * @throws IllegalStateException when this chain was released with its view
     */
    public ScreenEffects2D transitionTo(ScreenEffectPreset preset, float seconds) {
        return apply(Objects.requireNonNull(preset, "preset"), null, seconds);
    }

    /**
     * Applies the preset of a resource (a file .screeneffects), as {@link #transitionTo(ScreenEffectPreset, float)}.
     * While it is the last one applied, the chain follows its file: the values a reload changed are given at once,
     * without a fade, at the next tick; a parameter taken out of the file keeps its value.
     * @throws IllegalArgumentException when the resource is not loaded, or failed to
     * @throws IllegalStateException when this chain was released with its view
     */
    public ScreenEffects2D transitionTo(ScreenEffectPresetData preset, float seconds) {
        if (preset.preset() == null)
            throw new IllegalArgumentException("the preset of screen effects '" + preset.getDataName()
                    + (preset.hasFailed() ? "' failed to load" : "' is not loaded"));
        return apply(preset.preset(), preset, seconds);
    }

    // data: the resource of the preset, null when the game made it
    private ScreenEffects2D apply(ScreenEffectPreset preset, ScreenEffectPresetData data, float seconds) {
        checkAlive();
        fade.start(effects, preset, seconds);
        presets.applied(preset, data);
        return this;
    }

    /** The curve of the fades started from now on (linear by default). */
    public ScreenEffects2D setCurve(ETweeningType type, ETweeningBehaviour behaviour) {
        fade.setCurve(Objects.requireNonNull(type, "type"), Objects.requireNonNull(behaviour, "behaviour"));
        return this;
    }

    /** True while a parameter fades to the value of a preset. */
    public boolean isTransitioning() {
        return fade.active() > 0;
    }

    /** The last preset applied, null when none was. */
    public ScreenEffectPreset preset() {
        return presets.last();
    }

    /** The presets applied so far, one per name (the 32 last ones), the last applied at the end; read only. */
    public List<ScreenEffectPreset> presets() {
        return presets.all();
    }

    // ---- Image ----

    /**
     * Applies the effects now to what the view has drawn in its surface so far: what is drawn after this call (an
     * interface) is not changed by them, and the chain is not applied again when the view ends its surface. Called
     * while the view draws its surface (between setVirtualScene and setAndDisplayRealScene), once per frame: another
     * call is an error in the log and does nothing. The viewport and the scissor of the view are given back.
     * @throws IllegalStateException when this chain was released with its view
     */
    public void apply() {
        checkAlive();
        if (applied || !surface.isBound()) {
            if (!misuseReported) {
                misuseReported = true;
                Logger.Error(Logger.CATEGORY_GL, "ScreenEffects2D.apply() of " + view.getClass().getSimpleName()
                        + (surface.isBound() ? " called twice in a frame"
                        : " called while the surface of the view is not bound")
                        + ": nothing is applied (reported once)");
            }
            return;
        }

        try {
            run(readsGlow());
        } finally {
            applied = true;
        }
    }

    /**
     * Passes drawn the last time the chain was applied, the copy of a single pass and the reductions of a fine surface
     * to virtual pixels ({@link ScreenEffectRoute#readFine}) included: 0 when it cost nothing.
     */
    public int lastPasses() {
        return lastPasses;
    }

    /** CPU time of the last application of the chain, in milliseconds (the GPU works later); 0 without a pass. */
    public double lastMillis() {
        return lastNanos / 1_000_000.0;
    }

    /**
     * GPU time of a recent application of the chain, in milliseconds, known a few frames late (never waited for): -1
     * before the first result.
     */
    public double lastGpuMillis() {
        return gpuTimer.lastMillis();
    }

    /** Whether a draw of the view glowed (Material.setGlow) for an effect that reads it, at the last application. */
    public boolean lastGlow() {
        return lastGlow;
    }

    // A draw that glows now will be read by an effect of the frame
    private boolean readsGlow() {
        if (!enabled || released || applied || applying)
            return false;
        for (int i = 0; i < effects.size(); ++i) {
            if (effects.get(i).readsGlow() && effects.get(i).wanted())
                return true;
        }
        return false;
    }

    // Written this frame, until the effects are applied
    boolean hasGlow() {
        return glow.isOpen();
    }

    private void run(boolean reads) {
        // The effects ask whether something glows before their passes: the draws waiting may be the ones that do
        if (reads)
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        glow.close();
        lastGlow = glow.isOpen();
        try {
            applyEffects();
        } finally {
            glow.forget();
        }
    }

    private void applyEffects() {
        lastPasses = 0;
        lastNanos = 0;
        if (!enabled)
            return;

        long start = System.nanoTime();
        applying = true;
        try {
            // The surface of the view is bound: its viewport says how many of its pixels a virtual pixel holds
            int scale = GLContext.current().viewportScale();
            int count = passes.build(effects, ready, surface.getWidth() / scale, surface.getHeight() / scale, scale);
            if (count == 0)
                return;

            // The draws asked before are in the image the first pass reads
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
            ensureSurfaces(passes.surfaces());
            if (passes.copies() > 0 && !copyReady())
                return;
            if (reduces(count) && !reductionReady(scale))
                return;

            GLStateCache state = GLContext.currentState();
            viewport.save();
            boolean scissor = state.isEnabled(GLStateCache.SCISSOR_TEST);
            if (scissor)
                state.capability(GLStateCache.SCISSOR_TEST, false);
            gpuTimer.begin();

            FrameBuffer bound = null;
            int filter = surface.getFilter();
            int reductions = 0;
            try {
                // Nearest in a window scaled by a whole number: read as the surfaces of the chain, so that an effect
                // that reads between two pixels draws the same image wherever it is in the chain
                if (filter != GL11.GL_LINEAR)
                    surface.setFilter(GL11.GL_LINEAR);
                for (int i = 0; i < count; ++i)
                    ensureWorkSurfaces(passes.route(i));
                for (int i = 0; i < count; ++i) {
                    ScreenEffectRoute route = passes.route(i);
                    FrameBuffer input = surfaceOf(passes.input(i));
                    FrameBuffer target = route.target() == null ? surfaceOf(passes.target(i))
                            : route.target().buffer();
                    FrameBuffer given = input;
                    if (passes.readsReducedInput(i)) {
                        if (passes.reducesInput(i)) {
                            reducedInput = ensureReduced(reducedInput, scale, surface.getFormat());
                            reduce(input, reducedInput);
                            ++reductions;
                        }
                        given = reducedInput;
                    }
                    IRenderTextureBindable glowing = glow;
                    if (glow.isOpen() && passes.readsReducedGlow(i)) {
                        if (passes.reducesGlow(i)) {
                            reducedGlow = ensureReduced(reducedGlow, scale, EFrameBufferFormat.RGBA16F);
                            reduce(glow, reducedGlow);
                            ++reductions;
                        }
                        glowing = reducedGlow;
                    }
                    // The last pass writes into the surface of the view, bound: its depth and its stencil are not
                    // touched
                    if (target != surface) {
                        target.bindFrameBuffer();
                        bound = target;
                    }
                    GLContext.setViewport(0, 0, target.getWidth(), target.getHeight(),
                            route.target() == null ? scale : 1);
                    passes.effect(i).draw(passes.index(i), route.source() == null ? given : route.source().buffer(),
                            route.source() == null && given == input ? scale : 1, given, glowing, route);
                    if (bound != null) {
                        bound.unbindFrameBuffer();
                        bound = null;
                    }
                }
                if (passes.copies() > 0) {
                    GLContext.setViewport(0, 0, surface.getWidth(), surface.getHeight(), scale);
                    copy.material().setMainTexture(first);
                    copy.display();
                }
            } finally {
                // An effect that throws leaves the view its surface bound, its filter, its viewport and its scissor
                if (bound != null)
                    bound.unbindFrameBuffer();
                if (surface.getFilter() != filter)
                    surface.setFilter(filter);
                gpuTimer.end();
                if (scissor)
                    state.capability(GLStateCache.SCISSOR_TEST, true);
                viewport.giveBack();
            }
            lastPasses = count + passes.copies() + reductions;
            lastNanos = System.nanoTime() - start;
            view.engine().stats().countScreenEffects(lastPasses, surfaceCount(), lastNanos, gpuTimer.lastNanos());
        } finally {
            // Nothing when it ended above: an effect that throws leaves no measure running
            gpuTimer.end();
            passes.clear();
            applying = false;
        }
    }

    // A pass of the frame reads an image reduced to virtual pixels
    private boolean reduces(int count) {
        for (int i = 0; i < count; ++i) {
            if (passes.readsReducedInput(i) || (glow.isOpen() && passes.readsReducedGlow(i)))
                return true;
        }
        return false;
    }

    // The scissor is disabled, the whole target written
    private void reduce(IRenderTextureBindable image, FrameBuffer target) {
        target.bindFrameBuffer();
        try {
            GLContext.setViewport(0, 0, target.getWidth(), target.getHeight());
            reduction.material().setMainTexture(image);
            reduction.display();
        } finally {
            target.unbindFrameBuffer();
        }
    }

    // The image, or another in its place when it has not the virtual size of the view and this format
    private FrameBuffer ensureReduced(FrameBuffer image, int scale, EFrameBufferFormat format) {
        int width = surface.getWidth() / scale;
        int height = surface.getHeight() / scale;
        if (image != null) {
            if (image.getWidth() == width && image.getHeight() == height && image.getFormat() == format)
                return image;
            image.unload();
        }
        return new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.LINEAR_PARAMETERS),
                width, height, format, false);
    }

    private FrameBuffer surfaceOf(int place) {
        return place == ScreenEffectPasses.VIEW ? surface : place == ScreenEffectPasses.FIRST ? first : second;
    }

    private void ensureWorkSurfaces(ScreenEffectRoute route) {
        if (route.source() != null)
            route.source().ensure(surface);
        if (route.target() != null)
            route.target().ensure(surface);
        for (int i = 0; i < route.images(); ++i) {
            if (route.image(i) != null)
                route.image(i).ensure(surface);
        }
    }

    // The surfaces of the chain follow the size and the format of the surface of the view
    private void ensureSurfaces(int count) {
        if (first != null && !matches(first)) {
            releaseSurfaces();
        }
        if (count >= 1 && first == null)
            first = createSurface();
        if (count >= 2 && second == null)
            second = createSurface();
    }

    private boolean matches(FrameBuffer other) {
        return other.getWidth() == surface.getWidth() && other.getHeight() == surface.getHeight()
                && other.getFormat() == surface.getFormat();
    }

    private FrameBuffer createSurface() {
        return new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.LINEAR_PARAMETERS),
                surface.getWidth(), surface.getHeight(), surface.getFormat(), false);
    }

    private void releaseSurfaces() {
        if (first != null) {
            first.unload();
            first = null;
        }
        if (second != null) {
            second.unload();
            second = null;
        }
    }

    private boolean copyReady() {
        if (copy == null)
            copy = pass(EngineResources.SCREEN_COPY);
        return copy.material().isShaderLoaded();
    }

    private boolean reductionReady(int scale) {
        if (reduction == null)
            reduction = pass(EngineResources.SCREEN_REDUCE).optional(reductionScale);
        reductionScale.setObject(scale);
        return reduction.material().isShaderLoaded();
    }

    // Writes what it reads, on linear values
    private static FullScreenPass pass(String shader) {
        FullScreenPass pass = new FullScreenPass(shader);
        pass.setColorSpace(ERenderColorSpace.LINEAR);
        pass.setBlendMode(EBlendMode.NONE);
        return pass;
    }

    /**
     * Surfaces the chain holds now: its own (0 to 2), the image of what glows, both reduced to virtual pixels (0 to 2,
     * {@link ScreenEffectRoute#readFine}) and the work surfaces of its effects ({@link ScreenEffect2D#surfaces}). None
     * before the first frame with an effect to draw.
     */
    public int surfaceCount() {
        int count = (first != null ? 1 : 0) + (second != null ? 1 : 0) + (glow.isCreated() ? 1 : 0)
                + (reducedInput != null ? 1 : 0) + (reducedGlow != null ? 1 : 0);
        for (int i = 0; i < effects.size(); ++i)
            count += effects.get(i).surfaceCount();
        return count;
    }

    private void checkAlive() {
        if (released)
            throw new IllegalStateException("The screen effects of " + view.getClass().getSimpleName()
                    + " were released with their view");
    }

    private void checkNotApplying() {
        if (applying)
            throw new IllegalStateException("The chain of " + view.getClass().getSimpleName()
                    + " can't change while it is applied");
    }

    // ---- Engine ----

    private void update() {
        if (released)
            return;

        if (clock == null)
            clock = view.engine().time().game();
        // Whatever the clock: the file is seen while the game is paused too
        ScreenEffectPreset reloaded = presets.reloaded();
        if (reloaded != null)
            fade.start(effects, reloaded, 0f);
        float seconds = clock.delta();
        fade.update(seconds);
        for (int i = 0; i < effects.size(); ++i)
            effects.get(i).tick(seconds);
    }

    private void surfaceStarting() {
        applied = false;
    }

    // The screens and the draws waiting come after it, on the same surface: applied until the next one starts
    private void surfaceEnding() {
        if (released)
            return;

        if (!applied && surface.isBound())
            run(readsGlow());
        applied = true;
    }

    private void release() {
        if (released)
            return;

        released = true;
        fade.clear();
        for (int i = 0; i < effects.size(); ++i) {
            effects.get(i).closeTweaks();
            effects.get(i).releasePass();
        }
        effects.clear();
        glow.release();
        gpuTimer.release();
        if (copy != null) {
            copy.unload();
            copy = null;
        }
        if (reduction != null) {
            reduction.unload();
            reduction = null;
        }
        if (reducedInput != null) {
            reducedInput.unload();
            reducedInput = null;
        }
        if (reducedGlow != null) {
            reducedGlow.unload();
            reducedGlow = null;
        }
        releaseSurfaces();
    }

    private static final class Access implements ScreenEffectAccess.IScreenEffectsAccess {
        @Override
        public ScreenEffects2D create(IView view, FrameBuffer surface) {
            return new ScreenEffects2D(view, surface);
        }

        @Override
        public void update(ScreenEffects2D effects) {
            effects.update();
        }

        @Override
        public void surfaceStarting(ScreenEffects2D effects) {
            effects.surfaceStarting();
        }

        @Override
        public void surfaceEnding(ScreenEffects2D effects) {
            effects.surfaceEnding();
        }

        @Override
        public void release(ScreenEffects2D effects) {
            effects.release();
        }
    }
}
