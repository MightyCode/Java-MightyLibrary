package io.github.mightycode.mightylibdemo.scenes.greenhouse;

/** What the obvious action on a bed did ({@link GreenhouseLevel#act}): for the sounds and the messages. */
public enum EBedAct {
    PLANTED,
    HARVESTED,
    CLEARED,
    /** The seed in hand costs more than what is left. */
    TOO_POOR,
    /** The plant still grows, or the season is over. */
    NOTHING
}
