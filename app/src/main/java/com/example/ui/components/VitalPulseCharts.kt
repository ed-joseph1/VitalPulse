package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DailyActivitySummary
import com.example.model.DateUtils
import com.example.model.WeightEntry
import kotlin.math.max
import kotlin.math.min

@Composable
fun DateSwitcherBar(
  dateKey: String,
  onPreviousDay: () -> Unit,
  onNextDay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isToday = dateKey >= DateUtils.todayKey()
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(
        onClick = onPreviousDay,
        modifier = Modifier.testTag("date_previous_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
          contentDescription = "Previous day",
        )
      }
      Text(
        text = DateUtils.formatDisplayDate(dateKey),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      IconButton(
        onClick = onNextDay,
        enabled = !isToday,
        modifier = Modifier.testTag("date_next_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = "Next day",
        )
      }
    }
  }
}

@Composable
fun DualVitalityRings(
  caloriesEaten: Long,
  caloriesTarget: Long,
  caloriesBurned: Long,
  steps: Long,
  stepsTarget: Long,
  modifier: Modifier = Modifier,
) {
  val effectiveBudget = (caloriesTarget + caloriesBurned).coerceAtLeast(1L)
  val calorieProgress by animateFloatAsState(
    targetValue = (caloriesEaten.toFloat() / effectiveBudget.toFloat()).coerceIn(0f, 1.15f),
    animationSpec = tween(durationMillis = 650),
    label = "calorieRing",
  )
  val stepsProgress by animateFloatAsState(
    targetValue = (steps.toFloat() / stepsTarget.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 750),
    label = "stepsRing",
  )

  val isOverBudget = caloriesEaten > effectiveBudget
  val outerColor = if (isOverBudget) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
  val innerColor = MaterialTheme.colorScheme.tertiary
  val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)

  val remaining = effectiveBudget - caloriesEaten

  Box(
    modifier = modifier.size(168.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val outerStroke = 14.dp.toPx()
      val innerStroke = 11.dp.toPx()
      val gap = 10.dp.toPx()

      val outerDiameter = size.minDimension - outerStroke
      val outerTopLeft = Offset(outerStroke / 2f, outerStroke / 2f)
      val outerSize = Size(outerDiameter, outerDiameter)

      drawArc(
        color = trackColor,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = outerTopLeft,
        size = outerSize,
        style = Stroke(width = outerStroke, cap = StrokeCap.Round),
      )
      drawArc(
        color = outerColor,
        startAngle = -90f,
        sweepAngle = (calorieProgress.coerceAtMost(1f) * 360f),
        useCenter = false,
        topLeft = outerTopLeft,
        size = outerSize,
        style = Stroke(width = outerStroke, cap = StrokeCap.Round),
      )

      val innerInset = outerStroke + gap + innerStroke / 2f
      val innerDiameter = (size.minDimension - innerInset * 2f).coerceAtLeast(24f)
      val innerTopLeft = Offset(innerInset, innerInset)
      val innerSize = Size(innerDiameter, innerDiameter)

      drawArc(
        color = trackColor,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = innerTopLeft,
        size = innerSize,
        style = Stroke(width = innerStroke, cap = StrokeCap.Round),
      )
      drawArc(
        color = innerColor,
        startAngle = -90f,
        sweepAngle = stepsProgress * 360f,
        useCenter = false,
        topLeft = innerTopLeft,
        size = innerSize,
        style = Stroke(width = innerStroke, cap = StrokeCap.Round),
      )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = if (remaining >= 0) "$remaining" else "+${-remaining}",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = if (remaining >= 0) "kcal left" else "kcal over",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun MacroProgressBar(
  label: String,
  grams: Long,
  targetGrams: Long,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val fraction by animateFloatAsState(
    targetValue = (grams.toFloat() / targetGrams.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 550),
    label = "macro_$label",
  )

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.titleSmall)
      }
      Text(
        text = "${grams}g / ${targetGrams}g",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(9.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(fraction = fraction)
          .height(9.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(accentColor),
      )
    }
  }
}

