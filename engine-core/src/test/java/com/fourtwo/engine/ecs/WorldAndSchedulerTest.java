package com.fourtwo.engine.ecs;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldAndSchedulerTest {

    static final class TagComponent implements Resettable {
        int value;

        @Override
        public void reset() {
            value = 0;
        }
    }

    @Test
    void multiComponentQueryDrivesSmallestSetAndTransformSnapshotsPrevious() {
        World world = new World(64);
        PooledComponentStore<TagComponent> tags = world.registerStore(TagComponent.class, () -> new PooledComponentStore<>(16, TagComponent::new));

        for (int i = 0; i < 20; i++) {
            int e = world.createEntity();
            world.transforms().add(e, i * 10.0f, i * 5.0f);
            if (i % 2 == 0) {
                world.velocities().add(e, 1.0f, 2.0f);
            }
            if (i == 4 || i == 12 || i == 15) {
                tags.add(e).value = i;
            }
        }

        // Only entities 4 and 12 have Transform + Velocity + Tag (15 lacks Velocity).
        int[] matched = new int[4];
        int[] count = {0};
        world.query(world.transforms(), world.velocities(), tags, entity -> matched[count[0]++] = tags.get(entity).value);

        assertEquals(2, count[0]);
        assertTrue((matched[0] == 4 && matched[1] == 12) || (matched[0] == 12 && matched[1] == 4));

        // Snapshot previous transform state and advance X.
        world.snapshotTransforms();
        int first = world.transforms().entityAtDense(0);
        int dense0 = world.transforms().denseIndexOf(first);
        world.transforms().x()[dense0] += 10.0f;
        assertEquals(0.0f, world.transforms().prevX()[dense0], 1e-6f);
        assertEquals(5.0f, world.transforms().lerpX(dense0, 0.5f), 1e-6f);
    }

    @Test
    void commandBufferDefersDestroyAndExecutesPhasesInStrictOrder() {
        World world = new World(32);
        List<String> log = new ArrayList<>();

        int keep = world.createEntity();
        int remove = world.createEntity();
        world.transforms().add(keep, 1.0f, 1.0f);
        world.transforms().add(remove, 2.0f, 2.0f);

        world.scheduler().register(new EngineSystem("input", Phase.INPUT) {
            @Override
            public void execute(World w, double dt, float alpha) {
                log.add("INPUT");
            }
        });
        world.scheduler().register(new EngineSystem("fixed", Phase.FIXED_UPDATE) {
            @Override
            public void execute(World w, double dt, float alpha) {
                log.add("FIXED_UPDATE");
                w.transforms().forEachEntity(entity -> {
                    if (entity == remove) {
                        w.commands().destroyEntity(entity);
                    }
                });
                // Still alive until phase flush!
                assertTrue(w.isAlive(remove));
            }
        });
        world.scheduler().register(new EngineSystem("post", Phase.POST_UPDATE) {
            @Override
            public void execute(World w, double dt, float alpha) {
                log.add("POST_UPDATE");
                assertFalse(w.isAlive(remove));
                assertTrue(w.isAlive(keep));
            }
        });
        world.scheduler().register(new EngineSystem("render", Phase.RENDER) {
            @Override
            public void execute(World w, double dt, float alpha) {
                log.add("RENDER");
            }
        });

        world.runPhase(Phase.INPUT, 0.016, 0.0f);
        world.runPhase(Phase.FIXED_UPDATE, 1.0 / 60.0, 0.0f);
        world.runPhase(Phase.POST_UPDATE, 1.0 / 60.0, 0.0f);
        world.runPhase(Phase.RENDER, 0.0, 0.5f);

        assertEquals(List.of("INPUT", "FIXED_UPDATE", "POST_UPDATE", "RENDER"), log);
        assertTrue(world.scheduler().systemDurationNs("fixed") >= 0L);
    }
}
