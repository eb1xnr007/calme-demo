package com.eb1xnr007.calme.screen.dashboard

import androidx.lifecycle.viewModelScope
import com.eb1xnr007.calme.core.BaseViewModel
import com.eb1xnr007.calme.food.AnalysisResult
import com.eb1xnr007.calme.food.FoodAnalyzer
import com.eb1xnr007.calme.screen.dashboard.contract.DashboardIntent
import com.eb1xnr007.calme.screen.dashboard.contract.DashboardUiState
import com.eb1xnr007.calme.screen.dashboard.contract.MealAnalysis
import com.eb1xnr007.calme.screen.dashboard.contract.clearMealDraft
import com.eb1xnr007.calme.screen.dashboard.contract.openEditMeal
import com.eb1xnr007.calme.screen.dashboard.contract.saveMeal
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

class DashboardViewModel(private val analyzer: FoodAnalyzer) :
    BaseViewModel<DashboardUiState, DashboardIntent>(DashboardUiState()) {
    private var analysisJob: Job? = null

    override fun onIntent(intent: DashboardIntent) {
        val previous = uiState.analysis
        super.onIntent(intent)
        val current = uiState.analysis
        if (current == previous) return
        if (current is MealAnalysis.Loading) {
            val meal = uiState.mealName.trim()
            analysisJob = viewModelScope.launch {
                val result = try {
                    analyzer.analyze(current.provider, meal)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    AnalysisResult.Failure.Unavailable
                }
                ensureActive()
                onIntent(DashboardIntent.AnalysisFinished(result))
            }
        } else if (current == MealAnalysis.Idle) {
            analysisJob?.cancel()
            analysisJob = null
        }
    }

    override fun reduce(state: DashboardUiState, intent: DashboardIntent): DashboardUiState =
        when (intent) {
            DashboardIntent.RefreshDate -> {
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                if (today == state.today) state else state.copy(today = today)
            }

            DashboardIntent.OpenAddMeal -> state.copy(isAddMealVisible = true)

            is DashboardIntent.OpenEditMeal -> state.openEditMeal(intent.index)

            is DashboardIntent.RequestDeleteMeal -> {
                if (state.meals.getOrNull(intent.index) ==
                    null
                ) {
                    state
                } else {
                    state.copy(deletingMealIndex = intent.index)
                }
            }

            DashboardIntent.CancelDeleteMeal -> state.copy(deletingMealIndex = null)

            DashboardIntent.ConfirmDeleteMeal -> {
                val index = state.deletingMealIndex
                if (index == null || state.meals.getOrNull(index) == null) {
                    state.copy(deletingMealIndex = null)
                } else {
                    state.copy(
                        meals = state.meals.filterIndexed { mealIndex, _ -> mealIndex != index },
                        deletingMealIndex = null
                    )
                }
            }

            DashboardIntent.DismissAddMeal -> state.clearMealDraft()

            is DashboardIntent.UpdateMealName -> state.copy(
                mealName = intent.value,
                analysis = MealAnalysis.Idle
            )

            is DashboardIntent.AnalyzeMeal ->
                if (state.canAnalyze) {
                    state.copy(analysis = MealAnalysis.Loading(intent.provider))
                } else {
                    state
                }

            is DashboardIntent.AnalysisFinished -> {
                val request = state.analysis as? MealAnalysis.Loading
                if (request == null) {
                    state
                } else {
                    state.copy(
                        analysis = MealAnalysis.Complete(request.provider, intent.result)
                    )
                }
            }

            DashboardIntent.ApplyEstimate -> {
                val estimate = (state.analysis as? MealAnalysis.Complete)?.result
                    as? AnalysisResult.Estimate
                if (estimate == null) {
                    state
                } else {
                    state.copy(
                        caloriesInput = estimate.calories.toString(),
                        proteinInput = estimate.protein.toString(),
                        analysis = MealAnalysis.Idle
                    )
                }
            }

            is DashboardIntent.UpdateCalories -> state.copy(caloriesInput = intent.value)

            is DashboardIntent.UpdateProtein -> state.copy(proteinInput = intent.value)

            DashboardIntent.SaveMeal -> state.saveMeal()
        }
}
