package com.gabryelski.wraptrap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.gabryelski.wraptrap.Frame
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.gabryelski.wraptrap.engine.GameEngine
import com.gabryelski.wraptrap.engine.ItemCategory
import com.gabryelski.wraptrap.engine.ItemType
import com.gabryelski.wraptrap.engine.ItemView
import com.gabryelski.wraptrap.engine.Pos
import kotlin.math.max
import kotlin.math.min

private val BrickColors = listOf(Color(0xFF8F4636), Color(0xFF78382C), Color(0xFF9C503C))
private val Mortar = Color(0xFF2B1A16)
private val BrickHighlight = Color(0x1FFFB491)

@Composable
fun BoardCanvas(
    frame: Frame,
    wrapEdges: Boolean,
    multiplayer: Boolean,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    Box(modifier.size(width, height)) {
        Canvas(Modifier.size(width, height)) {
            drawBoard(frame, wrapEdges, multiplayer, measurer)
        }
        overlay()
    }
}

fun DrawScope.drawBoard(frame: Frame, wrapEdges: Boolean, multiplayer: Boolean, measurer: TextMeasurer) {
    val cell = min(size.width / frame.gridWidth, size.height / frame.gridHeight)
    drawRect(WrapColors.Board)

    if (wrapEdges) drawDotBorder(frame, cell) else drawBrickBorder(frame, cell)
    drawItems(frame, cell, measurer)
    fun fogged(i: Int) = frame.effects.getOrNull(i)?.any { it.type == ItemType.FOG } == true
    drawSnake(frame.player1, WrapColors.Green, cell, frame.alive[0], fogged(0))
    drawSnake(frame.player2, WrapColors.Red, cell, frame.alive[1], fogged(1))
    if (frame.player3.isNotEmpty()) drawSnake(frame.player3, WrapColors.Blue, cell, frame.alive[2], fogged(2))
    if (frame.player4.isNotEmpty()) drawSnake(frame.player4, WrapColors.Pink, cell, frame.alive[3], fogged(3))
    drawCrashes(frame, multiplayer, cell, measurer)
}

private fun DrawScope.drawDotBorder(frame: Frame, cell: Float) {
    val dot = cell * 0.2f
    val off = (cell - dot) / 2
    for (x in 0 until frame.gridWidth) {
        drawRect(WrapColors.Dot, Offset(x * cell + off, off), Size(dot, dot))
        drawRect(WrapColors.Dot, Offset(x * cell + off, (frame.gridHeight - 1) * cell + off), Size(dot, dot))
    }
    for (y in 1 until frame.gridHeight - 1) {
        drawRect(WrapColors.Dot, Offset(off, y * cell + off), Size(dot, dot))
        drawRect(WrapColors.Dot, Offset((frame.gridWidth - 1) * cell + off, y * cell + off), Size(dot, dot))
    }
}

private fun DrawScope.drawSnake(body: List<Pos>, color: Color, cell: Float, alive: Boolean = true, fogged: Boolean = false) {
    val fade = if (alive) 1f else 0.4f
    val inset = max(1f, cell * 0.05f)
    val full = cell - inset * 2
    // The last few segments shrink toward the tip, down to 40% of the full width.
    val taper = minOf(body.size - 1, 8).coerceAtLeast(1)
    val taperStart = body.size - 1 - taper
    for (i in body.indices.reversed()) { // head last so it is drawn on top
        val seg = body[i]
        val t = if (i <= taperStart) 0f else (i - taperStart).toFloat() / taper // 0 = full, 1 = tip
        val sz = if (body.size < 2) full else full * (1f - 0.6f * t)
        val off = (cell - sz) / 2
        drawRoundRect(
            color = color.copy(alpha = (if (i == 0) 1f else 0.8f) * fade * (if (fogged && i >= 4) 0.07f else 1f)),
            topLeft = Offset(seg.x * cell + off, seg.y * cell + off),
            size = Size(sz, sz),
            cornerRadius = CornerRadius(sz * 0.25f),
        )
    }
    drawHeadEyes(body, cell, fade)
}

