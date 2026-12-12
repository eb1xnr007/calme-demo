package com.eb1xnr007.calme.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.eb1xnr007.calme.food.AnalysisResult
import com.eb1xnr007.calme.food.FoodProvider
import com.eb1xnr007.calme.screen.dashboard.contract.DashboardIntent
import com.eb1xnr007.calme.screen.dashboard.contract.DashboardUiState
import com.eb1xnr007.calme.screen.dashboard.contract.MAX_ANALYSIS_LENGTH
import com.eb1xnr007.calme.screen.dashboard.contract.MealAnalysis
import com.eb1xnr007.calme.theme.CalMeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMealSheet(state: DashboardUiState, onIntent: (DashboardIntent) -> Unit) = ModalBottomSheet(
    onDismissRequest = { onIntent(DashboardIntent.DismissAddMeal) },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = CalMeColors.Surface
) {
    val editing = state.editingMealIndex != null
    val focus = LocalFocusManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (editing) "แก้ไขรายการอาหาร" else "เพิ่มอาหาร",
            style = MaterialTheme.typography.titleLarge
        )
        CalMeTextField(
            state.mealName,
            { onIntent(DashboardIntent.UpdateMealName(it)) },
            "ชื่ออาหารและปริมาณ",
            Modifier.fillMaxWidth(),
            "เช่น ข้าวกะเพราไก่ 1 จาน ไข่ดาว 1 ฟอง"
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ประเมินแคลอรี่และโปรตีนด้วย AI", style = MaterialTheme.typography.labelLarge)
            Text(
                if (state.mealName.trim().length > MAX_ANALYSIS_LENGTH) {
                    "หากใช้ AI กรุณาระบุอาหารไม่เกิน $MAX_ANALYSIS_LENGTH ตัวอักษร"
                } else {
                    "เมื่อกดปุ่ม ระบบจะส่งเฉพาะชื่ออาหารและปริมาณไปยังผู้ให้บริการที่เลือก"
                },
                color = CalMeColors.Muted,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FoodProvider.entries.forEach { provider ->
                    OutlinedButton(
                        onClick = {
                            focus.clearFocus()
                            onIntent(DashboardIntent.AnalyzeMeal(provider))
                        },
                        modifier = Modifier.weight(1f),
                        enabled = state.canAnalyze
                    ) {
                        Text(provider.label)
                    }
                }
            }
            AnalysisFeedback(state.analysis) { onIntent(DashboardIntent.ApplyEstimate) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CalMeTextField(
                state.caloriesInput,
                { onIntent(DashboardIntent.UpdateCalories(it)) },
                "แคลอรี่ (kcal)",
                Modifier.weight(1f)
            )
            CalMeTextField(
                state.proteinInput,
                { onIntent(DashboardIntent.UpdateProtein(it)) },
                "โปรตีน (g)",
                Modifier.weight(1f)
            )
        }
        Button(
            { onIntent(DashboardIntent.SaveMeal) },
            Modifier.fillMaxWidth().height(52.dp),
            enabled = state.canSaveMeal
        ) { Text(if (editing) "บันทึกการแก้ไข" else "บันทึกมื้อนี้") }
    }
}

@Composable
private fun AnalysisFeedback(analysis: MealAnalysis, onApply: () -> Unit) {
    when (analysis) {
        MealAnalysis.Idle -> Unit
        is MealAnalysis.Loading -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "กำลังประเมินด้วย ${analysis.provider.label}…",
                style = MaterialTheme.typography.bodyMedium
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        is MealAnalysis.Complete -> when (val result = analysis.result) {
            is AnalysisResult.Estimate -> Surface(
                shape = MaterialTheme.shapes.medium,
                color = CalMeColors.SurfaceSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        "${analysis.provider.label} ประเมินจาก ${result.portion}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${result.calories} kcal  ·  โปรตีน ${result.protein} g",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onApply) {
                        Text("ใช้ค่าประมาณนี้", color = CalMeColors.PrimaryDark)
                    }
                }
            }
            is AnalysisResult.Failure -> Text(
                when (result) {
                    AnalysisResult.Failure.UnknownFood ->
                        "ไม่พบอาหาร ลองระบุชื่อและปริมาณให้ชัดเจนขึ้น"
                    AnalysisResult.Failure.NotConfigured ->
                        "ยังไม่ได้ตั้งค่า ${analysis.provider.label} บนเซิร์ฟเวอร์"
                    AnalysisResult.Failure.RateLimited ->
                        "คำขอเกินกำหนด กรุณาลองใหม่ภายหลัง"
                    AnalysisResult.Failure.Unavailable ->
                        "ประเมินไม่ได้ ลองอีกครั้งหรือกรอกข้อมูลเอง"
                },
                color = CalMeColors.Danger,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
