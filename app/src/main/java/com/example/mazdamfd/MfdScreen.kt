package com.example.mazdamfd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Red = Color(0xFFE5141C)
internal val Line = Color(0xFFD8D8D8)
internal val Ink = Color.White

/** Loads assets/fonts/supermolot.ttf (or .otf). Falls back to the system sans font if the file is missing. */
@Composable
internal fun rememberMfdFont(): FontFamily {
    val ctx = LocalContext.current
    return remember {
        for (name in listOf("fonts/supermolot.ttf", "fonts/supermolot.otf")) {
            try {
                return@remember FontFamily(android.graphics.Typeface.createFromAsset(ctx.assets, name))
            } catch (_: Exception) {}
        }
        FontFamily.SansSerif
    }
}

@Composable
fun MfdScreen(
    state: MfdState,
    onDisp: () -> Unit,
    onReturn: () -> Unit,
    onMenu: () -> Unit,
    onCustomize: () -> Unit,
    onMode: () -> Unit,
) {
    val font = rememberMfdFont()
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Rows keep the size they have with MAX_GAUGES gauges; fewer gauges stack at the top, blank space below.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowHeight = (maxHeight - 3.dp * (MAX_GAUGES - 1)) / MAX_GAUGES
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val visible = Gauges.all.filter { it.label !in state.hidden }.take(MAX_GAUGES)
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("NO GAUGES SELECTED", color = Red, fontSize = 18.sp, fontFamily = font)
                    }
                }
                for (g in visible) {
                    GaugeRow(g, state.values[g.label], state.fahrenheit, font, Modifier.height(rowHeight))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MfdButton(if (state.demo) "DEMO ON" else "DEMO", onDisp)
            MfdButton("DISCONNECT", onReturn)
            MfdButton("CONNECT", onMenu)
            MfdButton("CUSTOMIZE", onCustomize)
            MfdButton(if (state.fahrenheit) "°F" else "°C", onMode)
            Text(
                state.status,
                color = Red,
                fontSize = 12.sp,
                fontFamily = font,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun MfdButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(Color(0xFF2A2A2A))
            .border(1.dp, Color(0xFF555555), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color(0xFFBBBBBB), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GaugeRow(g: GaugeDef, value: Float?, fahrenheit: Boolean, font: FontFamily, modifier: Modifier) {
    val isTemp = g.unit == "°C"
    val shown = value?.let { if (isTemp && fahrenheit) it * 9f / 5f + 32f else it }
    val unit = if (isTemp && fahrenheit) "°F" else g.unit
    val min = if (isTemp && fahrenheit) g.min * 9f / 5f + 32f else g.min
    val max = if (isTemp && fahrenheit) g.max * 9f / 5f + 32f else g.max
    val frac = shown?.let { ((it - min) / (max - min)).coerceIn(0f, 1f) } ?: 0f

    Row(modifier.fillMaxWidth()) {
        // label cell
        Cell(Modifier.weight(0.215f)) {
            Text(
                g.label,
                color = Ink,
                fontSize = 17.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontFamily = font,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Spacer(Modifier.width(3.dp))
        // icon cell
        Cell(Modifier.weight(0.085f)) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) { drawIcon(g.icon) }
        }
        Spacer(Modifier.width(3.dp))
        // bar cell
        Box(
            Modifier
                .weight(0.43f)
                .fillMaxHeight()
                .background(Color.Black)
                .border(2.dp, Line),
        ) {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                if (shown != null) {
                    drawRect(Red, size = Size(size.width * frac, size.height))
                }
            }
        }
        Spacer(Modifier.width(3.dp))
        // value cell
        Cell(Modifier.weight(0.27f)) {
            val text = buildAnnotatedString {
                withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(if (shown == null) "---" else "%.${g.decimals}f".format(shown))
                }
                withStyle(
                    SpanStyle(
                        fontSize = if (unit.length > 2) 11.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        baselineShift = if (unit.length > 2) BaselineShift.Superscript else BaselineShift.None,
                    ),
                ) { append(if (unit.length > 2) unit else " $unit") }
            }
            Text(
                text,
                color = Ink,
                fontFamily = font,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        }
    }
}

@Composable
private fun Cell(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .background(Color.Black)
            .border(2.dp, Line),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

/** Small white pictograms in the spirit of the MFD icons. */
private fun DrawScope.drawIcon(icon: GaugeIcon) {
    val w = size.width
    val h = size.height
    val s = Stroke(width = 2.5f, cap = StrokeCap.Round)
    when (icon) {
        GaugeIcon.VOLTAGE -> {
            // battery: body, two terminals, plus sign
            drawRect(Ink, Offset(w * 0.12f, h * 0.3f), Size(w * 0.76f, h * 0.55f), style = s)
            drawRect(Ink, Offset(w * 0.22f, h * 0.16f), Size(w * 0.14f, h * 0.14f))
            drawRect(Ink, Offset(w * 0.64f, h * 0.16f), Size(w * 0.14f, h * 0.14f))
            drawLine(Ink, Offset(w * 0.5f, h * 0.45f), Offset(w * 0.5f, h * 0.7f), 3f, StrokeCap.Round)
            drawLine(Ink, Offset(w * 0.38f, h * 0.575f), Offset(w * 0.62f, h * 0.575f), 3f, StrokeCap.Round)
        }
        GaugeIcon.SPEED -> {
            drawArc(Ink, 180f, 180f, false, Offset(w / 2 - h * 0.45f, h * 0.2f), Size(h * 0.9f, h * 0.9f), style = s)
            for (i in 0..4) {
                val a = Math.toRadians(180.0 + i * 45.0)
                val r1 = h * 0.45f
                val r2 = h * 0.33f
                val c = Offset(w / 2, h * 0.65f)
                drawLine(Ink, Offset(c.x + (r1 * Math.cos(a)).toFloat(), c.y + (r1 * Math.sin(a)).toFloat()),
                    Offset(c.x + (r2 * Math.cos(a)).toFloat(), c.y + (r2 * Math.sin(a)).toFloat()), 2.5f)
            }
            drawLine(Ink, Offset(w / 2, h * 0.65f), Offset(w / 2 + h * 0.28f, h * 0.38f), 3.5f, StrokeCap.Round)
        }
        GaugeIcon.RPM -> {
            drawArc(Ink, 150f, 240f, false, Offset(w / 2 - h * 0.42f, h * 0.08f), Size(h * 0.84f, h * 0.84f), style = s)
            drawLine(Ink, Offset(w / 2, h / 2), Offset(w / 2 + h * 0.25f, h * 0.25f), 3f, StrokeCap.Round)
        }
        GaugeIcon.OIL_TEMP, GaugeIcon.WATER_TEMP, GaugeIcon.INTAKE_TEMP -> {
            // thermometer
            drawLine(Ink, Offset(w * 0.25f, h * 0.1f), Offset(w * 0.25f, h * 0.65f), 4f, StrokeCap.Round)
            drawCircle(Ink, radius = h * 0.13f, center = Offset(w * 0.25f, h * 0.72f))
            // waves
            for (i in 0..1) {
                val y = h * (0.55f + 0.2f * i)
                drawLine(Ink, Offset(w * 0.45f, y), Offset(w * 0.9f, y), 2.5f, StrokeCap.Round)
            }
        }
        GaugeIcon.ACCEL -> {
            drawCircle(Ink, radius = h * 0.4f, center = Offset(w / 2, h / 2), style = s)
            drawLine(Ink, Offset(w / 2 - h * 0.35f, h / 2 + h * 0.2f), Offset(w / 2 + h * 0.35f, h / 2 - h * 0.2f), 4f, StrokeCap.Round)
        }
    }
}
