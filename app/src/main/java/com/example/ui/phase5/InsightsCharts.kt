package com.example.ui.phase5

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.domain.ledger.CategorySpendSlice
import com.example.domain.ledger.DailySpendPoint
import com.example.domain.model.Money
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

@Composable
fun CategoryDonutChart(
  slices: List<CategorySpendSlice>,
  totalExpense: BigDecimal,
  modifier: Modifier = Modifier,
  masked: Boolean = false,
) {
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val sweepAngles =
    remember(slices, totalExpense) {
      if (totalExpense <= BigDecimal.ZERO || slices.isEmpty()) {
        emptyList()
      } else {
        slices.map { slice ->
          val ratio =
            slice.amount
              .divide(totalExpense, 4, RoundingMode.HALF_UP)
              .toFloat()
              .coerceIn(0f, 1f)
          Color(slice.colorHex) to (ratio * 360f)
        }
      }
    }

  Box(
    modifier = modifier.size(180.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokeWidth = size.minDimension * 0.16f
      val diameter = size.minDimension - strokeWidth
      val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
      val arcSize = Size(diameter, diameter)

      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth),
      )

      if (sweepAngles.isNotEmpty()) {
        var startAngle = -90f
        val gap = if (sweepAngles.size > 1) 2.5f else 0f
        sweepAngles.forEach { (color, rawSweep) ->
          val sweep = (rawSweep - gap).coerceAtLeast(1.5f)
          drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
          )
          startAngle += rawSweep
        }
      }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "Total Spend",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = Money.formatDisplayEtb(totalExpense, masked),
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
      )
    }
  }
}

