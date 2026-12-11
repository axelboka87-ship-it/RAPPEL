package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.RappelViewModel
import com.example.ui.theme.rappelColors

enum class TutorialTargetKey {
    HEADER_CLOCK,
    ADD_BUTTON,
    FIRST_CHECKMARK,
    TAB_ALL,
    SETTINGS_BUTTON
}

private data class TutorialStepContent(
    val stepNumber: Int,
    val badge: String,
    val title: String,
    val description: String,
    val targetKey: TutorialTargetKey,
    val showAppIcon: Boolean = false,
    val showCheckmarkPreview: Boolean = false,
    val allowNameEntry: Boolean = false
)

private val TUTORIAL_STEPS = listOf(
    TutorialStepContent(
        stepNumber = 1,
        badge = "ÉTAPE 1 / ${RappelViewModel.TUTORIAL_TOTAL_STEPS}",
        title = "Comment souhaitez-vous qu'on vous appelle ?",
        description = "Votre assistant personnel 100 % hors ligne, synchronisé à l'heure de votre téléphone.",
        targetKey = TutorialTargetKey.HEADER_CLOCK,
        showAppIcon = true,
        allowNameEntry = true
    ),
    TutorialStepContent(
        stepNumber = 2,
        badge = "ÉTAPE 2 / ${RappelViewModel.TUTORIAL_TOTAL_STEPS}",
        title = "Créer un rappel en un geste",
        description = "Touchez le bouton + pour ajouter une tâche ponctuelle ou répétitive, et classez-la dans Personnel, Travail, Études, Santé ou Maison.",
        targetKey = TutorialTargetKey.ADD_BUTTON
    ),
    TutorialStepContent(
        stepNumber = 3,
        badge = "ÉTAPE 3 / ${RappelViewModel.TUTORIAL_TOTAL_STEPS}",
        title = "Valider avec la petite encoche",
        description = "Appuyez sur la petite encoche à gauche d'une tâche pour la valider. Une fois accomplie, vous pourrez la reconduire à une autre date ou la supprimer.",
        targetKey = TutorialTargetKey.FIRST_CHECKMARK,
        showCheckmarkPreview = true
    ),
    TutorialStepContent(
        stepNumber = 4,
        badge = "ÉTAPE 4 / ${RappelViewModel.TUTORIAL_TOTAL_STEPS}",
        title = "Tout retrouver et filtrer",
        description = "L'onglet Toutes regroupe vos tâches À faire, En retard et Faites, avec filtres par catégorie et recherche instantanée.",
        targetKey = TutorialTargetKey.TAB_ALL
    ),
    TutorialStepContent(
        stepNumber = 5,
        badge = "ÉTAPE 5 / ${RappelViewModel.TUTORIAL_TOTAL_STEPS}",
        title = "Personnaliser, partager & alerter",
        description = "Ouvrez Paramètres pour changer de fond d'écran, choisir votre sonnerie d'alarme répétitive, modifier votre pseudo ou partager l'application.",
        targetKey = TutorialTargetKey.SETTINGS_BUTTON
    )
)