/** Two big white eyes with pupils looking ahead on the front of the head so the heading is obvious. */
private fun DrawScope.drawHeadEyes(body: List<Pos>, cell: Float, fade: Float) {
    if (body.size < 2) return
    fun step(a: Int, b: Int): Int = if (a == b) 0 else if (kotlin.math.abs(a - b) > 1) (if (a < b) -1 else 1) else (a - b) // wrap-around: the head came through the opposite edge
    val dx = step(body[0].x, body[1].x).coerceIn(-1, 1)
    val dy = step(body[0].y, body[1].y).coerceIn(-1, 1)
    if (dx == 0 && dy == 0) return
    val cx = body[0].x * cell + cell / 2
    val cy = body[0].y * cell + cell / 2
    val fwd = cell * 0.1f    // how far the eyes sit toward the front
    val side = cell * 0.22f  // half the gap between the eyes
    val r = max(2f, cell * 0.2f)
    val white = Color.White.copy(alpha = fade)
    val pupil = Color(0xFF0B0F14).copy(alpha = fade)
    for (sgn in intArrayOf(-1, 1)) {
        // perpendicular to the heading is (-dy, dx)
        val ex = cx + dx * fwd + -dy * sgn * side
        val ey = cy + dy * fwd + dx * sgn * side
        drawCircle(white, r, Offset(ex, ey))
        drawCircle(pupil, r * 0.5f, Offset(ex + dx * r * 0.4f, ey + dy * r * 0.4f)) // pupils look ahead
    }
}

private fun DrawScope.drawBrickBorder(frame: Frame, cell: Float) {
    val w = frame.gridWidth * cell
    val h = frame.gridHeight * cell
    val thickness = GameEngine.BORDER_THICKNESS
    val wall = thickness * cell
    val mortar = cell * 0.1f
    val brickLen = cell * 2

    drawRect(Mortar, Offset(0f, 0f), Size(w, wall))
    drawRect(Mortar, Offset(0f, h - wall), Size(w, wall))
    drawRect(Mortar, Offset(0f, wall), Size(wall, h - wall * 2))
    drawRect(Mortar, Offset(w - wall, wall), Size(wall, h - wall * 2))

    for (course in 0 until thickness) {
        val offset = if (course % 2 == 0) -cell else 0f
        val topY = course * cell
        val bottomY = h - wall + course * cell
        var index = 0
        var x = offset
        while (x < w) {
            val color = BrickColors[(index + course) % BrickColors.size]
            brick(x, topY, brickLen, cell, 0f, 0f, w, wall, color, mortar)
            brick(x, bottomY, brickLen, cell, 0f, h - wall, w, h, color, mortar)
            index++
            x += brickLen
        }
    }

    val sideTop = wall
    val sideBottom = h - wall
    for (course in 0 until thickness) {
        val offset = if (course % 2 == 0) -cell else 0f
        val leftX = course * cell
        val rightX = w - wall + course * cell
        var index = 0
        var y = sideTop + offset
        while (y < sideBottom) {
            val color = BrickColors[(index + course + 1) % BrickColors.size]
            brick(leftX, y, cell, brickLen, 0f, sideTop, wall, sideBottom, color, mortar)
            brick(rightX, y, cell, brickLen, w - wall, sideTop, w, sideBottom, color, mortar)
            index++
            y += brickLen
        }
    }
}

private fun DrawScope.brick(
    x: Float, y: Float, width: Float, height: Float,
    minX: Float, minY: Float, maxX: Float, maxY: Float,
    color: Color, mortar: Float,
) {
    val left = max(x, minX)
    val top = max(y, minY)
    val right = min(x + width - mortar, maxX)
    val bottom = min(y + height - mortar, maxY)
    if (right <= left || bottom <= top) return
    drawRect(color, Offset(left, top), Size(right - left, bottom - top))
    drawRect(
        BrickHighlight,
        Offset(left + mortar, top + mortar),
        Size(max(0f, right - left - mortar * 2), mortar),
    )
}

