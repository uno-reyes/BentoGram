package com.bentogram.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.bentogram.app.data.local.room.BentoDatabase
import com.bentogram.app.domain.calculators.NutritionCalculator
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Home-Screen App Widget (Jetpack Glance):
 * Displays remaining calories, protein progress bar, and a color-coded 7-day weekly streak grid.
 */
class BentoGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = BentoDatabase.getInstance(context)
        val today = LocalDate.now().toEpochDay()
        val profile = db.userProfileDao().getProfileOnce() ?: com.bentogram.app.data.local.room.UserProfileEntity()
        val foodLogs = db.foodLogDao().getByDayOnce(today)
        val suppLogs = db.supplementLogDao().getAllOnce().filter { it.dateEpochDay == today }
        val totals = NutritionCalculator.computeDailyTotals(foodLogs, suppLogs, 0, profile)
        val targets = NutritionCalculator.computeDailyTargets(profile, totals)

        val remKcal = (targets.kcalTarget - totals.kcal).roundToInt()
        val proteinNow = totals.protein.roundToInt()
        val proteinGoal = targets.proteinTargetG

        // Compute 7-day streak boolean array
        val allLogs = db.foodLogDao().getAllOnce()
        val streak7 = (6 downTo 0).map { offset ->
            val d = today - offset
            allLogs.any { it.dateEpochDay == d }
        }

        provideContent {
            BentoWidgetContent(
                remKcal = remKcal,
                proteinNow = proteinNow,
                proteinGoal = proteinGoal,
                streak7 = streak7
            )
        }
    }
}

@Composable
private fun BentoWidgetContent(
    remKcal: Int,
    proteinNow: Int,
    proteinGoal: Int,
    streak7: List<Boolean>
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Color(0xFFFAF7F2))
            .padding(14.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(
            text = "BentoGram",
            style = TextStyle(
                color = ColorProvider(Color(0xFF6B9E78)),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = "$remKcal kcal left",
            style = TextStyle(
                color = ColorProvider(Color(0xFF2D2A26)),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        )
        Text(
            text = "Protein: ${proteinNow}g / ${proteinGoal}g",
            style = TextStyle(
                color = ColorProvider(Color(0xFF6F685F)),
                fontSize = 12.sp
            )
        )
        Spacer(GlanceModifier.height(8.dp))
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Horizontal.Start
        ) {
            streak7.forEach { logged ->
                Box(
                    modifier = GlanceModifier
                        .size(16.dp)
                        .background(if (logged) Color(0xFF6B9E78) else Color(0xFFE4DDD2))
                ) {}
                Spacer(GlanceModifier.width(5.dp))
            }
        }
    }
}

class BentoGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BentoGlanceWidget()
}
