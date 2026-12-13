package com.fourtwo.engine.core;

import com.fourtwo.engine.platform.WindowConfig;

/**
 * Top-level configuration for bootstrapping an engine {@link Application}.
 */
public record EngineConfig(
        WindowConfig windowConfig,
        double fixedDtSeconds,
        double maxFrameDtSeconds,
        int maxSmokeFrames
) {
    public EngineConfig {
        if (windowConfig == null) {
            throw new IllegalArgumentException("windowConfig must not be null");
        }
        if (fixedDtSeconds <= 0.0) {
            throw new IllegalArgumentException("fixedDtSeconds must be positive");
        }
        if (maxFrameDtSeconds < fixedDtSeconds) {
            throw new IllegalArgumentException("maxFrameDtSeconds must be >= fixedDtSeconds");
        }
        if (maxSmokeFrames < 0) {
            throw new IllegalArgumentException("maxSmokeFrames must be >= 0");
        }
    }

    public static EngineConfig defaults(String title, int width, int height) {
        return new EngineConfig(WindowConfig.defaults(title, width, height), 1.0 / 60.0, 0.25, 0);
    }
}
