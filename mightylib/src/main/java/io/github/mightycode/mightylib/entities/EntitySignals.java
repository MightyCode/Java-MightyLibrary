package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The signals of a world ({@link EntityWorld#signals()}): sent to an entity (through the links of the map,
 * {@link Entity#emit}, {@link Entity#send}, or by {@link #send}), or published on a topic of the bus to its
 * subscribers (entities, {@link IEntitySignalListener listeners}).
 * <p>
 * Signals are queued, never delivered while they are emitted: {@link EntityWorld#update} delivers them after the update
 * of the entities, in the order they were emitted ({@link Entity#onSignal}). A signal emitted during the delivery is
 * delivered in the same tick, after the ones before it, round after round up to {@link #maxRounds()}: beyond, a
 * WARNING names what was still emitted (a loop) and the rest waits for the next tick. An entity no longer in the world
 * receives nothing; its subscriptions leave with it. Nothing is allocated per signal once the queue has grown (a
 * value that is a boxed number may be). One thread, the one of the world.
 */
public final class EntitySignals {
    /** Rounds of delivery in one tick by default. */
    public static final int DEFAULT_MAX_ROUNDS = 8;
    // Signals named by the WARNING of a loop
    private static final int NAMED_IN_WARNING = 4;

    private final EntityWorld world;
    private int maxRounds = DEFAULT_MAX_ROUNDS;

    // The queue: target entity (null for a topic), signal or topic, value, sender; from start to end
    private Entity[] targets = new Entity[16];
    private String[] names = new String[16];
    private Object[] values = new Object[16];
    private Entity[] senders = new Entity[16];
    private int start;
    private int end;
    private boolean delivering;

    // Subscribers by topic: entities and listeners; a slot of one taken out during a delivery is null until it ends
    private final Map<String, ArrayList<Object>> subscribers = new HashMap<>();
    private boolean subscribersDirty;

    EntitySignals(EntityWorld world) {
        this.world = world;
    }

    /** The rounds of delivery in one tick before the rest waits for the next tick. */
    public int maxRounds() {
        return maxRounds;
    }

    /** See {@link #maxRounds()}: at least 1. */
    public EntitySignals setMaxRounds(int maxRounds) {
        if (maxRounds < 1)
            throw new IllegalArgumentException("At least one round of delivery: " + maxRounds);
        this.maxRounds = maxRounds;
        return this;
    }

    /** The signals waiting for their delivery. */
    public int pending() {
        return end - start;
    }

    // Sending

    /**
     * Queues a signal to an entity of the world.
     *
     * @param sender the entity that sends it, {@code null} for none (the code, a command)
     */
    public void send(Entity target, String signal, Object value, Entity sender) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(signal, "signal");
        queue(target, signal, value, sender);
    }

    /**
     * Queues the publication of a topic of the bus: its subscribers at the delivery receive it.
     *
     * @param sender the entity that publishes it, {@code null} for none
     */
    public void publish(String topic, Object value, Entity sender) {
        Objects.requireNonNull(topic, "topic");
        queue(null, topic, value, sender);
    }

    /** {@link #publish(String, Object, Entity)} without sender. */
    public void publish(String topic, Object value) {
        publish(topic, value, null);
    }

    private void queue(Entity target, String name, Object value, Entity sender) {
        if (end == targets.length) {
            // Never moved during a delivery, which reads them by index
            if (start > 0 && !delivering) {
                compact();
            } else {
                int capacity = targets.length * 2;
                targets = Arrays.copyOf(targets, capacity);
                names = Arrays.copyOf(names, capacity);
                values = Arrays.copyOf(values, capacity);
                senders = Arrays.copyOf(senders, capacity);
            }
        }
        targets[end] = target;
        names[end] = name;
        values[end] = value;
        senders[end] = sender;
        ++end;
    }

    // Moves the waiting signals to the start of the arrays
    private void compact() {
        int count = end - start;
        System.arraycopy(targets, start, targets, 0, count);
        System.arraycopy(names, start, names, 0, count);
        System.arraycopy(values, start, values, 0, count);
        System.arraycopy(senders, start, senders, 0, count);
        clear(count, end);
        start = 0;
        end = count;
    }

    private void clear(int from, int to) {
        Arrays.fill(targets, from, to, null);
        Arrays.fill(names, from, to, null);
        Arrays.fill(values, from, to, null);
        Arrays.fill(senders, from, to, null);
    }

    // Subscriptions

    /**
     * Subscribes an entity of the world to a topic: {@link Entity#onSignal} receives its publications (the topic as
     * signal) until it unsubscribes or leaves the world. Subscribing twice does nothing.
     *
     * @throws IllegalArgumentException for an entity of another world or of none
     */
    public void subscribe(String topic, Entity entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.world() != world)
            throw new IllegalArgumentException(entity + " is not in the world " + world.name());
        if (add(topic, entity))
            entity.addTopic(topic);
    }

    /** Subscribes a listener to a topic (see {@link #subscribe(String, Entity)}), until it unsubscribes. */
    public void subscribe(String topic, IEntitySignalListener listener) {
        Objects.requireNonNull(listener, "listener");
        add(topic, listener);
    }

    private boolean add(String topic, Object subscriber) {
        Objects.requireNonNull(topic, "topic");
        ArrayList<Object> list = subscribers.computeIfAbsent(topic, ignored -> new ArrayList<>(2));
        if (list.contains(subscriber))
            return false;
        list.add(subscriber);
        return true;
    }

    /** Takes an entity out of the subscribers of a topic; false when it was not one. */
    public boolean unsubscribe(String topic, Entity entity) {
        boolean removed = remove(topic, entity);
        if (removed)
            entity.removeTopic(topic);
        return removed;
    }

    /** Takes a listener out of the subscribers of a topic; false when it was not one. */
    public boolean unsubscribe(String topic, IEntitySignalListener listener) {
        return remove(topic, listener);
    }

    private boolean remove(String topic, Object subscriber) {
        ArrayList<Object> list = subscribers.get(topic);
        if (list == null)
            return false;
        int index = list.indexOf(subscriber);
        if (index < 0)
            return false;
        if (delivering) {
            list.set(index, null);
            subscribersDirty = true;
        } else {
            list.remove(index);
        }
        return true;
    }

    /** The number of subscribers of a topic (entities and listeners). */
    public int subscriberCount(String topic) {
        ArrayList<Object> list = subscribers.get(topic);
        if (list == null)
            return 0;
        int count = 0;
        for (int i = 0; i < list.size(); ++i) {
            if (list.get(i) != null)
                ++count;
        }
        return count;
    }

    // An entity leaves the world: its subscriptions too
    void left(Entity entity) {
        for (int i = entity.topicCount() - 1; i >= 0; --i)
            remove(entity.topic(i), entity);
        entity.clearTopics();
    }

    // Delivery, by EntityWorld.update (a pass)

    void deliver() {
        if (start == end)
            return;
        delivering = true;
        try {
            for (int round = 0; round < maxRounds && start < end; ++round) {
                int roundEnd = end;
                while (start < roundEnd) {
                    int index = start++;
                    Entity target = targets[index];
                    String name = names[index];
                    Object value = values[index];
                    Entity sender = senders[index];
                    targets[index] = null;
                    values[index] = null;
                    senders[index] = null;
                    names[index] = null;
                    if (target != null)
                        world.deliver(target, name, value, sender);
                    else
                        deliverTopic(name, value, sender);
                }
            }
        } finally {
            delivering = false;
            if (subscribersDirty) {
                subscribersDirty = false;
                for (ArrayList<Object> list : subscribers.values())
                    list.removeIf(Objects::isNull);
            }
        }
        if (start < end) {
            Logger.Warn(Logger.CATEGORY_ENTITIES, "World " + world.name() + ": signals still emitted after " + maxRounds
                    + " rounds in one tick (a loop?): " + describeWaiting() + "; delivered from the next tick");
            compact();
        } else {
            start = 0;
            end = 0;
        }
    }

    private void deliverTopic(String topic, Object value, Entity sender) {
        ArrayList<Object> list = subscribers.get(topic);
        if (list == null)
            return;
        // Subscribers added meanwhile receive the next publications
        int count = list.size();
        for (int i = 0; i < count; ++i) {
            Object subscriber = list.get(i);
            if (subscriber instanceof Entity) {
                world.deliver((Entity) subscriber, topic, value, sender);
            } else if (subscriber != null) {
                try {
                    ((IEntitySignalListener) subscriber).onSignal(topic, value, sender);
                } catch (RuntimeException e) {
                    Logger.Error(Logger.CATEGORY_ENTITIES, "World " + world.name() + ": a listener of the topic "
                            + topic + " threw", e);
                }
            }
        }
    }

    private String describeWaiting() {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < end && i < start + NAMED_IN_WARNING; ++i) {
            if (i > start)
                text.append(", ");
            text.append('"').append(names[i]).append('"');
            text.append(targets[i] != null ? " to " + targets[i] : " on the bus");
            if (senders[i] != null)
                text.append(" from ").append(senders[i]);
        }
        if (end - start > NAMED_IN_WARNING)
            text.append(" and ").append(end - start - NAMED_IN_WARNING).append(" more");
        return text.toString();
    }
}
