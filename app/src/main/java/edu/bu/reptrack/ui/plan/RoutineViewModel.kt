package edu.bu.reptrack.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.exercise.ExerciseRepository
import edu.bu.reptrack.data.plan.PlanRepository
import edu.bu.reptrack.domain.exercise.CatalogMatch
import edu.bu.reptrack.domain.exercise.Exercise
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.domain.workout.RoutineEdits
import edu.bu.reptrack.domain.workout.RoutineName
import edu.bu.reptrack.domain.workout.CustomPlan
import edu.bu.reptrack.domain.workout.TargetWeight
import edu.bu.reptrack.domain.workout.findRoutine
import edu.bu.reptrack.ui.navigation.Routes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One exercise of the routine, with its catalog entry when the catalog has it. */
data class RoutineExerciseUi(
    val name: String,
    /** From the wger catalog: muscles, equipment and a page to open. Null if it is not in the catalog. */
    val match: Exercise?,
    /** The weight planned for this exercise, in kg. Null: none. */
    val targetKg: Float? = null,
)

/** The dialog for the weight planned for one exercise. */
data class WeightEditUi(val exercise: String, val input: String, val error: Boolean = false)

/** Everything the routine screen needs to draw itself. */
data class RoutineUiState(
    val isLoading: Boolean = true,
    /** No routine has this id, built-in or the user's own. */
    val notFound: Boolean = false,
    val routineId: String = "",
    val name: String = "",
    val exercises: List<RoutineExerciseUi> = emptyList(),
    /** The user changed the exercises, so Reset is offered. */
    val isEdited: Boolean = false,
    /** The catalog is not saved on the phone yet, so nothing can be looked up. */
    val catalogEmpty: Boolean = false,
    /** The last change was not saved. */
    val saveFailed: Boolean = false,
    /** Set while the dialog for an exercise's planned weight is open. */
    val editingWeight: WeightEditUi? = null,
    /** This is one of the user's own routines, so it can be renamed. */
    val isOwn: Boolean = false,
    /** This is one of the user's own routines and the plan has another, so it can be deleted. */
    val canDelete: Boolean = false,
    /** The routine was deleted, so the screen goes back. */
    val deleted: Boolean = false,
) {
    /** A routine keeps at least one exercise. */
    val canRemove: Boolean get() = exercises.size > 1

    /** A new routine of the user's own has no exercises yet, so there is nothing to start. */
    val canStart: Boolean get() = exercises.isNotEmpty()
}

/**
 * One routine: its exercises, each looked up in the wger catalog, and the changes the user can
 * make to it (remove, move, reset; adding and swapping happen on the catalog picker). Every
 * change saves the whole list, and the rest of the routine stays as it was.
 */
