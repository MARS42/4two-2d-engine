package com.fourtwo.engine.ecs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityAndSparseSetTest {

    @Test
    void entityBitPackingAndGenerationRecyclingInvalidateStaleHandles() {
        EntityManager manager = new EntityManager(16);

        int e1 = manager.create();
        int e2 = manager.create();
        assertNotEquals(Entity.NULL_ENTITY, e1);
        assertTrue(manager.isAlive(e1));
        assertTrue(manager.isAlive(e2));
        assertEquals(2, manager.activeCount());

        int oldIndex = Entity.index(e1);
        int oldGen = Entity.generation(e1);
        manager.destroy(e1);

        assertFalse(manager.isAlive(e1));
        assertEquals(1, manager.activeCount());
        assertEquals(1, manager.recycledCount());

        int recycled = manager.create();
        assertEquals(oldIndex, Entity.index(recycled));
        assertEquals((oldGen + 1) & Entity.GEN_MASK, Entity.generation(recycled));
        assertTrue(manager.isAlive(recycled));
        assertFalse(manager.isAlive(e1));
    }

    @Test
    void sparseSetSwapAndPopPreservesDensePackingAndRejectsStaleGenerations() {
        EntityManager manager = new EntityManager(16);
        SparseSet set = new SparseSet(16);

        int e1 = manager.create();
        int e2 = manager.create();
        int e3 = manager.create();

        assertTrue(set.add(e1));
        assertTrue(set.add(e2));
        assertTrue(set.add(e3));
        assertFalse(set.add(e2));
        assertEquals(3, set.size());

        // Remove middle element (e2); e3 swaps into e2's dense slot.
        assertTrue(set.remove(e2));
        assertEquals(2, set.size());
        assertFalse(set.contains(e2));
        assertTrue(set.contains(e1));
        assertTrue(set.contains(e3));
        assertEquals(e3, set.entityAtDense(1));

        // Recycling e2's index produces a new generation that must NOT match old handle.
        manager.destroy(e2);
        int e2New = manager.create();
        set.add(e2New);
        assertTrue(set.contains(e2New));
        assertFalse(set.contains(e2));
    }
}
