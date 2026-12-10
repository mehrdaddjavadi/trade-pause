package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.TradePauseTheme
import com.example.core.localization.NumeralStyle
import com.example.core.localization.PersianUtils
import kotlin.math.max
import kotlin.math.min

@Composable
fun TradePauseBrandLogo(modifier: Modifier = Modifier, size: Dp = 64.dp) {
  Image(
    painter = painterResource(id = R.drawable.ic_tradepause_logo),
    contentDescription = stringResource(id = R.string.cd_app_logo),
    modifier = modifier.size(size),
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradePauseTopBar(
  title: String,
  subtitle: String? = null,
  onBackClick: (() -> Unit)? = null,
  onSettingsClick: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  CenterAlignedTopAppBar(
    colors =
      TopAppBarDefaults.centerAlignedTopAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
        titleContentColor = MaterialTheme.colorScheme.onBackground,
      ),
    navigationIcon = {
      if (onBackClick != null) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier.testTag("top_bar_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "بازگشت",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
      }
    },
    title = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = TradePauseTheme.colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    actions = {
      actions()
      if (onSettingsClick != null) {
        IconButton(
          onClick = onSettingsClick,
          modifier = Modifier.testTag("top_bar_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = "تنظیمات",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
      }
    },
  )
}

@Composable
fun TradePauseCard(
  modifier: Modifier = Modifier,
  containerColor: Color = TradePauseTheme.colors.cardSurface,
  borderColor: Color = TradePauseTheme.colors.divider,
  onClick: (() -> Unit)? = null,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val cardModifier =
    if (onClick != null) {
      modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)
    } else {
      modifier.fillMaxWidth()
    }
  Card(
    modifier = cardModifier,
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(contentPadding), content = content)
  }
}

@Composable
fun StatusBadge(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = color,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SectionHeader(
  title: String,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    if (actionLabel != null && onActionClick != null) {
      TextButton(onClick = onActionClick) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
fun DisciplineScoreGauge(
  score: Int?,
  numeralStyle: NumeralStyle,
  modifier: Modifier = Modifier,
  size: Dp = 156.dp,
) {
  val targetSweep = if (score != null) (score.coerceIn(0, 100) / 100f) * 240f else 0f
  val animatedSweep by
    animateFloatAsState(
      targetValue = targetSweep,
      animationSpec = tween(durationMillis = 700),
      label = "discipline_gauge",
    )
  val trackColor = TradePauseTheme.colors.divider
  val arcColor =
    when {
      score == null -> TradePauseTheme.colors.disabled
      score >= 75 -> TradePauseTheme.colors.success
      score >= 50 -> MaterialTheme.colorScheme.primary
      score >= 30 -> TradePauseTheme.colors.warning
      else -> TradePauseTheme.colors.danger
    }

  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.size(size)) {
      val strokeWidth = 14.dp.toPx()
      val inset = strokeWidth / 2f
      val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
      drawArc(
        color = trackColor,
        startAngle = 150f,
        sweepAngle = 240f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
      if (animatedSweep > 0f) {
        drawArc(
          color = arcColor,
          startAngle = 150f,
          sweepAngle = animatedSweep,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text =
          if (score != null) PersianUtils.formatInt(score, numeralStyle)
          else "—",
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        color = if (score != null) arcColor else TradePauseTheme.colors.secondaryText,
      )
      Text(
        text = if (score != null) "از ${PersianUtils.formatInt(100, numeralStyle)}" else "داده ناکافی",
        style = MaterialTheme.typography.labelMedium,
        color = TradePauseTheme.colors.secondaryText,
      )
    }
  }
}

@Composable
fun MetricTile(
  label: String,
  value: String,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
) {
  TradePauseCard(
    modifier = modifier,
    contentPadding = PaddingValues(12.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = TradePauseTheme.colors.secondaryText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      color = accentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = TradePauseTheme.colors.secondaryText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector,
  title: String,
  description: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  TradePauseCard(modifier = modifier) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier =
          Modifier.size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = TradePauseTheme.colors.secondaryText,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(14.dp))
        Button(onClick = onAction) {
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String,
  dismissLabel: String = "انصراف",
  isDestructive: Boolean = false,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TradePauseTheme.colors.cardSurface,
    title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
    text = {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TradePauseTheme.colors.secondaryText,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          if (isDestructive) {
            ButtonDefaults.buttonColors(
              containerColor = TradePauseTheme.colors.danger,
              contentColor = Color.White,
            )
          } else {
            ButtonDefaults.buttonColors()
          },
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text(dismissLabel) }
    },
  )
}

@Composable
fun SimpleSparklineChart(
  values: List<Double>,
  lineColor: Color = MaterialTheme.colorScheme.primary,
  zeroLineColor: Color = TradePauseTheme.colors.divider,
  modifier: Modifier = Modifier.fillMaxWidth().height(160.dp),
) {
  if (values.isEmpty()) return
  Canvas(modifier = modifier) {
    val minVal = min(0.0, values.minOrNull() ?: 0.0)
    val maxVal = max(0.0, values.maxOrNull() ?: 1.0)
    val range = (maxVal - minVal).takeIf { it > 1e-9 } ?: 1.0
    val padV = 12.dp.toPx()
    val usableH = (size.height - padV * 2).coerceAtLeast(1f)
    val zeroY = padV + usableH * ((maxVal - 0.0) / range).toFloat()

    // Zero baseline
    drawLine(
      color = zeroLineColor,
      start = Offset(0f, zeroY),
      end = Offset(size.width, zeroY),
      strokeWidth = 1.dp.toPx(),
    )

    if (values.size == 1) {
      val y = padV + usableH * ((maxVal - values.first()) / range).toFloat()
      drawCircle(color = lineColor, radius = 5.dp.toPx(), center = Offset(size.width / 2f, y))
      return@Canvas
    }

    val stepX = size.width / (values.size - 1).coerceAtLeast(1)
    val path = Path()
    values.forEachIndexed { idx, v ->
      val x = idx * stepX
      val y = padV + usableH * ((maxVal - v) / range).toFloat()
      if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path = path, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

    values.forEachIndexed { idx, v ->
      val x = idx * stepX
      val y = padV + usableH * ((maxVal - v) / range).toFloat()
      drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
    }
  }
}

@Composable
fun SimpleBarComparisonChart(
  items: List<Pair<String, Double>>,
  positiveColor: Color = TradePauseTheme.colors.success,
  negativeColor: Color = TradePauseTheme.colors.danger,
  numeralStyle: NumeralStyle = NumeralStyle.PERSIAN,
  modifier: Modifier = Modifier.fillMaxWidth(),
) {
  val maxAbs = items.maxOfOrNull { kotlin.math.abs(it.second) }?.takeIf { it > 1e-9 } ?: 1.0
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.forEach { (label, value) ->
      val ratio = (kotlin.math.abs(value) / maxAbs).toFloat().coerceIn(0.05f, 1f)
      val barColor = if (value >= 0) positiveColor else negativeColor
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = PersianUtils.formatNumber(value, 1, numeralStyle),
            style = MaterialTheme.typography.labelMedium,
            color = barColor,
          )
        }
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(TradePauseTheme.colors.divider.copy(alpha = 0.5f)),
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth(ratio)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(barColor),
          )
        }
      }
    }
  }
}
