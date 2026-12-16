package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class RappelColors(
    val bgDeep: Color,
    val bgBase: Color,
    val bgElevated: Color,
    val glassCardFill: Color,
    val glassCardHighlight: Color,
    val glassNavFill: Color,
    val glassSheetFill: Color,
    val glassPillFill: Color,
    val glassBorder: Color,
    val glassBorderSubtle: Color,
    val accentPrimary: Color,
    val accentPressed: Color,
    val accentMuted: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val alarmGlow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val overdueAmber: Color,
    val overdueContainer: Color,
    val dangerCoral: Color,
    val dangerContainer: Color
)

private val SharedHighlight = Color(0x16FFFFFF)
private val SharedBorder = Color(0x33FFFFFF)
private val SharedBorderSubtle = Color(0x1FFFFFFF)
private val SharedTextPrimary = Color(0xFFF6F9F6)
private val SharedOverdueAmber = Color(0xFFE7B67D)
private val SharedOverdueContainer = Color(0x24E7B67D)
private val SharedDangerCoral = Color(0xFFE68A7E)
private val SharedDangerContainer = Color(0x24E68A7E)

val ForestRappelColors = RappelColors(
    bgDeep = Color(0xFF07110C),
    bgBase = Color(0xFF0C1A13),
    bgElevated = Color(0xFF13251B),
    glassCardFill = Color(0xA8112018),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xD9101E16),
    glassSheetFill = Color(0xF00F1D15),
    glassPillFill = Color(0x1AFFFFFF),
    glassBorder = SharedBorder,
    glassBorderSubtle = SharedBorderSubtle,
    accentPrimary = Color(0xFFC2DCAD),
    accentPressed = Color(0xFFA7C791),
    accentMuted = Color(0xFF83A272),
    accentContainer = Color(0x2EC2DCAD),
    onAccent = Color(0xFF0A170F),
    alarmGlow = Color(0xFF215238),
    textPrimary = SharedTextPrimary,
    textSecondary = Color(0xFFA9B9AE),
    textMuted = Color(0xFF74877C),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val DeskPlannerRappelColors = RappelColors(
    bgDeep = Color(0xFF140E0A),
    bgBase = Color(0xFF1C140F),
    bgElevated = Color(0xFF291D16),
    glassCardFill = Color(0xAE211711),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC1E1510),
    glassSheetFill = Color(0xF21D140F),
    glassPillFill = Color(0x1CFFE8D6),
    glassBorder = Color(0x33FFE8D6),
    glassBorderSubtle = Color(0x1FFFE8D6),
    accentPrimary = Color(0xFFE8C59B),
    accentPressed = Color(0xFFD4AD7E),
    accentMuted = Color(0xFFA98762),
    accentContainer = Color(0x30E8C59B),
    onAccent = Color(0xFF1C120B),
    alarmGlow = Color(0xFF5C3D28),
    textPrimary = Color(0xFFFAF6F2),
    textSecondary = Color(0xFFC4B3A6),
    textMuted = Color(0xFF8C7B6E),
    overdueAmber = Color(0xFFF2B56B),
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val SketchbookRappelColors = RappelColors(
    bgDeep = Color(0xFF130E12),
    bgBase = Color(0xFF1B141A),
    bgElevated = Color(0xFF271D26),
    glassCardFill = Color(0xAE1F171E),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC1B141A),
    glassSheetFill = Color(0xF21A1319),
    glassPillFill = Color(0x1CFFDFEA),
    glassBorder = Color(0x33FFDFEA),
    glassBorderSubtle = Color(0x1FFFDFEA),
    accentPrimary = Color(0xFFF0C2B5),
    accentPressed = Color(0xFFD9A698),
    accentMuted = Color(0xFFB08479),
    accentContainer = Color(0x30F0C2B5),
    onAccent = Color(0xFF1F1013),
    alarmGlow = Color(0xFF5C3342),
    textPrimary = Color(0xFFFAF5F7),
    textSecondary = Color(0xFFC4B0B9),
    textMuted = Color(0xFF8C7781),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val SlateLatteRappelColors = RappelColors(
    bgDeep = Color(0xFF0B1015),
    bgBase = Color(0xFF111820),
    bgElevated = Color(0xFF19242E),
    glassCardFill = Color(0xAD141D26),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC121B24),
    glassSheetFill = Color(0xF2111921),
    glassPillFill = Color(0x1AE0F0FF),
    glassBorder = Color(0x33E0F0FF),
    glassBorderSubtle = Color(0x1FE0F0FF),
    accentPrimary = Color(0xFFB8D4E8),
    accentPressed = Color(0xFF9ABBD4),
    accentMuted = Color(0xFF7794AA),
    accentContainer = Color(0x2EB8D4E8),
    onAccent = Color(0xFF0B151E),
    alarmGlow = Color(0xFF29445C),
    textPrimary = Color(0xFFF5F8FB),
    textSecondary = Color(0xFFAAB8C4),
    textMuted = Color(0xFF758491),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val GoldEspressoRappelColors = RappelColors(
    bgDeep = Color(0xFF140E07),
    bgBase = Color(0xFF1C140A),
    bgElevated = Color(0xFF2A1E10),
    glassCardFill = Color(0xB022180C),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC1D140A),
    glassSheetFill = Color(0xF21C130A),
    glassPillFill = Color(0x1CFFEDCC),
    glassBorder = Color(0x33FFEDCC),
    glassBorderSubtle = Color(0x1FFFEDCC),
    accentPrimary = Color(0xFFF0CB7B),
    accentPressed = Color(0xFFD9B15E),
    accentMuted = Color(0xFFB38E48),
    accentContainer = Color(0x30F0CB7B),
    onAccent = Color(0xFF1F1405),
    alarmGlow = Color(0xFF634617),
    textPrimary = Color(0xFFFCF8F0),
    textSecondary = Color(0xFFC7B89E),
    textMuted = Color(0xFF8F8068),
    overdueAmber = Color(0xFFF5A962),
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val PebblesSeaRappelColors = RappelColors(
    bgDeep = Color(0xFF061217),
    bgBase = Color(0xFF0A1B22),
    bgElevated = Color(0xFF112832),
    glassCardFill = Color(0xAD0D2129),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC0B1C24),
    glassSheetFill = Color(0xF20A1B22),
    glassPillFill = Color(0x1AD6FAFF),
    glassBorder = Color(0x33D6FAFF),
    glassBorderSubtle = Color(0x1FD6FAFF),
    accentPrimary = Color(0xFF8BE0E6),
    accentPressed = Color(0xFF6EC7CE),
    accentMuted = Color(0xFF539EA4),
    accentContainer = Color(0x2E8BE0E6),
    onAccent = Color(0xFF05181C),
    alarmGlow = Color(0xFF185566),
    textPrimary = Color(0xFFF4FAFB),
    textSecondary = Color(0xFFA5BFC4),
    textMuted = Color(0xFF708B91),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val ZenStonesRappelColors = RappelColors(
    bgDeep = Color(0xFF0B101A),
    bgBase = Color(0xFF111826),
    bgElevated = Color(0xFF192438),
    glassCardFill = Color(0xAD141D2E),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC111929),
    glassSheetFill = Color(0xF2101726),
    glassPillFill = Color(0x1CE3ECFF),
    glassBorder = Color(0x33E3ECFF),
    glassBorderSubtle = Color(0x1FE3ECFF),
    accentPrimary = Color(0xFFB5CCF5),
    accentPressed = Color(0xFF97B2E3),
    accentMuted = Color(0xFF738AB5),
    accentContainer = Color(0x2FB5CCF5),
    onAccent = Color(0xFF0A1224),
    alarmGlow = Color(0xFF2F3E6E),
    textPrimary = Color(0xFFF5F7FC),
    textSecondary = Color(0xFFABB5C9),
    textMuted = Color(0xFF758096),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val WhiteBeachRappelColors = RappelColors(
    bgDeep = Color(0xFF071316),
    bgBase = Color(0xFF0C1D21),
    bgElevated = Color(0xFF132B30),
    glassCardFill = Color(0xB20E2226),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC0C1D21),
    glassSheetFill = Color(0xF20B1B1F),
    glassPillFill = Color(0x1CE0FFFC),
    glassBorder = Color(0x33E0FFFC),
    glassBorderSubtle = Color(0x1FE0FFFC),
    accentPrimary = Color(0xFF99EAE2),
    accentPressed = Color(0xFF79D4CB),
    accentMuted = Color(0xFF5CA8A0),
    accentContainer = Color(0x2E99EAE2),
    onAccent = Color(0xFF061A18),
    alarmGlow = Color(0xFF1C5757),
    textPrimary = Color(0xFFF5FBFA),
    textSecondary = Color(0xFFA7C2BF),
    textMuted = Color(0xFF728D8A),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val SoftBlueRoomRappelColors = RappelColors(
    bgDeep = Color(0xFF09101C),
    bgBase = Color(0xFF0F1A2C),
    bgElevated = Color(0xFF172740),
    glassCardFill = Color(0xAE121F33),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC101B2E),
    glassSheetFill = Color(0xF20E192A),
    glassPillFill = Color(0x1CE0EEFF),
    glassBorder = Color(0x33E0EEFF),
    glassBorderSubtle = Color(0x1FE0EEFF),
    accentPrimary = Color(0xFF9EC7FA),
    accentPressed = Color(0xFF7EAEE8),
    accentMuted = Color(0xFF6087B8),
    accentContainer = Color(0x309EC7FA),
    onAccent = Color(0xFF081426),
    alarmGlow = Color(0xFF26497A),
    textPrimary = Color(0xFFF5F8FC),
    textSecondary = Color(0xFFA9B9CF),
    textMuted = Color(0xFF73839B),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val FreshGreenRappelColors = RappelColors(
    bgDeep = Color(0xFF09120A),
    bgBase = Color(0xFF0F1D11),
    bgElevated = Color(0xFF172C1A),
    glassCardFill = Color(0xAE122214),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDC101E12),
    glassSheetFill = Color(0xF20F1C11),
    glassPillFill = Color(0x1AE6FFDE),
    glassBorder = Color(0x33E6FFDE),
    glassBorderSubtle = Color(0x1FE6FFDE),
    accentPrimary = Color(0xFFB8E69E),
    accentPressed = Color(0xFF9AD07D),
    accentMuted = Color(0xFF74A35C),
    accentContainer = Color(0x30B8E69E),
    onAccent = Color(0xFF091A06),
    alarmGlow = Color(0xFF2B5926),
    textPrimary = Color(0xFFF6FAF4),
    textSecondary = Color(0xFFACC2A7),
    textMuted = Color(0xFF778D73),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val TurquoiseLagoonRappelColors = RappelColors(
    bgDeep = Color(0xFF04141A),
    bgBase = Color(0xFF081F28),
    bgElevated = Color(0xFF0F2D3A),
    glassCardFill = Color(0xBA09222B),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDF071C24),
    glassSheetFill = Color(0xF3061A21),
    glassPillFill = Color(0x1CD4FAFF),
    glassBorder = Color(0x36D4FAFF),
    glassBorderSubtle = Color(0x1FD4FAFF),
    accentPrimary = Color(0xFF7BE8F7),
    accentPressed = Color(0xFF5AD2E4),
    accentMuted = Color(0xFF439EAE),
    accentContainer = Color(0x307BE8F7),
    onAccent = Color(0xFF03191F),
    alarmGlow = Color(0xFF145C6B),
    textPrimary = Color(0xFFF3FCFE),
    textSecondary = Color(0xFFA6C9D1),
    textMuted = Color(0xFF6F939C),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val GoldenCrosswalkRappelColors = RappelColors(
    bgDeep = Color(0xFF14110E),
    bgBase = Color(0xFF1E1914),
    bgElevated = Color(0xFF2B241D),
    glassCardFill = Color(0xB81E1914),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xDF1B1612),
    glassSheetFill = Color(0xF31A1511),
    glassPillFill = Color(0x1CFFEAD6),
    glassBorder = Color(0x33FFEAD6),
    glassBorderSubtle = Color(0x1FFFEAD6),
    accentPrimary = Color(0xFFFFB26B),
    accentPressed = Color(0xFFE8984E),
    accentMuted = Color(0xFFB87940),
    accentContainer = Color(0x30FFB26B),
    onAccent = Color(0xFF231304),
    alarmGlow = Color(0xFF693E19),
    textPrimary = Color(0xFFFCF8F3),
    textSecondary = Color(0xFFCBBBA9),
    textMuted = Color(0xFF948372),
    overdueAmber = Color(0xFFFFC178),
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