class RoutineViewModel(
    private val planRepository: PlanRepository,
    catalog: ExerciseRepository,
    savedState: SavedStateHandle,
    /** The units the user picked: the weight box is read and shown in them. */
    units: Flow<UnitPrefs> = flowOf(UnitPrefs()),
) : ViewModel() {

    private val weightUnit: StateFlow<WeightUnit> = units.map { it.weight }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.KG)

    val routineId: String = savedState.get<String>(Routes.ARG_ROUTINE_ID).orEmpty()

    private data class Local(
        val saveFailed: Boolean = false,
        val editingWeight: WeightEditUi? = null,
        val deleted: Boolean = false,
    )

    private val local = MutableStateFlow(Local())

    private val targets = planRepository.observeTargetWeights().catch { emit(emptyMap()) }

    val uiState: StateFlow<RoutineUiState> = combine(
        planRepository.observeRoutineEdits().catch { emit(emptyMap()) },
        planRepository.observeCustomPlan().catch { emit(CustomPlan()) },
        // Without the catalog the routine still shows, just without muscles and pages.
        catalog.observeExercises().catch { emit(emptyList()) },
        targets,
        local,
    ) { edits, custom, exercises, planned, mine ->
        // Once deleted, the routine is gone: [deleted] still has to come through so the screen goes back.
        val routine = findRoutine(routineId, edits, custom)
            ?: return@combine RoutineUiState(isLoading = false, notFound = true, deleted = mine.deleted)
        val routineTargets = planned[routineId].orEmpty()
        RoutineUiState(
            isLoading = false,
            routineId = routine.id,
            name = routine.name,
            exercises = routine.exercises.map { RoutineExerciseUi(it, CatalogMatch.find(it, exercises), routineTargets[it]) },
            isEdited = routine.isEdited,
            catalogEmpty = exercises.isEmpty(),
            saveFailed = mine.saveFailed,
            editingWeight = mine.editingWeight,
            isOwn = custom.routines.any { it.id == routineId },
            canDelete = custom.routines.any { it.id == routineId } && custom.routines.size > 1,
            deleted = mine.deleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RoutineUiState(routineId = routineId),
    )

    fun remove(index: Int) = change { RoutineEdits.remove(it, index) }

    fun moveUp(index: Int) = change { RoutineEdits.move(it, index, -1) }

    fun moveDown(index: Int) = change { RoutineEdits.move(it, index, 1) }

    /** Saves the order the user dragged the exercises into. Ignored unless it holds exactly the same exercises. */
    fun reorder(names: List<String>) = change { current ->
        if (names.size == current.size && names.toSet() == current.toSet()) names else current
    }

    /** Deletes this routine from the user's own plan; its days become days off. The last routine can not be deleted. */
    fun delete() {
        if (!uiState.value.canDelete) return
        save {
            val custom = planRepository.observeCustomPlan().first()
            val remaining = custom.routines.map { it.id } - routineId
            planRepository.deleteRoutine(routineId, CustomPlan.scheduleAfterDelete(custom.schedule, routineId, remaining))
            local.update { it.copy(deleted = true) }
        }
    }

    /** Renames this routine in the user's own plan. Ignored for built-in routines, an empty name or the same name. */
    fun rename(name: String) {
        val clean = RoutineName.clean(name) ?: return
        val state = uiState.value
        if (!state.isOwn || clean == state.name) return
        save { planRepository.renameRoutine(routineId, clean) }
    }

    /** Back to the built-in exercises. */
    fun reset() = save { planRepository.resetRoutine(routineId) }

    // ---- The weight planned for an exercise ----

    /** Opens the weight dialog for the exercise at [index], with its planned weight filled in. */
    fun editWeight(index: Int) {
        val exercise = uiState.value.exercises.getOrNull(index) ?: return
        local.update {
            it.copy(editingWeight = WeightEditUi(exercise.name, exercise.targetKg?.let { kg -> Units.weightNumber(kg, weightUnit.value) }.orEmpty()))
        }
    }

    fun onWeightInput(text: String) {
        local.update { it.copy(editingWeight = it.editingWeight?.copy(input = TargetWeight.clean(text), error = false)) }
    }

    fun dismissWeight() {
        local.update { it.copy(editingWeight = null) }
    }

    /** Saves the planned weight. An empty box clears it. */
    fun saveWeight() {
        val editing = local.value.editingWeight ?: return
        if (TargetWeight.isBad(editing.input, weightUnit.value)) {
            local.update { it.copy(editingWeight = editing.copy(error = true)) }
            return
        }
        local.update { it.copy(editingWeight = null) }
        save { planRepository.setTargetWeight(routineId, editing.exercise, TargetWeight.parse(editing.input, weightUnit.value)) }
    }

    private fun change(edit: (List<String>) -> List<String>) {
        val current = uiState.value.exercises.map { it.name }
        val changed = edit(current)
        if (changed == current) return
        save { planRepository.setRoutineExercises(routineId, changed) }
    }

    private fun save(block: suspend () -> Unit) {
        local.update { it.copy(saveFailed = false) }
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                local.update { it.copy(saveFailed = true) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as RepTrackApplication).container
                RoutineViewModel(
                    planRepository = container.planRepository,
                    catalog = container.exerciseRepository,
                    savedState = createSavedStateHandle(),
                    units = container.profileRepository.units,
                )
            }
        }
    }
}
