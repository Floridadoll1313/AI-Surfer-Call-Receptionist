package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.integrations.BusinessPhonesConfig
import com.example.ui.theme.OceanTheme
import java.util.Locale

enum class CallTrendChartMode(val id: String, val label: String) {
  VOLUME("volume", "7-Day Volume"),
  STATUS("status", "By Status"),
  LINES("lines", "Phone 1 vs 2")
}

@Composable
fun CallTrendsCard(
  calls: List<CallEntity>,
  phonesConfig: BusinessPhonesConfig = BusinessPhonesConfig(),
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  var chartMode by rememberSaveable { mutableStateOf(CallTrendChartMode.VOLUME) }
  val snapshot = remember(calls) { CallTrendsCalculator.compute(calls, days = 7) }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.92f)),
    border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.45f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("visual_call_trends_card")
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = colors.turquoise.copy(alpha = 0.18f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.TrendingUp,
              contentDescription = "Visual Call Trends",
              tint = colors.turquoise,
              modifier = Modifier.size(22.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Visual Call Trends (7 Days)",
            color = colors.textPrimary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
          Text(
            text = if (snapshot.totalCalls == 0) {
              "Waiting for real calls to chart daily volume"
            } else {
              "${snapshot.totalCalls} calls • Peak: ${snapshot.peakDayLabel} (${snapshot.peakDayCount}) • ${snapshot.resolutionRatePercent}% resolved"
            },
            color = colors.cyan,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Mode Selector Chips
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        CallTrendChartMode.entries.forEach { mode ->
          val selected = chartMode == mode
          FilterChip(
            selected = selected,
            onClick = { chartMode = mode },
            leadingIcon = {
              Icon(
                imageVector = when (mode) {
                  CallTrendChartMode.VOLUME -> Icons.AutoMirrored.Filled.ShowChart
                  CallTrendChartMode.STATUS -> Icons.Default.BarChart
                  CallTrendChartMode.LINES -> Icons.Default.PhoneAndroid
                },
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (selected) colors.abyss else colors.cyan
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
              selectedContainerColor = colors.turquoise,
              selectedLabelColor = colors.abyss,
              containerColor = colors.abyss.copy(alpha = 0.65f),
              labelColor = colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (selected) Color.Transparent else colors.teal.copy(alpha = 0.45f)),
            modifier = Modifier
              .defaultMinSize(minHeight = 40.dp)
              .testTag("trend_mode_${mode.id}")
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (snapshot.totalCalls == 0) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colors.abyss.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.3f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("call_trends_empty_state")
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ShowChart,
              contentDescription = null,
              tint = colors.cyan,
              modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "No Call Activity Yet",
              color = colors.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
            Text(
              text = "Visual 7-day trends, 2-phone split bars, and topic breakdowns populate automatically from real calls.",
              color = colors.textSecondary,
              fontSize = 11.sp,
              textAlign = TextAlign.Center
            )
          }
        }
      } else {
        // Daily value pills above bars
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          snapshot.dailyPoints.forEach { point ->
            Text(
              text = if (point.total > 0) point.total.toString() else "",
              color = if (point.dayLabel == "Today") colors.turquoise else colors.textSecondary,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f)
            )
          }
        }

        // Custom Compose Canvas Chart
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .padding(top = 4.dp)
            .testTag("call_trends_canvas")
        ) {
          val w = size.width
          val h = size.height
          if (w <= 0f || h <= 0f) return@Canvas

          val points = snapshot.dailyPoints
          val maxVal = (points.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
          val topPad = 12.dp.toPx()
          val bottomPad = 8.dp.toPx()
          val chartH = (h - topPad - bottomPad).coerceAtLeast(24f)

          // Horizontal reference gridlines (3 levels)
          val gridColor = colors.teal.copy(alpha = 0.25f)
          for (i in 0..2) {
            val y = topPad + (chartH * i / 2f)
            drawLine(
              color = gridColor,
              start = Offset(0f, y),
              end = Offset(w, y),
              strokeWidth = 1.dp.toPx()
            )
          }

          val colCount = points.size.coerceAtLeast(1)
          val slotWidth = w / colCount.toFloat()
          val barWidth = (slotWidth * 0.46f).coerceIn(10.dp.toPx(), 30.dp.toPx())
          val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

          // Area fill + trend polyline coordinates for VOLUME mode
          val linePoints = mutableListOf<Offset>()

          points.forEachIndexed { idx, pt ->
            val centerX = slotWidth * idx + slotWidth / 2f
            val totalRatio = pt.total.toFloat() / maxVal.toFloat()
            val barHeight = (chartH * totalRatio).coerceAtLeast(if (pt.total > 0) 8.dp.toPx() else 2.dp.toPx())
            val barTop = topPad + (chartH - barHeight)
            val barLeft = centerX - barWidth / 2f

            linePoints.add(Offset(centerX, barTop))

            when (chartMode) {
              CallTrendChartMode.VOLUME -> {
                val barBrush = Brush.verticalGradient(
                  colors = listOf(
                    colors.turquoise.copy(alpha = 0.92f),
                    colors.teal.copy(alpha = 0.45f)
                  ),
                  startY = barTop,
                  endY = topPad + chartH
                )
                drawRoundRect(
                  brush = barBrush,
                  topLeft = Offset(barLeft, barTop),
                  size = Size(barWidth, barHeight),
                  cornerRadius = corner
                )
              }

              CallTrendChartMode.STATUS -> {
                if (pt.total == 0) {
                  drawRoundRect(
                    color = colors.teal.copy(alpha = 0.25f),
                    topLeft = Offset(barLeft, topPad + chartH - 2.dp.toPx()),
                    size = Size(barWidth, 2.dp.toPx()),
                    cornerRadius = corner
                  )
                } else {
                  var currentBottom = topPad + chartH
                  val segments = listOf(
                    pt.reviewed to colors.seaGreen,
                    pt.pending to colors.sunsetOrange,
                    pt.escalated to colors.coralAlert
                  )
                  segments.forEach { (segCount, segColor) ->
                    if (segCount > 0) {
                      val segHeight = ((segCount.toFloat() / maxVal.toFloat()) * chartH).coerceAtLeast(4.dp.toPx())
                      val segTop = (currentBottom - segHeight).coerceAtLeast(topPad)
                      drawRoundRect(
                        color = segColor,
                        topLeft = Offset(barLeft, segTop),
                        size = Size(barWidth, (currentBottom - segTop).coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                      )
                      currentBottom = segTop - 1.dp.toPx()
                    }
                  }
                }
              }

              CallTrendChartMode.LINES -> {
                val halfBar = (barWidth * 0.46f).coerceAtLeast(5.dp.toPx())
                val gap = 2.dp.toPx()
                val p1H = if (pt.phone1Count > 0) ((pt.phone1Count.toFloat() / maxVal) * chartH).coerceAtLeast(6.dp.toPx()) else 2.dp.toPx()
                val p2H = if (pt.phone2Count > 0) ((pt.phone2Count.toFloat() / maxVal) * chartH).coerceAtLeast(6.dp.toPx()) else 2.dp.toPx()

                drawRoundRect(
                  color = if (pt.phone1Count > 0) colors.cyan else colors.teal.copy(alpha = 0.25f),
                  topLeft = Offset(centerX - halfBar - gap / 2f, topPad + chartH - p1H),
                  size = Size(halfBar, p1H),
                  cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                  color = if (pt.phone2Count > 0) colors.goldenSun else colors.teal.copy(alpha = 0.25f),
                  topLeft = Offset(centerX + gap / 2f, topPad + chartH - p2H),
                  size = Size(halfBar, p2H),
                  cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
              }
            }
          }

          if (chartMode == CallTrendChartMode.VOLUME && linePoints.size >= 2) {
            val linePath = Path().apply {
              moveTo(linePoints.first().x, linePoints.first().y)
              for (i in 1 until linePoints.size) {
                lineTo(linePoints[i].x, linePoints[i].y)
              }
            }
            drawPath(
              path = linePath,
              color = colors.goldenSun,
              style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            linePoints.forEach { center ->
              drawCircle(
                color = colors.abyss,
                radius = 4.5.dp.toPx(),
                center = center
              )
              drawCircle(
                color = colors.goldenSun,
                radius = 3.dp.toPx(),
                center = center
              )
            }
          }
        }

        // Day Labels Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          snapshot.dailyPoints.forEach { point ->
            Text(
              text = point.dayLabel,
              color = if (point.dayLabel == "Today") colors.turquoise else colors.textSecondary,
              fontSize = 10.sp,
              fontWeight = if (point.dayLabel == "Today") FontWeight.Bold else FontWeight.Medium,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f)
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Legend based on selected mode
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          when (chartMode) {
            CallTrendChartMode.VOLUME -> {
              TrendLegendDot("Daily Calls", colors.turquoise)
              TrendLegendDot("Volume Trend", colors.goldenSun)
              TrendLegendDot("Avg ${snapshot.avgDurationSeconds}s", colors.cyan)
            }
            CallTrendChartMode.STATUS -> {
              TrendLegendDot("Reviewed (${snapshot.reviewedCount})", colors.seaGreen)
              TrendLegendDot("Pending (${snapshot.pendingCount})", colors.sunsetOrange)
              TrendLegendDot("Escalated (${snapshot.escalatedCount})", colors.coralAlert)
            }
            CallTrendChartMode.LINES -> {
              TrendLegendDot("Phone 1 (${snapshot.phone1Count})", colors.cyan)
              TrendLegendDot("Phone 2 (${snapshot.phone2Count})", colors.goldenSun)
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2-Phone Distribution Split Bar
        val p1Fraction = (snapshot.phone1Count.toFloat() / snapshot.totalCalls.toFloat()).coerceIn(0f, 1f)
        val p1Percent = (p1Fraction * 100).toInt()
        val p2Percent = 100 - p1Percent

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.abyss.copy(alpha = 0.6f),
          border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = "Phone 1 (${phonesConfig.phone1Label.take(14)}): $p1Percent%",
                color = colors.cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "Phone 2 (${phonesConfig.phone2Label.take(14)}): $p2Percent%",
                color = colors.goldenSun,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.card)
            ) {
              if (snapshot.phone1Count > 0) {
                Box(
                  modifier = Modifier
                    .weight(snapshot.phone1Count.toFloat())
                    .height(8.dp)
                    .background(colors.cyan)
                )
              }
              if (snapshot.phone2Count > 0) {
                Box(
                  modifier = Modifier
                    .weight(snapshot.phone2Count.toFloat())
                    .height(8.dp)
                    .background(colors.goldenSun)
                )
              }
            }
          }
        }

        if (snapshot.topTopics.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            snapshot.topTopics.forEach { (topic, count) ->
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.card.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f))
              ) {
                Text(
                  text = "${topic.uppercase(Locale.US)}: $count",
                  color = colors.textPrimary,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TrendLegendDot(label: String, color: Color) {
  val colors = OceanTheme.colors
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .clip(CircleShape)
        .background(color)
    )
    Spacer(modifier = Modifier.width(5.dp))
    Text(
      text = label,
      color = colors.textSecondary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium
    )
  }
}
