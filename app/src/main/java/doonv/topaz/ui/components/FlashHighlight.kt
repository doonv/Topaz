package doonv.topaz.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Flashes a rounded rectangle of [color] behind the content three times, then calls [onFinished].
 * Used to point at the item a notification was about.
 *
 * @param inset How far the rectangle extends past the content's bounds.
 */
fun Modifier.flashHighlight(
    color: Color,
    inset: Dp = 0.dp,
    cornerRadius: Dp = 0.dp,
    onFinished: () -> Unit = {},
): Modifier = this then FlashHighlightElement(color, inset, cornerRadius, onFinished)

private data class FlashHighlightElement(
    val color: Color,
    val inset: Dp,
    val cornerRadius: Dp,
    val onFinished: () -> Unit,
) : ModifierNodeElement<FlashHighlightNode>() {
    override fun create() = FlashHighlightNode(color, inset, cornerRadius, onFinished)

    override fun update(node: FlashHighlightNode) {
        node.color = color
        node.inset = inset
        node.cornerRadius = cornerRadius
        node.onFinished = onFinished
    }
}

private class FlashHighlightNode(
    var color: Color,
    var inset: Dp,
    var cornerRadius: Dp,
    var onFinished: () -> Unit,
) : Modifier.Node(), DrawModifierNode {
    private val alpha = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            repeat(3) {
                alpha.animateTo(0.25f, tween(250))
                alpha.animateTo(0f, tween(250))
            }
            onFinished()
        }
    }

    override fun ContentDrawScope.draw() {
        val insetPx = inset.toPx()
        drawRoundRect(
            color = color.copy(alpha = alpha.value),
            topLeft = Offset(-insetPx, -insetPx),
            size = Size(size.width + insetPx * 2, size.height + insetPx * 2),
            cornerRadius = CornerRadius(cornerRadius.toPx()),
        )
        drawContent()
    }
}
