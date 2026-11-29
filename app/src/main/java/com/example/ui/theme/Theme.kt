package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class RecruitTapeExtendedColors(
    val hairline: Color = WarmStone,
    val hairlineStrong: Color = WarmStoneDark,
    val studioAccent: Color = StudioVermilion,
    val studioAccentContainer: Color = VermilionTint,
    val addedInk: Color = EditorialForest,
    val addedContainer: Color = EditorialForestTint,
    val modifiedInk: Color = AmberOchre,
    val modifiedContainer: Color = AmberOchreTint,
    val removedInk: Color = CrimsonInk,
    val removedContainer: Color = CrimsonInkTint,
    val speakerColors: List<Pair<Color, Color>> = listOf(
        CobaltProof to CobaltProofTint,
        WarmTerracotta to WarmTerracottaTint,
        EditorialForest to EditorialForestTint,
        DeepPlum to DeepPlumTint,
        TealSlate to TealSlateTint,
        AmberOchre to AmberOchreTint
    )
)

val LocalRecruitTapeColors = staticCompositionLocalOf { RecruitTapeExtendedColors() }

private val EditorialLightColorScheme = lightColorScheme(
    primary = CharcoalInk,
    onPrimary = CottonWhite,
    primaryContainer = SoftLinen,
    onPrimaryContainer = CharcoalInk,
    secondary = StudioVermilion,
    onSecondary = CottonWhite,
    secondaryContainer = VermilionTint,
    onSecondaryContainer = StudioVermilionDark,
    tertiary = EditorialForest,
    onTertiary = CottonWhite,
    tertiaryContainer = EditorialForestTint,
    onTertiaryContainer = EditorialForest,
    background = ArchivalPaper,
    onBackground = CharcoalInk,
    surface = CottonWhite,
    onSurface = CharcoalInk,
    surfaceVariant = SoftLinen,
    onSurfaceVariant = SlateGraphite,
    outline = WarmStoneDark,
    outlineVariant = WarmStone,
    error = CrimsonInk,
    onError = CottonWhite,
    errorContainer = CrimsonInkTint,
    onErrorContainer = CrimsonInk
)

private val EditorialShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RecruitTapeTheme(
    content: @Composable () -> Unit
) {
    val extendedColors = RecruitTapeExtendedColors()
    CompositionLocalProvider(LocalRecruitTapeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = EditorialLightColorScheme,
            typography = RecruitTapeTypography,
            shapes = EditorialShapes,
            content = content
        )
    }
}

object RecruitTapeTokens {
    val colors: RecruitTapeExtendedColors
        @Composable
        get() = LocalRecruitTapeColors.current
}
