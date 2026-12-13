package com.fourtwo.engine.ecs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Executes registered {@link EngineSystem} instances per {@link Phase} using index loops
 * (zero iterator allocation) and records per-system execution durations in nanoseconds.
 */
public final class SystemScheduler {

    private final List<List<EngineSystem>> systemsByPhase;
    private final List<List<Integer>> indicesByPhase;
    private final Map<String, Integer> indexByName = new HashMap<>();

    private String[] systemNames = new String[16];
    private Phase[] systemPhases = new Phase[16];
    private long[] systemDurationsNs = new long[16];
    private int systemCount;

    public SystemScheduler() {
        Phase[] phases = Phase.values();
        this.systemsByPhase = new ArrayList<>(phases.length);
        this.indicesByPhase = new ArrayList<>(phases.length);
        for (int i = 0; i < phases.length; i++) {
            this.systemsByPhase.add(new ArrayList<>());
            this.indicesByPhase.add(new ArrayList<>());
        }
    }

    public void register(EngineSystem system) {
        if (system == null) {
            throw new IllegalArgumentException("system must not be null");
        }
        if (indexByName.containsKey(system.name())) {
            throw new IllegalArgumentException("Duplicate system name: " + system.name());
        }
        int id = systemCount++;
        if (id == systemNames.length) {
            int newCap = systemNames.length * 2;
            systemNames = Arrays.copyOf(systemNames, newCap);
            systemPhases = Arrays.copyOf(systemPhases, newCap);
            systemDurationsNs = Arrays.copyOf(systemDurationsNs, newCap);
        }
        systemNames[id] = system.name();
        systemPhases[id] = system.phase();
        indexByName.put(system.name(), id);

        int ordinal = system.phase().ordinal();
        systemsByPhase.get(ordinal).add(system);
        indicesByPhase.get(ordinal).add(id);
    }

    public void runPhase(Phase phase, World world, double dt, float alpha) {
        int ordinal = phase.ordinal();
        List<EngineSystem> systems = systemsByPhase.get(ordinal);
        List<Integer> indices = indicesByPhase.get(ordinal);
        for (int i = 0, n = systems.size(); i < n; i++) {
            EngineSystem sys = systems.get(i);
            int id = indices.get(i);
            long start = System.nanoTime();
            sys.execute(world, dt, alpha);
            systemDurationsNs[id] = System.nanoTime() - start;
        }
    }

    public long systemDurationNs(String name) {
        Integer id = indexByName.get(name);
        if (id == null) {
            throw new IllegalArgumentException("Unknown system: " + name);
        }
        return systemDurationsNs[id];
    }

    public int systemCount() {
        return systemCount;
    }

    public String systemName(int idx) {
        return systemNames[idx];
    }

    public Phase systemPhase(int idx) {
        return systemPhases[idx];
    }

    public long systemDurationNs(int idx) {
        return systemDurationsNs[idx];
    }
}
