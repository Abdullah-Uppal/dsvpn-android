package com.dsvpn.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.graphics.shapes.Cubic

fun List<Cubic>.toPath(size: Size, topLeft: Offset = Offset.Zero): Path {
    fun x(value: Float) = topLeft.x + value * size.width
    fun y(value: Float) = topLeft.y + value * size.height
    val path = Path()
    forEachIndexed { index, c ->
        if (index == 0) path.moveTo(x(c.anchor0X), y(c.anchor0Y))
        path.cubicTo(
            x(c.control0X), y(c.control0Y),
            x(c.control1X), y(c.control1Y),
            x(c.anchor1X), y(c.anchor1Y)
        )
    }
    path.close()
    return path
}
