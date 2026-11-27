package com.tactplan.modules.drawing

import com.tactplan.core.model.MapElement

/**
 * Snapshot-based Undo/Redo stack for non-destructive editing of map elements.
 */
class UndoRedoManager(private val maxHistory: Int = 50) {
    private val undoStack = ArrayDeque<List<MapElement>>()
    private val redoStack = ArrayDeque<List<MapElement>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordSnapshot(previousElements: List<MapElement>) {
        if (undoStack.size >= maxHistory) {
            undoStack.removeFirst()
        }
        undoStack.addLast(previousElements)
        redoStack.clear()
    }

    fun undo(currentElements: List<MapElement>): List<MapElement>? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(currentElements)
        return previous
    }

    fun redo(currentElements: List<MapElement>): List<MapElement>? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(currentElements)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
