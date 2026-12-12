package com.eb1xnr007.calme

import com.eb1xnr007.calme.food.AnalysisResult
import com.eb1xnr007.calme.food.FoodProvider
import com.eb1xnr007.calme.food.parseEstimate
import com.eb1xnr007.calme.screen.dashboard.DashboardViewModel
import com.eb1xnr007.calme.screen.dashboard.contract.DashboardIntent
import com.eb1xnr007.calme.screen.dashboard.contract.MealAnalysis
import com.eb1xnr007.calme.screen.dashboard.contract.MealUiModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class FoodAnalysisTest {
    private val estimate = AnalysisResult.Estimate(540, 27, "1 จาน")

    @BeforeTest
    fun setup() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun cleanup() = Dispatchers.resetMain()

    @Test
    fun previewDoesNotModifyDraftOrMealsUntilAcceptedAndSaved() = runTest {
        val vm = DashboardViewModel { provider, meal ->
            assertEquals(FoodProvider.Claude, provider)
            assertEquals("ข้าวมันไก่", meal)
            estimate
        }
        val original = vm.uiState.meals
        vm.onIntent(DashboardIntent.OpenAddMeal)
        assertFalse(vm.uiState.canAnalyze)
        vm.onIntent(DashboardIntent.UpdateMealName(" ข้าวมันไก่ "))
        vm.onIntent(DashboardIntent.UpdateCalories("600"))
        vm.onIntent(DashboardIntent.AnalyzeMeal(FoodProvider.Claude))
        assertFalse(vm.uiState.canAnalyze)
        vm.onIntent(DashboardIntent.AnalyzeMeal(FoodProvider.OpenAI))
        advanceUntilIdle()
        assertEquals(MealAnalysis.Complete(FoodProvider.Claude, estimate), vm.uiState.analysis)
        assertEquals("600", vm.uiState.caloriesInput)
        vm.onIntent(DashboardIntent.ApplyEstimate)
        assertEquals(original, vm.uiState.meals)
        assertEquals("540", vm.uiState.caloriesInput)
        vm.onIntent(DashboardIntent.UpdateCalories("555"))
        vm.onIntent(DashboardIntent.SaveMeal)
        assertEquals(original + MealUiModel("ข้าวมันไก่", 555, 27), vm.uiState.meals)
        assertEquals(MealAnalysis.Idle, vm.uiState.analysis)
    }

    @Test
    fun changingOrDismissingDraftCancelsRequests() = runTest {
        var cancelled = 0
        val vm = DashboardViewModel { _, _ ->
            try {
                delay(100)
                estimate
            } finally {
                cancelled++
            }
        }
        vm.onIntent(DashboardIntent.OpenEditMeal(0))
        vm.onIntent(DashboardIntent.AnalyzeMeal(FoodProvider.OpenAI))
        runCurrent()
        vm.onIntent(DashboardIntent.UpdateMealName("rice"))
        runCurrent()
        assertEquals(1, cancelled)
        vm.onIntent(DashboardIntent.AnalyzeMeal(FoodProvider.Claude))
        runCurrent()
        vm.onIntent(DashboardIntent.DismissAddMeal)
        vm.onIntent(DashboardIntent.OpenAddMeal)
        runCurrent()
        assertEquals(2, cancelled)
        advanceUntilIdle()
        assertEquals(MealAnalysis.Idle, vm.uiState.analysis)
        assertEquals("", vm.uiState.proteinInput)
    }

    @Test
    fun failedAnalysisPreservesManualEdits() = runTest {
        val vm = DashboardViewModel { _, _ -> error("network unavailable") }
        vm.onIntent(DashboardIntent.OpenEditMeal(0))
        val meal = vm.uiState.meals.first()
        vm.onIntent(DashboardIntent.UpdateProtein("12"))
        vm.onIntent(DashboardIntent.AnalyzeMeal(FoodProvider.OpenAI))
        advanceUntilIdle()
        assertEquals(
            MealAnalysis.Complete(FoodProvider.OpenAI, AnalysisResult.Failure.Unavailable),
            vm.uiState.analysis
        )
        vm.onIntent(DashboardIntent.SaveMeal)
        assertEquals(meal.copy(protein = 12), vm.uiState.meals.first())
    }

    @Test
    fun validatesResponse() {
        val json = """{"calories":540,"protein":27,"portion":"1 จาน"}"""
        assertEquals(estimate, parseEstimate(json))
        assertFails { parseEstimate(json.replace("540", "-1")) }
        assertFails { parseEstimate(json.replace("27", "1001")) }
        assertFails { parseEstimate(json.replace("1 จาน", "")) }
        assertFails { parseEstimate("{}") }
    }
}