@Composable
fun SevenDayStepsChart(
  activities: List<DailyActivitySummary>,
  stepsTarget: Long,
  modifier: Modifier = Modifier,
) {
  val barColor = MaterialTheme.colorScheme.primary
  val metTargetColor = MaterialTheme.colorScheme.secondary
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val targetLineColor = MaterialTheme.colorScheme.tertiary

  val maxSteps = max(
    stepsTarget,
    activities.maxOfOrNull { it.steps } ?: stepsTarget,
  ).coerceAtLeast(1000L)

  Column(modifier = modifier.fillMaxWidth()) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(136.dp),
    ) {
      if (activities.isEmpty()) return@Canvas
      val count = activities.size
      val slotWidth = size.width / count.toFloat()
      val barWidth = (slotWidth * 0.48f).coerceIn(14.dp.toPx(), 34.dp.toPx())
      val chartHeight = size.height - 8.dp.toPx()

      val targetRatio = (stepsTarget.toFloat() / maxSteps.toFloat()).coerceIn(0.05f, 1f)
      val targetY = size.height - (chartHeight * targetRatio)
      drawLine(
        color = targetLineColor.copy(alpha = 0.55f),
        start = Offset(0f, targetY),
        end = Offset(size.width, targetY),
        strokeWidth = 2.dp.toPx(),
      )

      activities.forEachIndexed { index, item ->
        val left = index * slotWidth + (slotWidth - barWidth) / 2f
        val barRatio = (item.steps.toFloat() / maxSteps.toFloat()).coerceIn(0f, 1f)
        val barH = (chartHeight * barRatio).coerceAtLeast(if (item.steps > 0) 6.dp.toPx() else 2.dp.toPx())

        drawRoundRect(
          color = trackColor,
          topLeft = Offset(left, 4.dp.toPx()),
          size = Size(barWidth, chartHeight),
          cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )

        val fillColor = if (item.steps >= stepsTarget) metTargetColor else barColor
        drawRoundRect(
          color = fillColor,
          topLeft = Offset(left, size.height - barH),
          size = Size(barWidth, barH),
          cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      activities.forEach { item ->
        Text(
          text = DateUtils.shortDayLabel(item.dateKey),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun WeightTrendChart(
  entries: List<WeightEntry>,
  targetWeightKg: Double?,
  useLbs: Boolean,
  modifier: Modifier = Modifier,
) {
  val lineColor = MaterialTheme.colorScheme.primary
  val targetColor = MaterialTheme.colorScheme.tertiary
  val pointCenterColor = MaterialTheme.colorScheme.surface
  val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

  val chronological = entries
    .sortedBy { it.recordedAtEpochMs }
    .takeLast(12)

  val unitMultiplier = if (useLbs) 2.20462 else 1.0
  val unitSuffix = if (useLbs) "lb" else "kg"

  val values = chronological.map { (it.weightKg * unitMultiplier).toFloat() }
  val targetVal = targetWeightKg?.let { (it * unitMultiplier).toFloat() }

  val rawMin = min(values.minOrNull() ?: 60f, targetVal ?: Float.MAX_VALUE)
  val rawMax = max(values.maxOrNull() ?: 80f, targetVal ?: Float.MIN_VALUE)
  val padding = ((rawMax - rawMin) * 0.25f).coerceAtLeast(1.5f)
  val minY = rawMin - padding
  val maxY = rawMax + padding
  val span = (maxY - minY).coerceAtLeast(1f)

  Column(modifier = modifier.fillMaxWidth()) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp),
    ) {
      if (values.isEmpty()) return@Canvas
      val padH = 12.dp.toPx()
      val padV = 12.dp.toPx()
      val drawW = (size.width - padH * 2f).coerceAtLeast(1f)
      val drawH = (size.height - padV * 2f).coerceAtLeast(1f)

      // Subtle horizontal reference grid
      for (i in 0..2) {
        val y = padV + drawH * (i / 2f)
        drawLine(
          color = gridColor,
          start = Offset(padH, y),
          end = Offset(size.width - padH, y),
          strokeWidth = 1.dp.toPx(),
        )
      }

      if (targetVal != null) {
        val normTarget = ((targetVal - minY) / span).coerceIn(0f, 1f)
        val targetY = padV + drawH * (1f - normTarget)
        drawLine(
          color = targetColor.copy(alpha = 0.8f),
          start = Offset(padH, targetY),
          end = Offset(size.width - padH, targetY),
          strokeWidth = 2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
        )
      }

      val points = values.mapIndexed { idx, value ->
        val x = if (values.size == 1) {
          padH + drawW / 2f
        } else {
          padH + drawW * (idx.toFloat() / (values.size - 1).toFloat())
        }
        val norm = ((value - minY) / span).coerceIn(0f, 1f)
        val y = padV + drawH * (1f - norm)
        Offset(x, y)
      }

      if (points.size >= 2) {
        val linePath = Path().apply {
          moveTo(points.first().x, points.first().y)
          for (i in 1 until points.size) {
            lineTo(points[i].x, points[i].y)
          }
        }
        drawPath(
          path = linePath,
          color = lineColor,
          style = Stroke(
            width = 3.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
        )
      }

      points.forEach { pt ->
        drawCircle(
          color = lineColor,
          radius = 5.dp.toPx(),
          center = pt,
        )
        drawCircle(
          color = pointCenterColor,
          radius = 2.5.dp.toPx(),
          center = pt,
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      val firstLabel = chronological.firstOrNull()?.dateKey?.let { DateUtils.shortDayLabel(it) } ?: ""
      val latestVal = values.lastOrNull()?.let { "${"%.1f".format(it)} $unitSuffix" } ?: ""
      Text(
        text = if (chronological.size > 1) "Earliest: $firstLabel" else "Latest: $latestVal",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (targetVal != null) {
        Text(
          text = "Target: ${"%.1f".format(targetVal)} $unitSuffix",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.tertiary,
        )
      }
    }
  }
}
