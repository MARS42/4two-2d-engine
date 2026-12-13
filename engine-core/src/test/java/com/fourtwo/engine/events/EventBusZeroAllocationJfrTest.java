package com.fourtwo.engine.events;

import com.fourtwo.engine.ecs.Resettable;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventBusZeroAllocationJfrTest {

    static final class CollisionEvent implements Resettable {
        int entityA;
        int entityB;

        @Override
        public void reset() {
            entityA = 0;
            entityB = 0;
        }
    }

    @Test
    void emittingAndReadingTenThousandPooledEventsAllocatesZeroBytes(@TempDir Path tempDir) throws Exception {
        final int eventsPerTick = 10_000;
        EventBus bus = new EventBus();
        bus.register(CollisionEvent.class, CollisionEvent::new, EventLifetime.TICK, eventsPerTick + 64);

        final int[] checksum = {0};
        Consumer<CollisionEvent> consumer = evt -> checksum[0] += evt.entityA + evt.entityB;

        for (int t = 0; t < 200; t++) {
            for (int i = 0; i < eventsPerTick; i++) {
                CollisionEvent evt = bus.obtain(CollisionEvent.class);
                evt.entityA = i;
                evt.entityB = i + 1;
            }
            bus.swapTickChannels();
            bus.forEach(CollisionEvent.class, consumer);
        }

        Path jfrFile = tempDir.resolve("events-alloc.jfr");
        try (Recording recording = new Recording()) {
            recording.enable("jdk.ObjectAllocationInNewTLAB").withStackTrace();
            recording.enable("jdk.ObjectAllocationOutsideTLAB").withStackTrace();
            recording.start();

            for (int t = 0; t < 500; t++) {
                for (int i = 0; i < eventsPerTick; i++) {
                    CollisionEvent evt = bus.obtain(CollisionEvent.class);
                    evt.entityA = i;
                    evt.entityB = i + 1;
                }
                bus.swapTickChannels();
                bus.forEach(CollisionEvent.class, consumer);
            }

            recording.stop();
            recording.dump(jfrFile);
        }

        long eventsAllocatedBytes = 0;
        List<RecordedEvent> events = RecordingFile.readAllEvents(jfrFile);
        for (RecordedEvent event : events) {
            if (event.getStackTrace() == null) {
                continue;
            }
            boolean fromEvents = event.getStackTrace().getFrames().stream()
                    .anyMatch(frame -> frame.getMethod().getType().getName().startsWith("com.fourtwo.engine.events."));
            if (fromEvents) {
                eventsAllocatedBytes += event.getLong("allocationSize");
            }
        }

        assertEquals(0L, eventsAllocatedBytes, "EventBus steady-state emit/swap/read must allocate 0 bytes");
    }
}
