package com.fourtwo.engine.ecs;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EcsZeroAllocationJfrTest {

    @Test
    void steadyStateFixedUpdateAllocatesZeroBytesInEcsPackage(@TempDir Path tempDir) throws Exception {
        final int entityCount = 10_000;
        World world = new World(entityCount + 64);

        for (int i = 0; i < entityCount; i++) {
            int entity = world.createEntity();
            world.transforms().add(entity, i * 0.5f, i * 0.25f);
            world.velocities().add(entity, 10.0f, -5.0f);
        }

        world.scheduler().register(new EngineSystem("physics-step", Phase.FIXED_UPDATE) {
            @Override
            public void execute(World w, double dt, float alpha) {
                TransformStore t = w.transforms();
                VelocityStore v = w.velocities();
                float fdt = (float) dt;
                w.query(t, v, entity -> {
                    int ti = t.denseIndexOf(entity);
                    int vi = v.denseIndexOf(entity);
                    t.x()[ti] += v.vx()[vi] * fdt;
                    t.y()[ti] += v.vy()[vi] * fdt;
                });
            }
        });

        // Warmup JIT & caches before recording.
        for (int i = 0; i < 500; i++) {
            world.snapshotTransforms();
            world.runPhase(Phase.FIXED_UPDATE, 1.0 / 60.0, 0.0f);
        }

        Path jfrFile = tempDir.resolve("ecs-alloc.jfr");
        try (Recording recording = new Recording()) {
            recording.enable("jdk.ObjectAllocationInNewTLAB").withStackTrace();
            recording.enable("jdk.ObjectAllocationOutsideTLAB").withStackTrace();
            recording.start();

            for (int i = 0; i < 1_000; i++) {
                world.snapshotTransforms();
                world.runPhase(Phase.FIXED_UPDATE, 1.0 / 60.0, 0.0f);
            }

            recording.stop();
            recording.dump(jfrFile);
        }

        long ecsAllocatedBytes = 0;
        List<RecordedEvent> events = RecordingFile.readAllEvents(jfrFile);
        for (RecordedEvent event : events) {
            if (event.getStackTrace() == null) {
                continue;
            }
            boolean fromEcsLoop = event.getStackTrace().getFrames().stream()
                    .anyMatch(frame -> frame.getMethod().getType().getName().startsWith("com.fourtwo.engine.ecs."));
            if (fromEcsLoop) {
                ecsAllocatedBytes += event.getLong("allocationSize");
            }
        }

        assertEquals(0L, ecsAllocatedBytes, "Steady-state ECS tick loop must allocate 0 bytes");
    }
}
