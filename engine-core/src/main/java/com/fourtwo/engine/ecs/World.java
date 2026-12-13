package com.fourtwo.engine.ecs;

import com.fourtwo.engine.events.EventBus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Headless ECS coordinator owning entity lifecycle, component stores, deferred command
 * buffer, and ordered system scheduler.
 */
public final class World {

    private final EntityManager entities;
    private final TransformStore transforms;
    private final VelocityStore velocities;
    private final EcsCommandBuffer commands = new EcsCommandBuffer();
    private final SystemScheduler scheduler = new SystemScheduler();
    private final EventBus events = new EventBus();
    private final List<ComponentStorage> allStores = new ArrayList<>();
    private final Map<Class<?>, ComponentStorage> storesByType = new HashMap<>();

    public World(int initialCapacity) {
        this.entities = new EntityManager(initialCapacity);
        this.transforms = new TransformStore(initialCapacity);
        this.velocities = new VelocityStore(initialCapacity);
        registerBuiltInStore(TransformStore.class, this.transforms);
        registerBuiltInStore(VelocityStore.class, this.velocities);
    }

    private <S extends ComponentStorage> void registerBuiltInStore(Class<S> type, S store) {
        allStores.add(store);
        storesByType.put(type, store);
    }

    public <S extends ComponentStorage> S registerStore(Class<?> componentType, Supplier<S> factory) {
        if (storesByType.containsKey(componentType)) {
            throw new IllegalArgumentException("Store already registered for " + componentType.getName());
        }
        S store = factory.get();
        allStores.add(store);
        storesByType.put(componentType, store);
        return store;
    }

    @SuppressWarnings("unchecked")
    public <S extends ComponentStorage> S store(Class<?> componentType) {
        S store = (S) storesByType.get(componentType);
        if (store == null) {
            throw new IllegalArgumentException("No store registered for " + componentType.getName());
        }
        return store;
    }

    public int createEntity() {
        return entities.create();
    }

    public boolean destroyEntityImmediate(int entity) {
        if (!entities.isAlive(entity)) {
            return false;
        }
        for (int i = 0, n = allStores.size(); i < n; i++) {
            allStores.get(i).remove(entity);
        }
        return entities.destroy(entity);
    }

    public boolean isAlive(int entity) {
        return entities.isAlive(entity);
    }

    public int activeEntityCount() {
        return entities.activeCount();
    }

    public int recycledEntityCount() {
        return entities.recycledCount();
    }

    public TransformStore transforms() {
        return transforms;
    }

    public VelocityStore velocities() {
        return velocities;
    }

    public EcsCommandBuffer commands() {
        return commands;
    }

    public SystemScheduler scheduler() {
        return scheduler;
    }

    public EventBus events() {
        return events;
    }

    public void snapshotTransforms() {
        transforms.snapshotPrevious();
    }

    public void runPhase(Phase phase, double dt, float alpha) {
        scheduler.runPhase(phase, this, dt, alpha);
        if (phase != Phase.RENDER) {
            commands.flush(this);
        }
    }

    /**
     * Iterates entities belonging to both {@code a} and {@code b} by driving the loop from
     * the smaller dense set to minimize sparse lookups and eliminate boxing.
     */
    public void query(ComponentStorage a, ComponentStorage b, EntityConsumer consumer) {
        ComponentStorage driver = a.size() <= b.size() ? a : b;
        ComponentStorage other = driver == a ? b : a;
        int n = driver.size();
        for (int i = 0; i < n; i++) {
            int entity = driver.entityAtDense(i);
            if (other.has(entity)) {
                consumer.accept(entity);
            }
        }
    }

    /**
     * Iterates entities belonging to {@code a}, {@code b}, and {@code c}, driving from the
     * smallest dense set.
     */
    public void query(ComponentStorage a, ComponentStorage b, ComponentStorage c, EntityConsumer consumer) {
        ComponentStorage driver = a;
        if (b.size() < driver.size()) {
            driver = b;
        }
        if (c.size() < driver.size()) {
            driver = c;
        }
        ComponentStorage o1 = driver == a ? b : a;
        ComponentStorage o2 = driver == c ? b : c;
        if (o1 == o2) {
            o2 = c;
        }
        int n = driver.size();
        for (int i = 0; i < n; i++) {
            int entity = driver.entityAtDense(i);
            if (o1.has(entity) && o2.has(entity)) {
                consumer.accept(entity);
            }
        }
    }
}
