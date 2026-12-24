package de.zeitplaner.desktop.ui

import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/** Draws the application icon in memory (window icon and tray icon), no external assets needed. */
fun appIconImage(size: Int): BufferedImage {
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    val s = size.toFloat()
    val arc = s * 0.24f
    g.paint = GradientPaint(0f, 0f, Color(0x00, 0x8C, 0x7A), s, s, Color(0x00, 0x4D, 0x43))
    g.fill(RoundRectangle2D.Float(s * 0.04f, s * 0.04f, s * 0.92f, s * 0.92f, arc, arc))

    // White clock face with check mark
    g.color = Color.WHITE
    val pad = s * 0.17f
    g.fillOval(pad.toInt(), pad.toInt(), (s - 2 * pad).toInt(), (s - 2 * pad).toInt())

    val muted = Color(0x00, 0x69, 0x5C)
    g.color = muted
    val stroke = BasicStroke(s * 0.085f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    g.stroke = stroke

    // Check mark inside clock
    val check = Path2D.Float()
    check.moveTo(s * 0.36f, s * 0.52f)
    check.lineTo(s * 0.47f, s * 0.63f)
    check.lineTo(s * 0.65f, s * 0.41f)
    g.draw(check)

    g.dispose()
    return image
}