@Composable
fun DailyExpenseSparklineChart(
  points: List<DailySpendPoint>,
  modifier: Modifier = Modifier,
  masked: Boolean = false,
) {
  val strokeColor = MaterialTheme.colorScheme.primary
  val guideColor = MaterialTheme.colorScheme.outlineVariant
  val surfaceColor = MaterialTheme.colorScheme.surface
  var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

  val maxExpense = remember(points) {
    points.maxOfOrNull { it.expense }?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
  }
  val peakPoint = remember(points) { points.maxByOrNull { it.expense } }
  val activePoint = selectedIndex?.let { idx -> points.getOrNull(idx) }

  Column(
    modifier = modifier.fillMaxWidth().testTag("daily_sparkline_chart"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (activePoint != null) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small,
      ) {
        Text(
          text = "Day ${activePoint.dayOfMonth}: ${Money.formatDisplayEtb(activePoint.expense, masked)}",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(132.dp)
          .pointerInput(points) {
            detectTapGestures { offset ->
              if (points.isNotEmpty() && size.width > 0) {
                val idx =
                  ((offset.x / size.width.toFloat()) * (points.size - 1))
                    .roundToInt()
                    .coerceIn(0, points.lastIndex)
                selectedIndex = if (selectedIndex == idx) null else idx
              }
            }
          }
          .pointerInput(points) {
            detectHorizontalDragGestures(
              onDragEnd = {},
              onHorizontalDrag = { change, _ ->
                if (points.isNotEmpty() && size.width > 0) {
                  val idx =
                    ((change.position.x / size.width.toFloat()) * (points.size - 1))
                      .roundToInt()
                      .coerceIn(0, points.lastIndex)
                  selectedIndex = idx
                }
              },
            )
          }
    ) {
      if (points.isEmpty()) return@Canvas

      val horizontalPad = 10f
      val topPad = 14f
      val bottomPad = 12f
      val usableWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
      val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
      val bottomY = topPad + usableHeight

      val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
      drawLine(
        color = guideColor.copy(alpha = 0.65f),
        start = Offset(horizontalPad, topPad + usableHeight * 0.5f),
        end = Offset(size.width - horizontalPad, topPad + usableHeight * 0.5f),
        strokeWidth = 1.5f,
        pathEffect = dashEffect,
      )
      drawLine(
        color = guideColor,
        start = Offset(horizontalPad, bottomY),
        end = Offset(size.width - horizontalPad, bottomY),
        strokeWidth = 2f,
      )

      val stepX = if (points.size > 1) usableWidth / (points.size - 1).toFloat() else 0f
      val coords =
        points.mapIndexed { idx, point ->
          val ratio =
            point.expense
              .divide(maxExpense, 4, RoundingMode.HALF_UP)
              .toFloat()
              .coerceIn(0f, 1f)
          val x = horizontalPad + idx * stepX
          val y = bottomY - (usableHeight * ratio)
          Offset(x, y)
        }

      val linePath = Path()
      val fillPath = Path()
      coords.forEachIndexed { index, pt ->
        if (index == 0) {
          linePath.moveTo(pt.x, pt.y)
          fillPath.moveTo(pt.x, bottomY)
          fillPath.lineTo(pt.x, pt.y)
        } else {
          val prev = coords[index - 1]
          val ctrlX = (prev.x + pt.x) / 2f
          linePath.cubicTo(ctrlX, prev.y, ctrlX, pt.y, pt.x, pt.y)
          fillPath.cubicTo(ctrlX, prev.y, ctrlX, pt.y, pt.x, pt.y)
        }
      }
      coords.lastOrNull()?.let { last ->
        fillPath.lineTo(last.x, bottomY)
        fillPath.close()
      }

      drawPath(
        path = fillPath,
        brush =
          Brush.verticalGradient(
            colors = listOf(strokeColor.copy(alpha = 0.28f), strokeColor.copy(alpha = 0.02f)),
            startY = topPad,
            endY = bottomY,
          ),
      )

      drawPath(
        path = linePath,
        color = strokeColor,
        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )

      val highlightIdx =
        selectedIndex ?: peakPoint?.let { pk ->
          if (pk.expense > BigDecimal.ZERO) points.indexOf(pk).takeIf { it >= 0 } else null
        }
      if (highlightIdx != null && highlightIdx in coords.indices) {
        val target = coords[highlightIdx]
        drawLine(
          color = strokeColor.copy(alpha = 0.35f),
          start = Offset(target.x, topPad),
          end = Offset(target.x, bottomY),
          strokeWidth = 2f,
          pathEffect = dashEffect,
        )
        drawCircle(color = strokeColor, radius = 9f, center = target)
        drawCircle(color = surfaceColor, radius = 4.5f, center = target)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Day 1",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (peakPoint != null && peakPoint.expense > BigDecimal.ZERO) {
        Text(
          text = "Peak: Day ${peakPoint.dayOfMonth} (${Money.formatDisplayEtb(peakPoint.expense, masked)})",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Text(
        text = "Day ${points.size}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun DailyExpenseBarChart(
  points: List<DailySpendPoint>,
  modifier: Modifier = Modifier,
  masked: Boolean = false,
) {
  val barColor = MaterialTheme.colorScheme.primary
  val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant
  val baselineColor = MaterialTheme.colorScheme.outlineVariant

  val maxExpense = remember(points) {
    points.maxOfOrNull { it.expense }?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
  }
  val peakPoint = remember(points) { points.maxByOrNull { it.expense } }
  val barRatios =
    remember(points, maxExpense) {
      points.map { point ->
        val hasValue = point.expense > BigDecimal.ZERO
        val ratio =
          if (hasValue) {
            point.expense.divide(maxExpense, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
          } else 0f
        hasValue to ratio
      }
    }

  Column(
    modifier = modifier.fillMaxWidth().testTag("daily_bar_chart"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
      if (barRatios.isEmpty()) return@Canvas
      val count = barRatios.size
      val slotWidth = size.width / count.toFloat()
      val barWidth = (slotWidth * 0.62f).coerceAtLeast(2f)
      val chartHeight = size.height - 6f

      drawLine(
        color = baselineColor,
        start = Offset(0f, chartHeight),
        end = Offset(size.width, chartHeight),
        strokeWidth = 2f,
      )

      barRatios.forEachIndexed { index, (hasValue, ratio) ->
        val barHeight = if (hasValue) {
          (chartHeight * ratio).coerceAtLeast(6f)
        } else {
          3f
        }
        val left = index * slotWidth + (slotWidth - barWidth) / 2f
        val top = chartHeight - barHeight
        drawRoundRect(
          color = if (hasValue) barColor else emptyBarColor,
          topLeft = Offset(left, top),
          size = Size(barWidth, barHeight),
          cornerRadius = CornerRadius(4f, 4f),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Day 1",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (peakPoint != null && peakPoint.expense > BigDecimal.ZERO) {
        Text(
          text = "Peak: Day ${peakPoint.dayOfMonth} (${Money.formatDisplayEtb(peakPoint.expense, masked)})",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Text(
        text = "Day ${points.size}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
