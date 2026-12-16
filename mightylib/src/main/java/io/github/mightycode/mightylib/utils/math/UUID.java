package io.github.mightycode.mightylib.utils.math;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A number unique to each object of the process (renderers, cameras...), given at its creation.
 */
public class UUID {
    // Objects are also created by the workers (data types): the counter is atomic
    private static final AtomicInteger COUNT = new AtomicInteger();
    private final int id;

    public UUID(){
        id = COUNT.getAndIncrement();
    }

    public int id(){
        return id;
    }
}
