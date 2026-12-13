package com.fourtwo.engine.events;

import com.fourtwo.engine.ecs.Resettable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Central pooled double-buffered event bus separating {@link EventLifetime#TICK} and
 * {@link EventLifetime#FRAME} channels with zero steady-state heap allocations.
 */
public final class EventBus {

    private final Map<Class<?>, EventChannel<?>> channelsByType = new HashMap<>();
    private final List<EventChannel<?>> allChannels = new ArrayList<>();
    private final List<EventChannel<?>> tickChannels = new ArrayList<>();
    private final List<EventChannel<?>> frameChannels = new ArrayList<>();

    private int totalEventsLastTick;
    private int totalEventsLastFrame;

    public <E extends Resettable> void register(
            Class<E> eventType,
            Supplier<E> factory,
            EventLifetime lifetime,
            int initialCapacity
    ) {
        if (channelsByType.containsKey(eventType)) {
            throw new IllegalArgumentException("Event already registered: " + eventType.getName());
        }
        EventChannel<E> channel = new EventChannel<>(eventType, factory, lifetime, initialCapacity);
        channelsByType.put(eventType, channel);
        allChannels.add(channel);
        if (lifetime == EventLifetime.TICK) {
            tickChannels.add(channel);
        } else {
            frameChannels.add(channel);
        }
    }

    @SuppressWarnings("unchecked")
    public <E extends Resettable> E obtain(Class<E> eventType) {
        EventChannel<E> channel = (EventChannel<E>) channelsByType.get(eventType);
        if (channel == null) {
            throw new IllegalArgumentException("Event type not registered: " + eventType.getName());
        }
        return channel.obtain();
    }

    @SuppressWarnings("unchecked")
    public <E extends Resettable> void forEach(Class<E> eventType, Consumer<E> consumer) {
        EventChannel<E> channel = (EventChannel<E>) channelsByType.get(eventType);
        if (channel == null) {
            throw new IllegalArgumentException("Event type not registered: " + eventType.getName());
        }
        channel.forEach(consumer);
    }

    public void swapTickChannels() {
        int total = 0;
        for (int i = 0, n = tickChannels.size(); i < n; i++) {
            EventChannel<?> ch = tickChannels.get(i);
            ch.swap();
            total += ch.lastSwappedCount();
        }
        totalEventsLastTick = total;
    }

    public void swapFrameChannels() {
        int total = 0;
        for (int i = 0, n = frameChannels.size(); i < n; i++) {
            EventChannel<?> ch = frameChannels.get(i);
            ch.swap();
            total += ch.lastSwappedCount();
        }
        totalEventsLastFrame = total;
    }

    public int channelCount() {
        return allChannels.size();
    }

    public EventChannel<?> channelAt(int index) {
        return allChannels.get(index);
    }

    public int totalEventsLastTick() {
        return totalEventsLastTick;
    }

    public int totalEventsLastFrame() {
        return totalEventsLastFrame;
    }
}
