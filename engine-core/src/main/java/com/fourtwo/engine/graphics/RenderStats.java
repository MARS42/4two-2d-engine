package com.fourtwo.engine.graphics;

/**
 * Mutable per-frame rendering counters reset at frame start.
 */
public final class RenderStats {

    private int drawCalls;
    private int quadCount;
    private int flushCount;

    public void reset() {
        drawCalls = 0;
        quadCount = 0;
        flushCount = 0;
    }

    void recordFlush(int quadsInBatch) {
        drawCalls++;
        flushCount++;
        quadCount += quadsInBatch;
    }

    public void recordExternalDrawCall(int quads) {
        drawCalls++;
        quadCount += quads;
    }

    public int drawCalls() {
        return drawCalls;
    }

    public int quadCount() {
        return quadCount;
    }

    public int flushCount() {
        return flushCount;
    }
}
