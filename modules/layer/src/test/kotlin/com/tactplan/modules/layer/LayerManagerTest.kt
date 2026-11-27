package com.tactplan.modules.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerManagerTest {

    @Test
    fun defaultLayersContainAllSixTacticalCategoriesInOrder() {
        val layers = LayerManager.createDefaultLayers("p1")
        assertEquals(6, layers.size)
        assertEquals(0, layers.first().sortOrder)
        assertEquals(5, layers.last().sortOrder)
    }

    @Test
    fun moveLayerReindexesSortOrderCleanly() {
        val layers = LayerManager.createDefaultLayers("p1")
        val targetId = layers[2].id
        val reordered = LayerManager.moveLayer(layers, targetId, -2)
        assertEquals(targetId, reordered.first().id)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), reordered.map { it.sortOrder })
    }

    @Test
    fun toggleVisibilityAndLockMutateOnlyTargetLayer() {
        val layers = LayerManager.createDefaultLayers("p1")
        val firstId = layers.first().id
        val hidden = LayerManager.toggleVisibility(layers, firstId)
        assertFalse(hidden.first().isVisible)
        assertTrue(hidden[1].isVisible)

        val locked = LayerManager.toggleLock(hidden, firstId)
        assertTrue(locked.first().isLocked)
        assertFalse(locked[1].isLocked)
    }
}
