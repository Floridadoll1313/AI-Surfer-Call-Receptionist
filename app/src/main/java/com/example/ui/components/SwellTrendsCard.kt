package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.ui.theme.OceanColors
import com.example.ui.theme.OceanTheme
import java.util.Locale
import kotlin.math.roundToInt

enum class SwellChartMode(val id: String, val label: String) {
  AREA("area", "Volume Swell"),
  STACKED("stacked", "Sentiment Bars")
}

@Composable
fun SwellTrendsCard(
  calls: List<CallEntity>,
  modifier: Modifier = Modifier,
  nowMillis: Long = System.currentTimeMillis()
) {
  val colors = OceanTheme.colors
  var windowDays by rememberSaveable { mutableIntStateOf(30) }
  var chartMode by rememberSaveable { mutableStateOf(SwellChartMode.AREA) }
  var inspectedDayIndex by rememberSaveable { mutableStateOf<Int?>(null) }
  var highlightedSentimentId by rememberSaveable { mutableStateOf<String?>(null) }

  val snapshot = remember(calls, windowDays, nowMillis) {
    SwellTrendsCalculator.compute(calls = calls, windowDays = windowDays, nowMillis = nowMillis)
  }

  val activePoint = inspectedDayIndex
    ?.takeIf { it in snapshot.dailyPoints.indices }
    ?.let { snapshot.dailyPoints[it] }

  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.94f)),
    border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.5f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("swell_trends_card")
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Header + Delta Pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = colors.turquoise.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.35f)),
          modifier = Modifier.size(42.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Waves,
              contentDescription = "Swell Trends",
              tint = colors.turquoise,
              modifier = Modifier.size(22.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Swell Trends",
            color = colors.textPrimary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 16.sp
          )
          Text(
            text = "Last ${snapshot.windowDays} Days • Call Volume & Sentiment",
            color = colors.cyan,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        val deltaPrefix = if (snapshot.periodDeltaPercent > 0) "+" else ""
        val deltaColor = when {
          snapshot.totalCalls == 0 -> colors.textSecondary
          snapshot.periodDeltaPercent > 0 -> colors.seaGreen
          snapshot.periodDeltaPercent < 0 -> colors.sunsetOrange
          else -> colors.cyan
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = deltaColor.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, deltaColor.copy(alpha = 0.4f))
        ) {
          Text(
            text = if (snapshot.totalCalls == 0) "No Data" else "$deltaPrefix${snapshot.periodDeltaPercent}% Trend",
            color = deltaColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Window & Chart Mode Controls
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        listOf(30, 14, 7).forEach { days ->
          val selected = windowDays == days
          FilterChip(
            selected = selected,
            onClick = {
              windowDays = days
              inspectedDayIndex = null
            },
            label = {
              Text(
                text = "${days}D",
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.turquoise,
              selectedLabelColor = colors.abyss,
              containerColor = colors.abyss.copy(alpha = 0.7f),
              labelColor = colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (selected) Color.Transparent else colors.teal.copy(alpha = 0.45f)),
            modifier = Modifier
              .defaultMinSize(minHeight = 40.dp)
              .testTag("swell_window_$days")
          )
        }

        Spacer(modifier = Modifier.width(4.dp))

        SwellChartMode.entries.forEach { mode ->
          val selected = chartMode == mode
          FilterChip(
            selected = selected,
            onClick = { chartMode = mode },
            leadingIcon = {
              Icon(
                imageVector = if (mode == SwellChartMode.AREA) {
                  Icons.AutoMirrored.Filled.ShowChart
                } else {
                  Icons.Default.BarChart
                },
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (selected) colors.abyss else colors.goldenSun
              )
            },
            label = {
              Text(
                text = mode.label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.goldenSun,
              selectedLabelColor = colors.abyss,
              containerColor = colors.abyss.copy(alpha = 0.7f),
              labelColor = colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (selected) Color.Transparent else colors.teal.copy(alpha = 0.45f)),
            modifier = Modifier
              .defaultMinSize(minHeight = 40.dp)
              .testTag("swell_chart_mode_${mode.id}")
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // KPI Strip
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        SwellKpiPill(
          title = "${snapshot.windowDays}D Volume",
          value = snapshot.totalCalls.toString(),
          caption = String.format(Locale.US, "%.1f/day", snapshot.averageCallsPerDay),
          accent = colors.turquoise,
          modifier = Modifier.weight(1f)
        )
        SwellKpiPill(
          title = "Positive Tide",
          value = "${snapshot.positiveWaveRatePercent}%",
          caption = "Pos + VIP",
          accent = colors.seaGreen,
          modifier = Modifier.weight(1f)
        )
        SwellKpiPill(
          title = "Peak Swell",
          value = snapshot.peakDayCount.toString(),
          caption = snapshot.peakDayLabel,
          accent = colors.goldenSun,
          modifier = Modifier.weight(1f)
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (snapshot.totalCalls == 0) {
        SwellEmptyState(windowDays = snapshot.windowDays)
      } else {
        // Tooltip / Day Inspector (Recharts Tooltip equivalent)
        if (activePoint != null) {
          SwellDayTooltipCard(
            point = activePoint,
            canGoPrev = activePoint.dayIndex > 0,
            canGoNext = activePoint.dayIndex < snapshot.dailyPoints.lastIndex,
            onPrev = { inspectedDayIndex = (activePoint.dayIndex - 1).coerceAtLeast(0) },
            onNext = { inspectedDayIndex = (activePoint.dayIndex + 1).coerceAtMost(snapshot.dailyPoints.lastIndex) },
            onClear = { inspectedDayIndex = null }
          )
          Spacer(modifier = Modifier.height(10.dp))
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val isWide = maxWidth >= 560.dp
          if (isWide) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1.45f)) {
                SwellVolumeChartSection(
                  snapshot = snapshot,
                  chartMode = chartMode,
                  selectedDayIndex = inspectedDayIndex,
                  onSelectDayIndex = { inspectedDayIndex = it }
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                SwellSentimentDistributionSection(
                  snapshot = snapshot,
                  highlightedSentimentId = highlightedSentimentId,
                  onToggleSentiment = { catId ->
                    highlightedSentimentId = if (highlightedSentimentId == catId) null else catId
                  }
                )
              }
            }
          } else {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              SwellVolumeChartSection(
                snapshot = snapshot,
                chartMode = chartMode,
                selectedDayIndex = inspectedDayIndex,
                onSelectDayIndex = { inspectedDayIndex = it }
              )
              SwellSentimentDistributionSection(
                snapshot = snapshot,
                highlightedSentimentId = highlightedSentimentId,
                onToggleSentiment = { catId ->
                  highlightedSentimentId = if (highlightedSentimentId == catId) null else catId
                }
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SwellKpiPill(
  title: String,
  value: String,
  caption: String,
  accent: Color,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.abyss.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
      Text(
        text = title,
        color = colors.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = value,
        color = accent,
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold
      )
      Text(
        text = caption,
        color = colors.textPrimary.copy(alpha = 0.85f),
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun SwellVolumeChartSection(
  snapshot: SwellTrendsSnapshot,
  chartMode: SwellChartMode,
  selectedDayIndex: Int?,
  onSelectDayIndex: (Int) -> Unit
) {
  val colors = OceanTheme.colors
  val points = snapshot.dailyPoints
  val maxVal = (points.maxOfOrNull { it.totalCalls } ?: 1).coerceAtLeast(1)
  val midVal = (maxVal / 2f).roundToInt()

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colors.abyss.copy(alpha = 0.68f),
    border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (chartMode == SwellChartMode.AREA) {
            "Call Volume Curve (${snapshot.windowDays}D)"
          } else {
            "Daily Sentiment Breakdown (${snapshot.windowDays}D)"
          },
          color = colors.textPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "Tap or drag to inspect",
          color = colors.textSecondary,
          fontSize = 10.sp
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Y-Axis Labels
        Column(
          modifier = Modifier
            .width(24.dp)
            .height(160.dp)
            .padding(vertical = 8.dp),
          verticalArrangement = Arrangement.SpaceBetween,
          horizontalAlignment = Alignment.End
        ) {
          Text(text = maxVal.toString(), color = colors.textSecondary, fontSize = 9.sp)
          Text(text = midVal.toString(), color = colors.textSecondary, fontSize = 9.sp)
          Text(text = "0", color = colors.textSecondary, fontSize = 9.sp)
        }

        Spacer(modifier = Modifier.width(6.dp))

        Canvas(
          modifier = Modifier
            .weight(1f)
            .height(160.dp)
            .pointerInput(points.size) {
              detectTapGestures { offset ->
                if (size.width > 0 && points.isNotEmpty()) {
                  val slotW = size.width.toFloat() / points.size.toFloat()
                  val idx = (offset.x / slotW).toInt().coerceIn(0, points.lastIndex)
                  onSelectDayIndex(idx)
                }
              }
            }
            .pointerInput(points.size) {
              detectHorizontalDragGestures { change, _ ->
                change.consume()
                if (size.width > 0 && points.isNotEmpty()) {
                  val slotW = size.width.toFloat() / points.size.toFloat()
                  val idx = (change.position.x / slotW).toInt().coerceIn(0, points.lastIndex)
                  onSelectDayIndex(idx)
                }
              }
            }
            .testTag("swell_volume_chart_canvas")
        ) {
          val w = size.width
          val h = size.height
          if (w <= 0f || h <= 0f || points.isEmpty()) return@Canvas

          val topPad = 12.dp.toPx()
          val bottomPad = 10.dp.toPx()
          val chartH = (h - topPad - bottomPad).coerceAtLeast(24f)
          val baseY = topPad + chartH

          // Recharts-style dashed CartesianGrid
          val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
          for (i in 0..2) {
            val y = topPad + (chartH * i / 2f)
            drawLine(
              color = colors.teal.copy(alpha = 0.35f),
              start = Offset(0f, y),
              end = Offset(w, y),
              strokeWidth = 1.dp.toPx(),
              pathEffect = dashEffect
            )
          }

          val slotW = w / points.size.toFloat()
          val coords = points.mapIndexed { idx, pt ->
            val x = slotW * idx + slotW / 2f
            val y = baseY - ((pt.totalCalls.toFloat() / maxVal.toFloat()) * chartH)
            Offset(x, y)
          }

          if (chartMode == SwellChartMode.AREA) {
            // Smooth cubic wave path (Recharts type="monotone" style)
            val strokePath = Path().apply {
              moveTo(coords.first().x, coords.first().y)
              for (i in 0 until coords.lastIndex) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val ctrlX = (p0.x + p1.x) / 2f
                cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
              }
            }
            val areaPath = Path().apply {
              addPath(strokePath)
              lineTo(coords.last().x, baseY)
              lineTo(coords.first().x, baseY)
              close()
            }
            drawPath(
              path = areaPath,
              brush = Brush.verticalGradient(
                colors = listOf(
                  colors.turquoise.copy(alpha = 0.42f),
                  colors.teal.copy(alpha = 0.04f)
                ),
                startY = topPad,
                endY = baseY
              )
            )
            drawPath(
              path = strokePath,
              color = colors.turquoise,
              style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEachIndexed { idx, center ->
              val pt = points[idx]
              if (pt.totalCalls > 0 || selectedDayIndex == idx) {
                drawCircle(
                  color = colors.abyss,
                  radius = 4.dp.toPx(),
                  center = center
                )
                drawCircle(
                  color = if (selectedDayIndex == idx) colors.goldenSun else colors.turquoise,
                  radius = if (selectedDayIndex == idx) 3.5.dp.toPx() else 2.5.dp.toPx(),
                  center = center
                )
              }
            }
          } else {
            // Stacked Sentiment Bars across 30 days
            val barW = (slotW * 0.68f).coerceIn(3.dp.toPx(), 18.dp.toPx())
            points.forEachIndexed { idx, pt ->
              val centerX = coords[idx].x
              val barLeft = centerX - barW / 2f
              if (pt.totalCalls == 0) {
                drawRoundRect(
                  color = colors.teal.copy(alpha = 0.25f),
                  topLeft = Offset(barLeft, baseY - 2.dp.toPx()),
                  size = Size(barW, 2.dp.toPx()),
                  cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
              } else {
                var currentBottom = baseY
                val segments = listOf(
                  pt.positiveCount to colors.seaGreen,
                  pt.excitedVipCount to colors.turquoise,
                  pt.neutralCount to colors.goldenSun,
                  pt.urgentFrustratedCount to colors.coralAlert
                )
                segments.forEach { (segCount, segColor) ->
                  if (segCount > 0) {
                    val segH = ((segCount.toFloat() / maxVal.toFloat()) * chartH).coerceAtLeast(3.dp.toPx())
                    val segTop = (currentBottom - segH).coerceAtLeast(topPad)
                    drawRoundRect(
                      color = segColor,
                      topLeft = Offset(barLeft, segTop),
                      size = Size(barW, (currentBottom - segTop).coerceAtLeast(2f)),
                      cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    currentBottom = segTop - 1.dp.toPx()
                  }
                }
              }
            }
          }

          // Active Recharts Tooltip Crosshair Cursor
          if (selectedDayIndex != null && selectedDayIndex in coords.indices) {
            val activeCoord = coords[selectedDayIndex]
            drawLine(
              color = colors.goldenSun.copy(alpha = 0.85f),
              start = Offset(activeCoord.x, topPad),
              end = Offset(activeCoord.x, baseY),
              strokeWidth = 1.5.dp.toPx(),
              pathEffect = dashEffect
            )
            drawCircle(
              color = colors.goldenSun,
              radius = 5.dp.toPx(),
              center = activeCoord,
              style = Stroke(width = 2.dp.toPx())
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Evenly spaced X-axis ticks so 30 days fit cleanly without overlap
      val tickIndices = remember(points.size) {
        if (points.size <= 7) {
          points.indices.toList()
        } else {
          listOf(0, points.lastIndex / 3, (points.lastIndex * 2) / 3, points.lastIndex).distinct()
        }
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 30.dp),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        tickIndices.forEach { idx ->
          val pt = points[idx]
          Text(
            text = pt.axisLabel,
            color = if (pt.axisLabel == "Today") colors.turquoise else colors.textSecondary,
            fontSize = 9.sp,
            fontWeight = if (pt.axisLabel == "Today") FontWeight.Bold else FontWeight.Medium
          )
        }
      }
    }
  }
}

@Composable
private fun SwellDayTooltipCard(
  point: SwellDayPoint,
  canGoPrev: Boolean,
  canGoNext: Boolean,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onClear: () -> Unit
) {
  val colors = OceanTheme.colors
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.card.copy(alpha = 0.95f),
    border = BorderStroke(1.dp, colors.goldenSun.copy(alpha = 0.6f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("swell_day_tooltip")
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${point.axisLabel} (${point.shortDateLabel}) • ${point.totalCalls} call(s)",
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Pos ${point.positiveCount} • VIP ${point.excitedVipCount} • Neu ${point.neutralCount} • Urgent ${point.urgentFrustratedCount}",
            color = colors.cyan,
            fontSize = 10.sp
          )
        }
        IconButton(
          onClick = onPrev,
          enabled = canGoPrev,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("swell_tooltip_prev_day")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "Previous day",
            tint = if (canGoPrev) colors.turquoise else colors.muted
          )
        }
        IconButton(
          onClick = onNext,
          enabled = canGoNext,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("swell_tooltip_next_day")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Next day",
            tint = if (canGoNext) colors.turquoise else colors.muted
          )
        }
        IconButton(
          onClick = onClear,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("swell_tooltip_clear")
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close day inspector",
            tint = colors.textSecondary
          )
        }
      }
    }
  }
}

@Composable
private fun SwellSentimentDistributionSection(
  snapshot: SwellTrendsSnapshot,
  highlightedSentimentId: String?,
  onToggleSentiment: (String) -> Unit
) {
  val colors = OceanTheme.colors

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colors.abyss.copy(alpha = 0.68f),
    border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          imageVector = Icons.Default.PieChart,
          contentDescription = "Sentiment distribution chart",
          tint = colors.turquoise,
          modifier = Modifier.size(16.dp)
        )
        Text(
          text = "Sentiment Distribution (${snapshot.windowDays}D)",
          color = colors.textPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Recharts-style Donut Ring
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(116.dp)
        ) {
          Canvas(
            modifier = Modifier
              .size(112.dp)
              .testTag("swell_sentiment_donut_canvas")
          ) {
            val strokeW = 18.dp.toPx()
            val inset = strokeW / 2f
            val arcSize = Size(size.width - strokeW, size.height - strokeW)
            val nonZero = snapshot.sentimentSlices.filter { it.count > 0 }

            if (nonZero.isEmpty()) {
              drawArc(
                color = colors.teal.copy(alpha = 0.25f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW)
              )
            } else {
              var startAngle = -90f
              val gapDeg = if (nonZero.size > 1) 3f else 0f
              nonZero.forEach { slice ->
                val rawSweep = slice.fraction * 360f
                val sweep = (rawSweep - gapDeg).coerceAtLeast(2f)
                val segColor = sentimentColor(slice.category, colors)
                val isSelected = highlightedSentimentId == null || highlightedSentimentId == slice.category.id
                drawArc(
                  color = segColor.copy(alpha = if (isSelected) 1f else 0.35f),
                  startAngle = startAngle,
                  sweepAngle = sweep,
                  useCenter = false,
                  topLeft = Offset(inset, inset),
                  size = arcSize,
                  style = Stroke(
                    width = if (highlightedSentimentId == slice.category.id) strokeW + 3.dp.toPx() else strokeW,
                    cap = StrokeCap.Butt
                  )
                )
                startAngle += rawSweep
              }
            }
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "${snapshot.positiveWaveRatePercent}%",
              color = colors.seaGreen,
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold
            )
            Text(
              text = "Positive",
              color = colors.textSecondary,
              fontSize = 9.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }

        // Breakdown Legend + Horizontal Share Bars
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          snapshot.sentimentSlices.forEach { slice ->
            val segColor = sentimentColor(slice.category, colors)
            val selected = highlightedSentimentId == slice.category.id
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) colors.card.copy(alpha = 0.85f) else Color.Transparent)
                .clickable { onToggleSentiment(slice.category.id) }
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("swell_sentiment_row_${slice.category.id}")
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(8.dp)
                      .clip(CircleShape)
                      .background(segColor)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = slice.category.label,
                    color = colors.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                Text(
                  text = "${slice.count} (${slice.percentage}%)",
                  color = segColor,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
              }
              Spacer(modifier = Modifier.height(3.dp))
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(4.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(colors.card)
              ) {
                if (slice.fraction > 0f) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(slice.fraction.coerceIn(0.04f, 1f))
                      .height(4.dp)
                      .background(segColor)
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SwellEmptyState(windowDays: Int) {
  val colors = OceanTheme.colors
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.abyss.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.3f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("swell_trends_empty_state")
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(
        imageVector = Icons.Default.Waves,
        contentDescription = null,
        tint = colors.turquoise,
        modifier = Modifier.size(30.dp)
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "No Swell Activity in Last $windowDays Days",
        color = colors.textPrimary,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "30-day call volume curves and caller sentiment distributions populate automatically from incoming calls.",
        color = colors.textSecondary,
        fontSize = 11.sp,
        textAlign = TextAlign.Center
      )
    }
  }
}

private fun sentimentColor(category: CallSentimentCategory, colors: OceanColors): Color {
  return when (category) {
    CallSentimentCategory.POSITIVE -> colors.seaGreen
    CallSentimentCategory.EXCITED_VIP -> colors.turquoise
    CallSentimentCategory.NEUTRAL -> colors.goldenSun
    CallSentimentCategory.URGENT_FRUSTRATED -> colors.coralAlert
  }
}
