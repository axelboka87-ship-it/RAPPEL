package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.rappelColors
import com.example.update.AppUpdateStatus
import com.example.update.UpdateDownloadState

@Composable
fun UpdateAvailableBannerCard(
    update: AppUpdateStatus.UpdateAvailable,
    downloadState: UpdateDownloadState,
    onStartUpdate: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (apkFilePath: String, versionName: String) -> Unit,
    onOpenBrowserFallback: (String) -> Unit,
    onDismiss: () -> Unit,
    bannerTestTag: String = "home_update_banner",
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(bannerTestTag),
        shape = RoundedCornerShape(22.dp),
        fillColor = colors.accentContainer,
        borderColor = colors.accentPrimary.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Mise à jour disponible · ${update.latestVersionName}",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val pct = downloadState.progressPercent
                        Text(
                            text = if (pct != null) {
                                "Téléchargement en cours… $pct %"
                            } else {
                                "Téléchargement de la mise à jour…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (pct != null) {
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                color = colors.accentPrimary,
                                trackColor = colors.glassPillFill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .testTag("${bannerTestTag}_progress")
                            )
                        } else {
                            LinearProgressIndicator(
                                color = colors.accentPrimary,
                                trackColor = colors.glassPillFill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .testTag("${bannerTestTag}_progress")
                            )
                        }
                    }

                    is UpdateDownloadState.NeedsInstallPermission -> {
                        Text(
                            text = "Téléchargement prêt ! Autorisez Rappel une seule fois à installer cette mise à jour.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onOpenUnknownSourcesSettings,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("${bannerTestTag}_permission_button")
                            ) {
                                Text(
                                    text = "Autoriser & Installer",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("${bannerTestTag}_dismiss_button")
                            ) {
                                Text(
                                    text = "Plus tard",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Text(
                            text = "Fichier prêt. Touchez pour lancer l'installation sans perdre vos tâches.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onInstallReadyApk(
                                        downloadState.apkFilePath,
                                        downloadState.versionName
                                    )
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("${bannerTestTag}_install_button")
                            ) {
                                Text(
                                    text = "Installer maintenant",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("${bannerTestTag}_dismiss_button")
                            ) {
                                Text(
                                    text = "Plus tard",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.overdueAmber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onStartUpdate,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("${bannerTestTag}_retry_button")
                            ) {
                                Text(
                                    text = "Réessayer",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(
                                onClick = { onOpenBrowserFallback(downloadState.fallbackUrl) },
                                modifier = Modifier.testTag("${bannerTestTag}_browser_fallback_button")
                            ) {
                                Text(
                                    text = "Ouvrir le lien",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    UpdateDownloadState.Idle -> {
                        Text(
                            text = update.releaseNotes.ifBlank {
                                "Une nouvelle version de Rappel est prête. Vos tâches sont conservées."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartUpdate,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("${bannerTestTag}_download_button")
                            ) {
                                Text(
                                    text = "Mettre à jour",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("${bannerTestTag}_dismiss_button")
                            ) {
                                Text(
                                    text = "Plus tard",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
