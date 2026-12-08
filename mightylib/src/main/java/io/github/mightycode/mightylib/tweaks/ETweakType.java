package io.github.mightycode.mightylib.tweaks;

/** The type of a tweakable value, one per handle class. */
public enum ETweakType {
    /** {@link BoolTweak}: true or false. */
    BOOL,
    /** {@link IntTweak}: an integer, optional bounds and step. */
    INT,
    /** {@link FloatTweak}: a decimal, optional bounds and step. */
    FLOAT,
    /** {@link EnumTweak}: a constant of an enum. */
    ENUM,
    /** {@link Vector2Tweak}: two decimals x and y. */
    VECTOR2,
    /** {@link ColorTweak}: four decimals red, green, blue and alpha. */
    COLOR,
    /** {@link StringTweak}: a text. */
    STRING
}