private val AzureSandRappelColors = RappelColors(
    bgDeep = Color(0xFF05151E),
    bgBase = Color(0xFF09212E),
    bgElevated = Color(0xFF103042),
    glassCardFill = Color(0xBD081F2C),
    glassCardHighlight = SharedHighlight,
    glassNavFill = Color(0xE0071B26),
    glassSheetFill = Color(0xF3061923),
    glassPillFill = Color(0x1FD9F7FF),
    glassBorder = Color(0x38D9F7FF),
    glassBorderSubtle = Color(0x22D9F7FF),
    accentPrimary = Color(0xFF7ADBF5),
    accentPressed = Color(0xFF5BC5E3),
    accentMuted = Color(0xFF4296AF),
    accentContainer = Color(0x307ADBF5),
    onAccent = Color(0xFF031922),
    alarmGlow = Color(0xFF145670),
    textPrimary = Color(0xFFF4FBFE),
    textSecondary = Color(0xFFADD0DC),
    textMuted = Color(0xFF759AA8),
    overdueAmber = SharedOverdueAmber,
    overdueContainer = SharedOverdueContainer,
    dangerCoral = SharedDangerCoral,
    dangerContainer = SharedDangerContainer
)

fun paletteForBackgroundId(backgroundId: String): RappelColors = when (backgroundId) {
    "AZURE_SAND" -> AzureSandRappelColors
    "TURQUOISE_LAGOON" -> TurquoiseLagoonRappelColors
    "GOLDEN_CROSSWALK" -> GoldenCrosswalkRappelColors
    "DESK_PLANNER" -> DeskPlannerRappelColors
    "SKETCHBOOK" -> SketchbookRappelColors
    "SLATE_LATTE" -> SlateLatteRappelColors
    "GOLD_ESPRESSO" -> GoldEspressoRappelColors
    "PEBBLES_SEA" -> PebblesSeaRappelColors
    "ZEN_STONES" -> ZenStonesRappelColors
    "WHITE_BEACH" -> WhiteBeachRappelColors
    "SOFT_BLUE_ROOM" -> SoftBlueRoomRappelColors
    "FRESH_GREEN" -> FreshGreenRappelColors
    else -> ForestRappelColors
}
