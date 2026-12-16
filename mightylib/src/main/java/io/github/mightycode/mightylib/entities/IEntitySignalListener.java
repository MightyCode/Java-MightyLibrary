package io.github.mightycode.mightylib.entities;

/**
 * Receives the signals of a topic of the bus of a world ({@link EntitySignals#subscribe(String,
 * IEntitySignalListener)}): what is not an entity (an interface, a sound manager, the scene). Called on the thread of
 * the world during the delivery of the signals, after the update of the entities.
 */
@FunctionalInterface
public interface IEntitySignalListener {
    /**
     * @param topic  the topic published
     * @param value  the value published, maybe {@code null}
     * @param sender the entity that published it, {@code null} for none
     */
    void onSignal(String topic, Object value, Entity sender);
}
