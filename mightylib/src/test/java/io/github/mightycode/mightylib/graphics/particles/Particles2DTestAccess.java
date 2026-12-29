package io.github.mightycode.mightylib.graphics.particles;

import java.util.function.Consumer;

// What the tests of other packages read of the particles: the groups a pass of draws reaches, in its order
public final class Particles2DTestAccess {
    private Particles2DTestAccess() {}

    // Told "emitter layer/depth" for each group a pass reaches, drawn or not (nothing is drawn without window)
    public static void onGroupDrawn(Particles2D particles, Consumer<String> listener) {
        particles.drawProbe = pool -> listener.accept(pool.state.name + " " + pool.layer + "/" + pool.depth);
    }

    // The particles alive of the emitters of this name, every group together
    public static int alive(Particles2D particles, String emitter) {
        return particles.pools().stream().filter(pool -> pool.state.name.equals(emitter))
                .mapToInt(ParticlePool::alive).sum();
    }

    // Seconds each particle of the first group of this emitter has lived, the oldest first
    public static float[] ages(Particles2D particles, String emitter) {
        for (ParticlePool pool : particles.pools()) {
            if (!pool.state.name.equals(emitter))
                continue;
            float[] ages = new float[pool.alive()];
            for (int i = 0; i < ages.length; ++i)
                ages[i] = pool.buffer.age(i);
            return ages;
        }
        return new float[0];
    }

    // The x of each particle of the first group of this emitter
    public static float[] xs(Particles2D particles, String emitter) {
        for (ParticlePool pool : particles.pools()) {
            if (!pool.state.name.equals(emitter))
                continue;
            float[] xs = new float[pool.alive()];
            for (int i = 0; i < xs.length; ++i)
                xs[i] = pool.buffer.x(i) + pool.offsetX;
            return xs;
        }
        return new float[0];
    }

    // The x of the newest particle of the first group of this emitter, NaN without particle
    public static float newestX(Particles2D particles, String emitter) {
        for (ParticlePool pool : particles.pools()) {
            if (pool.state.name.equals(emitter) && pool.alive() > 0)
                return pool.buffer.x(pool.buffer.count() - 1) + pool.offsetX;
        }
        return Float.NaN;
    }
}
