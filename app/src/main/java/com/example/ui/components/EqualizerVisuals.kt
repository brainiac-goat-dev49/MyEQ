package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioBandInfo
import com.example.data.model.AudioDeviceCategory
import com.example.data.model.ConnectedAudioDevice
import com.example.data.model.ControlStyle
import com.example.ui.theme.LocalMyEqExtraColors
import com.example.ui.theme.MonoNumericTextStyle
import kotlin.math.roundToInt

@Composable
fun ConnectedDevicePill(
  device: ConnectedAudioDevice,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extras = LocalMyEqExtraColors.current
  val icon =
    when (device.category) {
      AudioDeviceCategory.BLUETOOTH_TWS,
      AudioDeviceCategory.BLUETOOTH_OVER_EAR,
      AudioDeviceCategory.BLUETOOTH_SPEAKER -> Icons.Rounded.BluetoothAudio
      AudioDeviceCategory.WIRED_HEADSET -> Icons.Rounded.Headphones
      AudioDeviceCategory.USB_AUDIO -> Icons.Rounded.Usb
      AudioDeviceCategory.SPEAKER -> Icons.Rounded.Speaker
    }

  val tint =
    if (device.isExternal) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick)
        .testTag("connected_device_pill"),
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .clip(CircleShape)
            .background(if (device.isExternal) extras.signalActive else tint.copy(alpha = 0.5f))
      )
      Icon(
        imageVector = icon,
        contentDescription = device.category.label,
        tint = tint,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = device.displayName,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun EqualizerBandDeck(
  bands: List<AudioBandInfo>,
  masterEnabled: Boolean,
  controlStyle: ControlStyle,
  onBandChanged: (Int, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val outline = MaterialTheme.colorScheme.outline
  val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
  val activeColor = if (masterEnabled) primary else MaterialTheme.colorScheme.onSurfaceVariant

  val animatedNorms =
    bands.map { band ->
      val span = (band.maxLevelMb - band.minLevelMb).coerceAtLeast(1)
      val norm = (band.levelMb - band.minLevelMb).toFloat() / span.toFloat()
      val animated by
        animateFloatAsState(
          targetValue = norm.coerceIn(0f, 1f),
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "band_${band.index}",
        )
      animated
    }

  Column(modifier = modifier.fillMaxWidth()) {
    // Interactive spline graph + interactive band columns
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(228.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(surfaceVariant.copy(alpha = 0.38f))
          .border(1.dp, outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
          .padding(horizontal = 10.dp, vertical = 14.dp)
    ) {
      // Background frequency grid + curve
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val padY = 14.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        // Horizontal dB reference lines (+15dB, 0dB, -15dB)
        listOf(0f, 0.5f, 1f).forEach { frac ->
          val y = padY + frac * usableH
          drawLine(
            color = outline.copy(alpha = if (frac == 0.5f) 0.7f else 0.3f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = if (frac == 0.5f) 1.5.dp.toPx() else 1.dp.toPx(),
          )
        }

        if (animatedNorms.size >= 2) {
          val count = animatedNorms.size
          val stepX = w / count
          val points =
            animatedNorms.mapIndexed { idx, norm ->
              val x = stepX * idx + stepX / 2f
              val y = padY + (1f - norm) * usableH
              Offset(x, y)
            }

          val curvePath =
            Path().apply {
              moveTo(0f, points.first().y)
              lineTo(points.first().x, points.first().y)
              for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
              }
              lineTo(w, points.last().y)
            }

          val fillPath =
            Path().apply {
              addPath(curvePath)
              lineTo(w, h)
              lineTo(0f, h)
              close()
            }

          drawPath(
            path = fillPath,
            brush =
              Brush.verticalGradient(
                colors = listOf(activeColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h,
              ),
          )
          drawPath(
            path = curvePath,
            color = activeColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
          )
        }
      }

      // 5 interactive vertical sliders / segmented bars overlaid cleanly
      Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        bands.forEachIndexed { idx, band ->
          val norm = animatedNorms.getOrElse(idx) { 0.5f }
          VerticalBandSlider(
            band = band,
            normalizedValue = norm,
            activeColor = activeColor,
            segmented = controlStyle == ControlStyle.SEGMENTED_BARS,
            onValueChange = { levelMb -> onBandChanged(band.index, levelMb) },
            modifier =
              Modifier.weight(1f)
                .fillMaxHeight()
                .testTag("eq_band_slider_${band.index}"),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Numeric dB and Hz labels row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      bands.forEach { band ->
        val db = band.levelMb / 100f
        val formattedDb = if (db >= 0f) "+${"%.1f".format(db)}" else "${"%.1f".format(db)}"
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${formattedDb}dB",
            style = MonoNumericTextStyle,
            color =
              if (masterEnabled && band.levelMb != 0) activeColor
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun VerticalBandSlider(
  band: AudioBandInfo,
  normalizedValue: Float,
  activeColor: Color,
  segmented: Boolean,
  onValueChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var trackHeightPx by remember { mutableFloatStateOf(1f) }
  val trackBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
  val thumbInner = MaterialTheme.colorScheme.surface

  fun updateFromOffsetY(offsetY: Float) {
    val pad = trackHeightPx * 0.08f
    val usable = (trackHeightPx - pad * 2f).coerceAtLeast(1f)
    val clamped = ((offsetY - pad) / usable).coerceIn(0f, 1f)
    val norm = 1f - clamped
    val span = band.maxLevelMb - band.minLevelMb
    val rawMb = band.minLevelMb + (norm * span).roundToInt()
    // Snap softly near 0 dB for crisp flat return
    val snapped = if (kotlin.math.abs(rawMb) < 60) 0 else (rawMb / 50f).roundToInt() * 50
    onValueChange(snapped.coerceIn(band.minLevelMb, band.maxLevelMb))
  }

  Box(
    modifier =
      modifier
        .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
        .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
          detectTapGestures { offset -> updateFromOffsetY(offset.y) }
        }
        .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
          detectDragGestures { change, _ ->
            change.consume()
            updateFromOffsetY(change.position.y)
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val padY = 14.dp.toPx()
      val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
      val thumbY = padY + (1f - normalizedValue) * usableH
      val zeroY = padY + 0.5f * usableH

      if (segmented) {
        val segCount = 11
        val segW = 16.dp.toPx()
        val gap = 4.dp.toPx()
        val segH = ((usableH - gap * (segCount - 1)) / segCount).coerceAtLeast(3.dp.toPx())
        for (i in 0 until segCount) {
          val segNorm = 1f - (i.toFloat() / (segCount - 1))
          val yTop = padY + i * (segH + gap)
          val lit = segNorm <= normalizedValue + 0.03f
          drawRoundRect(
            color = if (lit) activeColor else trackBg,
            topLeft = Offset(cx - segW / 2f, yTop),
            size = Size(segW, segH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }
      } else {
        // Track background
        drawLine(
          color = trackBg,
          start = Offset(cx, padY),
          end = Offset(cx, padY + usableH),
          strokeWidth = 5.dp.toPx(),
          cap = StrokeCap.Round,
        )
        // Active fill from center 0dB line to thumb
        drawLine(
          color = activeColor,
          start = Offset(cx, zeroY),
          end = Offset(cx, thumbY),
          strokeWidth = 5.dp.toPx(),
          cap = StrokeCap.Round,
        )
        // Thumb ring
        drawCircle(
          color = activeColor,
          radius = 10.dp.toPx(),
          center = Offset(cx, thumbY),
        )
        drawCircle(
          color = thumbInner,
          radius = 4.5.dp.toPx(),
          center = Offset(cx, thumbY),
        )
      }
    }
  }
}

@Composable
fun RotaryEffectDial(
  title: String,
  valueFraction: Float,
  readout: String,
  accentColor: Color,
  enabled: Boolean,
  onFractionChange: (Float) -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val animatedFraction by
    animateFloatAsState(
      targetValue = valueFraction.coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "dial_$title",
    )
  val effectiveColor =
    if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
  val trackBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
  val latestFraction by androidx.compose.runtime.rememberUpdatedState(valueFraction)

  Surface(
    modifier = modifier.testTag(testTag),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Box(
        modifier =
          Modifier.size(92.dp)
            .pointerInput(enabled) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                val delta = (dragAmount.x - dragAmount.y) / 220f
                onFractionChange((latestFraction + delta).coerceIn(0f, 1f))
              }
            },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val stroke = 9.dp.toPx()
          val inset = stroke / 2f
          val arcSize = Size(size.width - stroke, size.height - stroke)
          drawArc(
            color = trackBg,
            startAngle = 135f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
          )
          if (animatedFraction > 0.005f) {
            drawArc(
              color = effectiveColor,
              startAngle = 135f,
              sweepAngle = 270f * animatedFraction,
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = arcSize,
              style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
          }
        }
        Text(
          text = readout,
          style = MonoNumericTextStyle.copy(fontWeight = FontWeight.Bold),
          color = effectiveColor,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { onFractionChange((valueFraction - 0.1f).coerceIn(0f, 1f)) },
          modifier = Modifier.size(48.dp).testTag("${testTag}_minus"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Remove,
            contentDescription = "Decrease $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = { onFractionChange((valueFraction + 0.1f).coerceIn(0f, 1f)) },
          modifier = Modifier.size(48.dp).testTag("${testTag}_plus"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Increase $title",
            tint = effectiveColor,
          )
        }
      }
    }
  }
}

@Composable
fun PresetMiniSparkline(
  bandsMb: List<Int>,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.width(56.dp).height(24.dp)) {
    if (bandsMb.isEmpty()) return@Canvas
    val stepX = size.width / (bandsMb.size - 1).coerceAtLeast(1)
    val path = Path()
    bandsMb.forEachIndexed { idx, mb ->
      val norm = ((mb + 1500f) / 3000f).coerceIn(0f, 1f)
      val x = idx * stepX
      val y = size.height - norm * size.height
      if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
      path = path,
      color = color,
      style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
    )
  }
}
