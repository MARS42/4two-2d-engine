package com.fourtwo.engine.core;

/**
 * Ordered lifecycle hooks invoked by {@link GameLoop} during each frame and fixed tick.
 */
public interface LoopCallbacks {

    void onInput(float frameDt);

    void onPreTick();

    void onFixedUpdate(double fixedDt);

    void onPostUpdate(double fixedDt);

    void onPostTick();

    void onRender(float alpha);

    void onEndFrame();
}
