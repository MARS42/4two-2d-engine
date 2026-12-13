package com.fourtwo.engine.events;

import com.fourtwo.engine.ecs.Resettable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventBusTest {

    static final class DigEvent implements Resettable {
        int x;
        int y;

        @Override
        public void reset() {
            x = 0;
            y = 0;
        }
    }

    static final class UiResizeEvent implements Resettable {
        int width;
        int height;

        @Override
        public void reset() {
            width = 0;
            height = 0;
        }
    }

    @Test
    void doubleBufferingIsolatesReadsFromWritesAndAvoidsConcurrentModification() {
        EventBus bus = new EventBus();
        bus.register(DigEvent.class, DigEvent::new, EventLifetime.TICK, 16);

        DigEvent e1 = bus.obtain(DigEvent.class);
        e1.x = 10;
        e1.y = 20;

        // Before swap, read buffer is empty.
        List<Integer> seenBeforeSwap = new ArrayList<>();
        bus.forEach(DigEvent.class, evt -> seenBeforeSwap.add(evt.x));
        assertEquals(0, seenBeforeSwap.size());

        bus.swapTickChannels();

        // During read iteration, emitting another event goes to write buffer without CME.
        List<Integer> seenFirstTick = new ArrayList<>();
        bus.forEach(DigEvent.class, evt -> {
            seenFirstTick.add(evt.x);
            DigEvent followUp = bus.obtain(DigEvent.class);
            followUp.x = 99;
        });
        assertEquals(List.of(10), seenFirstTick);
        assertEquals(1, bus.totalEventsLastTick());

        bus.swapTickChannels();
        List<Integer> seenSecondTick = new ArrayList<>();
        bus.forEach(DigEvent.class, evt -> seenSecondTick.add(evt.x));
        assertEquals(List.of(99), seenSecondTick);
    }

    @Test
    void tickChannelEventsSurviveZeroTickRenderFramesWhileFrameChannelsSwapPerFrame() {
        EventBus bus = new EventBus();
        bus.register(DigEvent.class, DigEvent::new, EventLifetime.TICK, 8);
        bus.register(UiResizeEvent.class, UiResizeEvent::new, EventLifetime.FRAME, 8);

        // Input emits a TICK event and a FRAME event.
        DigEvent dig = bus.obtain(DigEvent.class);
        dig.x = 42;
        UiResizeEvent resize = bus.obtain(UiResizeEvent.class);
        resize.width = 1920;

        // Frame 1 (0 fixed ticks): FRAME swaps, TICK must NOT be wiped.
        bus.swapFrameChannels();
        List<Integer> uiSeen = new ArrayList<>();
        bus.forEach(UiResizeEvent.class, evt -> uiSeen.add(evt.width));
        assertEquals(List.of(1920), uiSeen);

        // Frame 2 (0 fixed ticks): FRAME clears, TICK still waits in write buffer.
        bus.swapFrameChannels();
        List<Integer> uiSeenFrame2 = new ArrayList<>();
        bus.forEach(UiResizeEvent.class, evt -> uiSeenFrame2.add(evt.width));
        assertEquals(0, uiSeenFrame2.size());

        // Next fixed tick boundary swaps TICK channel -> gameplay consumes it cleanly.
        bus.swapTickChannels();
        List<Integer> digSeen = new ArrayList<>();
        bus.forEach(DigEvent.class, evt -> digSeen.add(evt.x));
        assertEquals(List.of(42), digSeen);
    }
}
