package io.github.mightycode.mightylib.utils.math;

/**
 * A mutable integer identifier, incremented or decremented.
 */
public final class ID {
    public int id;

    public ID(int id){
        this.id = id;
    }

    public ID increment(){
        ++id;
        return this;
    }

    public ID decrement(){
        --id;
        return this;
    }
}
