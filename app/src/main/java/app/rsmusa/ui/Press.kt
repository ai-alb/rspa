package app.rsmusa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch

private const val FADE_MS = 250

/** The fill over a row or button while it is pressed; it fades away after, so a quick tap shows too. */
data class PressFill(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, color)
}

/** Rows and icons turn green, as in the reference videos. */
val GreenPress = PressFill(Color(0x4D65FFA0))

/** The words at the foot of a box turn grey. */
val GreyPress = PressFill(Color(0x26FFFFFF))

private class PressNode(
    private val source: InteractionSource,
    private val color: Color,
) : Modifier.Node(), DrawModifierNode {
    private val strength = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> launch { strength.snapTo(1f) }
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        // Fades also with the phone's animations off.
                        launch(FullMotion) { strength.animateTo(0f, tween(FADE_MS)) }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (strength.value > 0f) drawRect(color, alpha = strength.value)
    }
}
