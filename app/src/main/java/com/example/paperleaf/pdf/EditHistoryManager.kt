package com.example.paperleaf.pdf

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AnnotationTool {
    NONE,
    SELECT,
    PEN,
    HIGHLIGHTER,
    UNDERLINE,
    STRIKEOUT,
    SHAPE_ARROW,
    SHAPE_RECT,
    SHAPE_CIRCLE,
    STICKY_NOTE,
    FREE_TEXT,
    EDIT_TEXT,
    EDIT_IMAGE,
    FORMS,
    ERASER
}

data class EditHistoryState(
    val activeTool: AnnotationTool = AnnotationTool.NONE,
    val undoDepth: Int = 0,
    val redoDepth: Int = 0,
    val isDirty: Boolean = false,
    val draftAppliedPendingFileSave: Boolean = false,
    val lastActionLabel: String? = null
) {
    val canUndo: Boolean get() = undoDepth > 0
    val canRedo: Boolean get() = redoDepth > 0
    val hasUnsavedChanges: Boolean get() = isDirty || draftAppliedPendingFileSave
}

/**
 * Coordinates undo/redo depth and dirty-state tracking for annotation and form edits.
 *
 * Per Paperleaf save-safety rules, applying draft edits in memory does NOT clear dirty state;
 * dirty state clears only after [markFileSaveVerified] is called following validated disk output.
 */
class EditHistoryManager {

    private val _state = MutableStateFlow(EditHistoryState())
    val state: StateFlow<EditHistoryState> = _state.asStateFlow()

    fun selectTool(tool: AnnotationTool) {
        _state.update { it.copy(activeTool = tool) }
    }

    fun recordEdit(label: String? = null) {
        _state.update { current ->
            current.copy(
                undoDepth = current.undoDepth + 1,
                redoDepth = 0,
                isDirty = true,
                lastActionLabel = label
            )
        }
    }

    fun syncFromDraft(snapshot: DraftStateSnapshot) {
        _state.update { current ->
            current.copy(
                undoDepth = snapshot.undoDepth,
                redoDepth = snapshot.redoDepth,
                isDirty = snapshot.isDirty || current.draftAppliedPendingFileSave,
                lastActionLabel = snapshot.lastActionLabel
            )
        }
    }

    fun syncFromEngine(canUndo: Boolean, canRedo: Boolean, hasUnsavedDrafts: Boolean) {
        _state.update { current ->
            current.copy(
                undoDepth = if (canUndo) maxOf(current.undoDepth, 1) else 0,
                redoDepth = if (canRedo) maxOf(current.redoDepth, 1) else 0,
                isDirty = hasUnsavedDrafts || current.draftAppliedPendingFileSave
            )
        }
    }

    fun undo(): Boolean {
        var performed = false
        _state.update { current ->
            if (current.undoDepth > 0) {
                performed = true
                val nextUndo = current.undoDepth - 1
                current.copy(
                    undoDepth = nextUndo,
                    redoDepth = current.redoDepth + 1,
                    isDirty = nextUndo > 0 || current.draftAppliedPendingFileSave
                )
            } else {
                current
            }
        }
        return performed
    }

    fun redo(): Boolean {
        var performed = false
        _state.update { current ->
            if (current.redoDepth > 0) {
                performed = true
                current.copy(
                    undoDepth = current.undoDepth + 1,
                    redoDepth = current.redoDepth - 1,
                    isDirty = true
                )
            } else {
                current
            }
        }
        return performed
    }

    /**
     * Marks that draft edits were applied into a write handle, while intentionally keeping
     * [EditHistoryState.hasUnsavedChanges] true until the destination PDF is written and verified.
     */
    fun markDraftAppliedPendingSave() {
        _state.update { it.copy(draftAppliedPendingFileSave = true, isDirty = true) }
    }

    fun markFileSaveVerified() {
        _state.update {
            it.copy(
                isDirty = false,
                draftAppliedPendingFileSave = false
            )
        }
    }

    fun reset() {
        _state.value = EditHistoryState()
    }
}
