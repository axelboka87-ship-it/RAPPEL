package com.example.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.ui.theme.rappelColors

internal fun buildWhatsAppBadgeTag(versionName: String): String {
    val cleanVersion = versionName.trim().ifEmpty { "1.0" }
    return "📱 [Utilisateur Rappel · v$cleanVersion]"
}

internal fun buildWhatsAppSupportMessage(
    versionName: String,
    userMessage: String
): String {
    val badge = buildWhatsAppBadgeTag(versionName)
    val body = userMessage.trim()
    return if (body.isNotEmpty()) {
        "$badge\n$body"
    } else {
        "$badge\nBonjour, "
    }
}

@Composable
fun WhatsAppContactDialog(
    onDismiss: () -> Unit,
    onConfirmOpenWhatsApp: () -> Unit
) {
    val colors = rappelColors
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    var badgeCopied by remember { mutableStateOf(false) }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Badge utilisateur Rappel", text))
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.glassSheetFill,
            border = BorderStroke(1.dp, colors.glassBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Contacter sur WhatsApp",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.accentPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Badge utilisateur Rappel",
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Utilisateur Rappel · v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (badgeCopied) {
                                    "Badge copié dans le presse-papiers"
                                } else {
                                    "Badge d'identification prêt"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accentPrimary
                            )
                        }
                        IconButton(
                            onClick = {
                                copyToClipboard(
                                    buildWhatsAppSupportMessage(BuildConfig.VERSION_NAME, message)
                                )
                                badgeCopied = true
                            },
                            modifier = Modifier.testTag("whatsapp_badge_copy_button")
                        ) {
                            Icon(
                                imageVector = if (badgeCopied) {
                                    Icons.Rounded.Check
                                } else {
                                    Icons.Outlined.ContentCopy
                                },
                                contentDescription = "Copier le badge utilisateur",
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Ce petit badge est copié automatiquement : collez-le dans WhatsApp pour indiquer que vous venez de l'app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Votre message (facultatif)") },
                    placeholder = { Text("Ex. Bonjour, j'ai une question...") },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentPrimary,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedLabelColor = colors.accentPrimary,
                        unfocusedLabelColor = colors.textSecondary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accentPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_contact_message_input")
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("whatsapp_contact_cancel")
                    ) {
                        Text("Annuler", color = colors.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            copyToClipboard(
                                buildWhatsAppSupportMessage(BuildConfig.VERSION_NAME, message)
                            )
                            onConfirmOpenWhatsApp()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("whatsapp_contact_confirm")
                    ) {
                        Text("Copier & WhatsApp", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