private fun DrawScope.drawCrashes(frame: Frame, multiplayer: Boolean, cell: Float, measurer: TextMeasurer) {
    for (crash in frame.crashes) {
        val label = when (crash.player) {
            1 -> if (multiplayer) "P1 CRASH" else "HUMAN CRASH"
            2 -> if (multiplayer) "P2 CRASH" else "AI CRASH"
            3 -> "P3 CRASH"
            else -> "P4 CRASH"
        }
        val color = when (crash.player) {
            1 -> WrapColors.Green
            2 -> WrapColors.Red
            3 -> WrapColors.Blue
            else -> WrapColors.Pink
        }
        val cx = crash.pos.x * cell + cell / 2
        val cy = crash.pos.y * cell + cell / 2
        val r = cell * 0.45f

        // White-outlined coloured X.
        for ((stroke, c) in listOf(cell * 0.35f to Color.White, cell * 0.15f to color)) {
            drawLine(c, Offset(cx - r, cy - r), Offset(cx + r, cy + r), stroke, StrokeCap.Round)
            drawLine(c, Offset(cx - r, cy + r), Offset(cx + r, cy - r), stroke, StrokeCap.Round)
        }

        val layout = measurer.measure(
            label,
            TextStyle(
                color = color,
                fontSize = (cell * 0.7f).toSp(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
        )
        val lx = (cx + cell * 0.7f).coerceIn(4f, max(4f, size.width - layout.size.width - 4f))
        val ly = (cy - cell * 0.7f - layout.size.height).coerceIn(4f, max(4f, size.height - layout.size.height - 4f))
        drawRect(Color.Black, Offset(lx - 4, ly - 2), Size(layout.size.width + 8f, layout.size.height + 4f))
        drawText(layout, topLeft = Offset(lx, ly))
    }
}

fun itemColor(type: ItemType): Color = when {
    type == ItemType.ROCK -> Color(0xFFB0BEC5)
    type.category == ItemCategory.BONUS -> Color(0xFFFFD54F)
    type.category == ItemCategory.PENALTY -> Color(0xFFCE93D8)
    type.category == ItemCategory.HAZARD -> Color(0xFFFF7043)
    else -> Color(0xFF4DD0E1)
}

private fun DrawScope.drawItems(frame: Frame, cell: Float, measurer: TextMeasurer) {
    val pulse = if (frame.frameCount % 6 < 3) 0.38f else 0.2f
    for (item in frame.items) {
        for (z in item.zone) drawRect(Color(0xFFFF5722).copy(alpha = pulse), Offset(z.x * cell, z.y * cell), Size(cell, cell))
    }
    for (item in frame.items) drawItem(item, cell, measurer)
}

private fun DrawScope.drawItem(item: ItemView, cell: Float, measurer: TextMeasurer) {
    val type = item.type
    val color = itemColor(type)
    // Area hazards are "pending" for their whole countdown, so only fade ordinary items that haven't appeared yet.
    val faded = item.pending && !type.isArea
    val alpha = if (faded) 0.3f else 1f
    val raised = type != ItemType.SPIKES || item.armed
    val x = item.pos.x * cell
    val y = item.pos.y * cell
    val c = Offset(x + cell / 2, y + cell / 2)
    val r = cell * 0.42f
    val fill = color.copy(alpha = (if (raised) 0.32f else 0.1f) * (if (faded) 0.6f else 1f))
    val line = color.copy(alpha = alpha * (if (raised) 1f else 0.5f))
    val stroke = Stroke(width = max(2f, cell * 0.09f))

    when {
        type == ItemType.ROCK -> {
            drawRoundRect(color.copy(alpha = alpha * 0.85f), Offset(x + cell * 0.08f, y + cell * 0.08f), Size(cell * 0.84f, cell * 0.84f), CornerRadius(cell * 0.2f))
            return
        }
        type == ItemType.PORTAL -> {
            drawCircle(fill, r, c)
            drawCircle(line, r, c, style = stroke)
            drawCircle(line, r * 0.5f, c, style = stroke)
            return
        }
        type.category == ItemCategory.PENALTY -> {
            val path = Path().apply {
                moveTo(c.x, c.y - r * 1.1f); lineTo(c.x + r * 1.1f, c.y)
                lineTo(c.x, c.y + r * 1.1f); lineTo(c.x - r * 1.1f, c.y); close()
            }
            drawPath(path, fill)
            drawPath(path, line, style = stroke)
        }
        type.category == ItemCategory.HAZARD -> {
            val path = Path().apply {
                moveTo(c.x, c.y - r * 1.05f); lineTo(c.x + r * 1.05f, c.y + r * 0.9f)
                lineTo(c.x - r * 1.05f, c.y + r * 0.9f); close()
            }
            drawPath(path, fill)
            drawPath(path, line, style = stroke)
        }
        else -> {
            drawCircle(fill, r, c)
            drawCircle(line, r, c, style = stroke)
        }
    }
    val text = if (type == ItemType.BOMB && item.countdown > 0) item.countdown.toString() else type.glyph
    val layout = measurer.measure(
        text,
        TextStyle(color = line, fontSize = (cell * 0.6f).toSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
    )
    val ty = if (type.category == ItemCategory.HAZARD) cell * 0.08f else 0f
    drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f + ty))
}
