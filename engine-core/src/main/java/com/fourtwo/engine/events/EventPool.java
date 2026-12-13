package com.fourtwo.engine.events;

import com.fourtwo.engine.ecs.Resettable;

import java.util.Arrays;
import java.util.function.Supplier;

/**
 * Pre-allocated pool of mutable {@link Resettable} event objects.
 */
public final class EventPool<E extends Resettable> {

    private final Supplier<E> factory;
    private Object[] pool;
    private int size;

    public EventPool(Supplier<E> factory, int initialCapacity) {
        if (factory == null) {
            throw new IllegalArgumentException("factory must not be null");
        }
        int cap = Math.max(8, initialCapacity);
        this.factory = factory;
        this.pool = new Object[cap];
        for (int i = 0; i < cap; i++) {
            this.pool[i] = factory.get();
        }
        this.size = cap;
    }

    @SuppressWarnings("unchecked")
    public E obtain() {
        E instance;
        if (size > 0) {
            instance = (E) pool[--size];
            pool[size] = null;
        } else {
            instance = factory.get();
        }
        instance.reset();
        return instance;
    }

    public void release(E event) {
        if (event == null) {
            return;
        }
        event.reset();
        if (size == pool.length) {
            pool = Arrays.copyOf(pool, pool.length * 2);
        }
        pool[size++] = event;
    }
}
