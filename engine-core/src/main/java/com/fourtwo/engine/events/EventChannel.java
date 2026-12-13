package com.fourtwo.engine.events;

import com.fourtwo.engine.ecs.Resettable;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Typed double-buffered event channel backed by an {@link EventPool}.
 */
public final class EventChannel<E extends Resettable> {

    private final Class<E> eventType;
    private final EventLifetime lifetime;
    private final EventPool<E> pool;

    private Object[] readBuffer;
    private int readCount;

    private Object[] writeBuffer;
    private int writeCount;

    private int lastSwappedCount;

    public EventChannel(Class<E> eventType, Supplier<E> factory, EventLifetime lifetime, int initialCapacity) {
        this.eventType = eventType;
        this.lifetime = lifetime;
        int cap = Math.max(8, initialCapacity);
        this.pool = new EventPool<>(factory, cap * 2);
        this.readBuffer = new Object[cap];
        this.writeBuffer = new Object[cap];
    }

    public E obtain() {
        if (writeCount == writeBuffer.length) {
            writeBuffer = Arrays.copyOf(writeBuffer, writeBuffer.length * 2);
        }
        E evt = pool.obtain();
        writeBuffer[writeCount++] = evt;
        return evt;
    }

    @SuppressWarnings("unchecked")
    public void forEach(Consumer<E> consumer) {
        for (int i = 0; i < readCount; i++) {
            consumer.accept((E) readBuffer[i]);
        }
    }

    @SuppressWarnings("unchecked")
    public void swap() {
        for (int i = 0; i < readCount; i++) {
            pool.release((E) readBuffer[i]);
            readBuffer[i] = null;
        }
        Object[] tmp = readBuffer;
        readBuffer = writeBuffer;
        readCount = writeCount;
        writeBuffer = tmp;
        writeCount = 0;
        lastSwappedCount = readCount;
    }

    public Class<E> eventType() {
        return eventType;
    }

    public EventLifetime lifetime() {
        return lifetime;
    }

    public int readCount() {
        return readCount;
    }

    public int lastSwappedCount() {
        return lastSwappedCount;
    }
}