@Composable
fun OnboardingTutorialOverlay(
    currentStep: Int,
    initialUserName: String,
    targetRects: Map<TutorialTargetKey, Rect>,
    onSaveUserName: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSkip: () -> Unit
) {
    val stepData = TUTORIAL_STEPS.getOrElse(currentStep - 1) { TUTORIAL_STEPS.first() }
    val targetRect = targetRects[stepData.targetKey]
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val paddingPx = with(density) { 10.dp.toPx() }
    val cornerPx = with(density) { 20.dp.toPx() }

    var draftName by remember { mutableStateOf(initialUserName) }

    val pulseTransition = rememberInfiniteTransition(label = "tutorial_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_ring"
    )

    val colors = rappelColors
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("tutorial_overlay")
    ) {
        val screenHeightPx = with(density) { maxHeight.toPx() }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = colors.bgDeep.copy(alpha = 0.80f))

            if (targetRect != null && !targetRect.isEmpty) {
                val left = (targetRect.left - paddingPx).coerceAtLeast(0f)
                val top = (targetRect.top - paddingPx).coerceAtLeast(0f)
                val right = (targetRect.right + paddingPx).coerceAtMost(size.width)
                val bottom = (targetRect.bottom + paddingPx).coerceAtMost(size.height)
                val rectSize = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f))

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = rectSize,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear
                )

                val haloGrow = pulseScale * 8f
                drawRoundRect(
                    color = colors.accentPrimary.copy(alpha = 0.85f - pulseScale * 0.45f),
                    topLeft = Offset(left - haloGrow, top - haloGrow),
                    size = Size(rectSize.width + haloGrow * 2, rectSize.height + haloGrow * 2),
                    cornerRadius = CornerRadius(cornerPx + haloGrow, cornerPx + haloGrow),
                    style = Stroke(width = with(density) { 2.5.dp.toPx() })
                )
            }
        }

        val placeAtTop = targetRect != null && targetRect.center.y > screenHeightPx * 0.56f
        val placeAtBottom = targetRect != null && targetRect.center.y < screenHeightPx * 0.42f && !stepData.allowNameEntry
        val alignment = when {
            placeAtTop -> Alignment.TopCenter
            placeAtBottom -> Alignment.BottomCenter
            else -> Alignment.Center
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            contentAlignment = alignment
        ) {
            AnimatedContent(
                targetState = stepData,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "tutorial_card_step"
            ) { step ->
                val dynamicTitle = if (step.allowNameEntry && draftName.trim().isNotEmpty()) {
                    "BIENVENUE ${draftName.trim().uppercase()}"
                } else {
                    step.title
                }

                FrostedGlassSurface(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    fillColor = colors.bgElevated.copy(alpha = 0.95f),
                    borderColor = colors.accentPrimary.copy(alpha = 0.6f),
                    borderWidth = 1.2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accentContainer)
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = step.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    ),
                                    color = colors.accentPrimary
                                )
                            }

                            TextButton(
                                onClick = {
                                    if (draftName.trim().isNotEmpty()) {
                                        onSaveUserName(draftName)
                                    }
                                    onSkip()
                                },
                                modifier = Modifier.testTag("tutorial_skip_button")
                            ) {
                                Text(
                                    text = if (step.stepNumber == 1) "Passer cette étape" else "Passer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repeat(RappelViewModel.TUTORIAL_TOTAL_STEPS) { idx ->
                                val active = idx < step.stepNumber
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(if (active) colors.accentPrimary else colors.glassPillFill)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (step.showAppIcon) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_user_art),
                                    contentDescription = "Icône Rappel",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                                )
                            } else if (step.showCheckmarkPreview) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentContainer)
                                        .border(1.6.dp, colors.accentPrimary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Text(
                                text = dynamicTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                        }

                        Text(
                            text = step.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary
                        )

                        if (step.allowNameEntry) {
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { raw ->
                                    if (raw.length <= 24) {
                                        draftName = raw
                                    }
                                },
                                label = { Text("Votre prénom ou pseudo") },
                                placeholder = { Text("Ex. Johnny") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        onSaveUserName(draftName)
                                        onNext()
                                    }
                                ),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accentPrimary,
                                    unfocusedBorderColor = colors.glassBorder,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedLabelColor = colors.accentPrimary,
                                    unfocusedLabelColor = colors.textSecondary,
                                    cursorColor = colors.accentPrimary,
                                    focusedContainerColor = colors.glassCardFill,
                                    unfocusedContainerColor = colors.glassCardFill
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tutorial_name_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (step.stepNumber > 1) {
                                TextButton(
                                    onClick = onPrevious,
                                    modifier = Modifier.testTag("tutorial_prev_button")
                                ) {
                                    Text(
                                        text = "Précédent",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textSecondary
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Button(
                                onClick = {
                                    if (step.allowNameEntry) {
                                        focusManager.clearFocus()
                                        onSaveUserName(draftName)
                                    }
                                    onNext()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("tutorial_next_button")
                            ) {
                                Text(
                                    text = when (step.stepNumber) {
                                        1 -> "Continuer"
                                        RappelViewModel.TUTORIAL_TOTAL_STEPS -> "Commencer"
                                        else -> "Suivant"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                if (step.stepNumber < RappelViewModel.TUTORIAL_TOTAL_STEPS) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
