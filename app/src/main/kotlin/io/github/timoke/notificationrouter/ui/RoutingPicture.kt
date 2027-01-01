package io.github.timoke.notificationrouter.ui

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.timoke.notificationrouter.R

private const val WIDTH = 320f
private const val HEIGHT = 132f
private const val ICON_SCALE = 1.6f

/** The bell sits on the phone or on the speaker, wherever notification sounds play. The music stays on the speaker. */
@Composable
fun RoutingPicture(soundsOnPhone: Boolean, connected: Boolean, background: Color, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val screen = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    val bell by animateOffsetAsState(if (soundsOnPhone || !connected) BELL_ON_PHONE else BELL_ON_SPEAKER)
    val description = stringResource(if (soundsOnPhone) R.string.picture_phone else R.string.picture_normal)

    Canvas(
        modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).semantics { contentDescription = description }
    ) {
        scale(size.width / WIDTH, pivot = Offset.Zero) {
            box(ink, 42f, 8f, 62f, 116f, 13f)
            box(screen, 47f, 13f, 52f, 106f, 9f)
            drawCircle(ink, 2.5f, Offset(73f, 20f))
            speaker(if (connected) ink else ink.copy(alpha = 0.35f).over(background), screen, accent)
            if (connected) icon(NOTES, MUSIC_ON_SPEAKER, accent)
            icon(BELL, bell, accent)
        }
    }
}

private fun DrawScope.box(color: Color, x: Float, y: Float, width: Float, height: Float, radius: Float) =
    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(radius))

private fun DrawScope.icon(icon: Path, center: Offset, color: Color) =
    translate(center.x - 12f * ICON_SCALE, center.y - 12f * ICON_SCALE) {
        scale(ICON_SCALE, pivot = Offset.Zero) { drawPath(icon, color) }
    }

private fun DrawScope.speaker(body: Color, detail: Color, accent: Color) {
    drawPath(HANDLE, body, style = Stroke(5f))
    box(body, 186f, 42f, 112f, 74f, 14f)
    box(accent.copy(alpha = 0.35f), 193f, 54f, 98f, 55f, 8f)
    for (x in listOf(218f, 266f)) {
        drawCircle(detail, 17f, Offset(x, 82f), style = Stroke(3f))
        drawCircle(detail, 6f, Offset(x, 82f))
    }
}

private fun Color.over(background: Color) = Color(
    red = red * alpha + background.red * (1 - alpha),
    green = green * alpha + background.green * (1 - alpha),
    blue = blue * alpha + background.blue * (1 - alpha)
)

private val BELL_ON_PHONE = Offset(73f, 66f)
private val BELL_ON_SPEAKER = Offset(203f, 19f)
private val MUSIC_ON_SPEAKER = Offset(281f, 20f)
private val HANDLE = path("M222 42q20-16 40 0")

// Icons of 24 by 24, in the style of those in res/drawable.
private val NOTES = path("M8 6l11-3v12.5a3 2.5 0 1 1-2-2.35V8l-7 1.9v8.6a3 2.5 0 1 1-2-2.35Z")
private val BELL = path(
    "M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2Zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4a1.5 1.5 0 0 0-3 0v.68" +
        "C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2Z"
)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
