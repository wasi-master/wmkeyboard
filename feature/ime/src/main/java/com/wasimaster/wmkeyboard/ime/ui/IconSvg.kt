package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath

/**
 * One of the app's own glyphs as an SVG document: the other way round from
 * `SvgDoc.toImageVector`, for a theme file that carries the icons drawn on the
 * keyboard. No colour is written, so the glyph takes the theme's on the phone
 * that reads it, as it does here.
 */
fun ImageVector.toSvg(): String = buildString {
    append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $viewportWidth $viewportHeight\">")
    for (node in root) appendNode(node)
    append("</svg>")
}

private fun StringBuilder.appendNode(node: VectorNode) {
    when (node) {
        is VectorGroup -> {
            append("<g transform=\"translate(${node.translationX + node.pivotX} ${node.translationY + node.pivotY})")
            append(" rotate(${node.rotation}) scale(${node.scaleX} ${node.scaleY})")
            append(" translate(${-node.pivotX} ${-node.pivotY})\">")
            for (child in node) appendNode(child)
            append("</g>")
        }
        is VectorPath -> appendPath(node)
    }
}

private fun StringBuilder.appendPath(path: VectorPath) {
    val filled = path.fill != null
    val stroked = path.stroke != null && path.strokeLineWidth > 0f
    if (!filled && !stroked) return
    append("<path d=\"${path.pathData.toSvgData()}\"")
    if (!filled) append(" fill=\"none\"")
    if (filled && path.fillAlpha < 1f) append(" fill-opacity=\"${path.fillAlpha}\"")
    if (path.pathFillType == PathFillType.EvenOdd) append(" fill-rule=\"evenodd\"")
    if (stroked) {
        val cap = when (path.strokeLineCap) {
            StrokeCap.Round -> "round"
            StrokeCap.Square -> "square"
            else -> "butt"
        }
        val join = when (path.strokeLineJoin) {
            StrokeJoin.Round -> "round"
            StrokeJoin.Bevel -> "bevel"
            else -> "miter"
        }
        append(" stroke=\"currentColor\" stroke-width=\"${path.strokeLineWidth}\"")
        append(" stroke-linecap=\"$cap\" stroke-linejoin=\"$join\" stroke-miterlimit=\"${path.strokeLineMiter}\"")
        if (path.strokeAlpha < 1f) append(" stroke-opacity=\"${path.strokeAlpha}\"")
    }
    append("/>")
}

/** The `d` attribute these nodes were, or could have been, read from. */
internal fun List<PathNode>.toSvgData(): String = joinToString(" ") { node ->
    when (node) {
        PathNode.Close -> "Z"
        is PathNode.MoveTo -> "M${node.x} ${node.y}"
        is PathNode.RelativeMoveTo -> "m${node.dx} ${node.dy}"
        is PathNode.LineTo -> "L${node.x} ${node.y}"
        is PathNode.RelativeLineTo -> "l${node.dx} ${node.dy}"
        is PathNode.HorizontalTo -> "H${node.x}"
        is PathNode.RelativeHorizontalTo -> "h${node.dx}"
        is PathNode.VerticalTo -> "V${node.y}"
        is PathNode.RelativeVerticalTo -> "v${node.dy}"
        is PathNode.CurveTo -> "C${node.x1} ${node.y1} ${node.x2} ${node.y2} ${node.x3} ${node.y3}"
        is PathNode.RelativeCurveTo -> "c${node.dx1} ${node.dy1} ${node.dx2} ${node.dy2} ${node.dx3} ${node.dy3}"
        is PathNode.ReflectiveCurveTo -> "S${node.x1} ${node.y1} ${node.x2} ${node.y2}"
        is PathNode.RelativeReflectiveCurveTo -> "s${node.dx1} ${node.dy1} ${node.dx2} ${node.dy2}"
        is PathNode.QuadTo -> "Q${node.x1} ${node.y1} ${node.x2} ${node.y2}"
        is PathNode.RelativeQuadTo -> "q${node.dx1} ${node.dy1} ${node.dx2} ${node.dy2}"
        is PathNode.ReflectiveQuadTo -> "T${node.x} ${node.y}"
        is PathNode.RelativeReflectiveQuadTo -> "t${node.dx} ${node.dy}"
        is PathNode.ArcTo -> arc(
            'A', node.horizontalEllipseRadius, node.verticalEllipseRadius, node.theta,
            node.isMoreThanHalf, node.isPositiveArc, node.arcStartX, node.arcStartY,
        )
        is PathNode.RelativeArcTo -> arc(
            'a', node.horizontalEllipseRadius, node.verticalEllipseRadius, node.theta,
            node.isMoreThanHalf, node.isPositiveArc, node.arcStartDx, node.arcStartDy,
        )
    }
}

private fun arc(
    letter: Char,
    rx: Float,
    ry: Float,
    theta: Float,
    large: Boolean,
    sweep: Boolean,
    x: Float,
    y: Float,
): String = "$letter$rx $ry $theta ${if (large) 1 else 0} ${if (sweep) 1 else 0} $x $y"
