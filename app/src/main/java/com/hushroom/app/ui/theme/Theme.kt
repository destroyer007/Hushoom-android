package com.hushroom.app.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return object : Modifier.Node() {}
    }
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

@Composable
fun Modifier.noRippleClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = this.clickable(
    enabled = enabled,
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick
)

fun Modifier.glassyCard(
    cornerRadius: Dp = 18.dp,
    backgroundColor: Color = GlassSurfaceFill,
    borderColor: Color = GlassBorderStroke,
    borderWidth: Dp = 1.dp
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(backgroundColor)
    .border(borderWidth, borderColor, RoundedCornerShape(cornerRadius))

val HushroomLightColors = lightColorScheme(
    primary = HushroomLightPrimary,
    onPrimary = HushroomLightOnPrimary,
    primaryContainer = HushroomLightPrimaryContainer,
    onPrimaryContainer = HushroomLightOnPrimaryContainer,
    secondary = HushroomLightSecondary,
    onSecondary = HushroomLightOnSecondary,
    secondaryContainer = HushroomLightSecondaryContainer,
    onSecondaryContainer = HushroomLightOnSecondaryContainer,
    tertiary = HushroomLightTertiary,
    onTertiary = HushroomLightOnTertiary,
    tertiaryContainer = HushroomLightTertiaryContainer,
    onTertiaryContainer = HushroomLightOnTertiaryContainer,
    error = HushroomLightError,
    onError = HushroomLightOnError,
    errorContainer = HushroomLightErrorContainer,
    onErrorContainer = HushroomLightOnErrorContainer,
    background = HushroomLightBackground,
    onBackground = HushroomLightOnBackground,
    surface = HushroomLightSurface,
    onSurface = HushroomLightOnSurface,
    surfaceVariant = HushroomLightSurfaceVariant,
    onSurfaceVariant = HushroomLightOnSurfaceVariant,
    surfaceContainerLowest = HushroomLightSurfaceContainerLowest,
    surfaceContainerLow = HushroomLightSurfaceContainerLow,
    surfaceContainer = HushroomLightSurfaceContainer,
    surfaceContainerHigh = HushroomLightSurfaceContainerHigh,
    surfaceContainerHighest = HushroomLightSurfaceContainerHighest,
    outline = HushroomLightOutline,
    outlineVariant = HushroomLightOutlineVariant,
    inverseSurface = HushroomLightInverseSurface,
    inverseOnSurface = HushroomLightInverseOnSurface,
    inversePrimary = HushroomLightInversePrimary
)

val HushroomDarkColors = darkColorScheme(
    primary = HushroomDarkPrimary,
    onPrimary = HushroomDarkOnPrimary,
    primaryContainer = HushroomDarkPrimaryContainer,
    onPrimaryContainer = HushroomDarkOnPrimaryContainer,
    secondary = HushroomDarkSecondary,
    onSecondary = HushroomDarkOnSecondary,
    secondaryContainer = HushroomDarkSecondaryContainer,
    onSecondaryContainer = HushroomDarkOnSecondaryContainer,
    tertiary = HushroomDarkTertiary,
    onTertiary = HushroomDarkOnTertiary,
    tertiaryContainer = HushroomDarkTertiaryContainer,
    onTertiaryContainer = HushroomDarkOnTertiaryContainer,
    error = HushroomDarkError,
    onError = HushroomDarkOnError,
    errorContainer = HushroomDarkErrorContainer,
    onErrorContainer = HushroomDarkOnErrorContainer,
    background = HushroomDarkBackground,
    onBackground = HushroomDarkOnBackground,
    surface = HushroomDarkSurface,
    onSurface = HushroomDarkOnSurface,
    surfaceVariant = HushroomDarkSurfaceVariant,
    onSurfaceVariant = HushroomDarkOnSurfaceVariant,
    surfaceContainerLowest = HushroomDarkSurfaceContainerLowest,
    surfaceContainerLow = HushroomDarkSurfaceContainerLow,
    surfaceContainer = HushroomDarkSurfaceContainer,
    surfaceContainerHigh = HushroomDarkSurfaceContainerHigh,
    surfaceContainerHighest = HushroomDarkSurfaceContainerHighest,
    outline = HushroomDarkOutline,
    outlineVariant = HushroomDarkOutlineVariant,
    inverseSurface = HushroomDarkInverseSurface,
    inverseOnSurface = HushroomDarkInverseOnSurface,
    inversePrimary = HushroomDarkInversePrimary
)

val HushroomShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HushroomTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) HushroomDarkColors else HushroomLightColors,
        typography = HushroomTypography,
        shapes = HushroomShapes
    ) {
        CompositionLocalProvider(
            LocalIndication provides NoIndication,
            LocalRippleConfiguration provides null,
            content = content
        )
    }
}
