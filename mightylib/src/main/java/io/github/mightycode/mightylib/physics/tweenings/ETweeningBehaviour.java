package io.github.mightycode.mightylib.physics.tweenings;

import java.util.Locale;

/**
 * Which end of the curve of a tweening eases: the start (In), the end (Out) or both (InOut).
 */
public enum ETweeningBehaviour {
    In,
    Out,
    InOut;

    public ETweeningBehaviour fromString(String txt){
        String lowerCase = txt.trim().toLowerCase(Locale.ROOT);

        switch (lowerCase) {
            case "in": return In;
            case "out": return Out;
            case "inout": return InOut;
            default: return null;
        }
    }
}
