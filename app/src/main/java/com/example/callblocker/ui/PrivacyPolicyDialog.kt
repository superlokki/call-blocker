package com.example.callblocker.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.callblocker.R

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        },
        title = {
            Text(stringResource(R.string.privacy_policy))
        },
        text = {
            Text(
                text = PRIVACY_POLICY_TEXT,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall
            )
        }
    )
}

private val PRIVACY_POLICY_TEXT = """
Dernière mise à jour : février 2026
Last updated: February 2026

── Français ──

Callblocker est une application de blocage d'appels qui fonctionne entièrement en local sur votre appareil.

Données collectées
• Numéros de téléphone des appels bloqués
• Date et heure du blocage
• Mode de blocage appliqué

Stockage et partage
• Toutes les données sont stockées localement sur votre appareil (base de données SQLite).
• Aucune donnée n'est envoyée à un serveur distant.
• Aucune donnée n'est partagée avec des tiers.
• Aucun outil d'analyse ou de suivi n'est utilisé.

Permissions utilisées
• Lecture des contacts : pour identifier si un appelant fait partie de vos contacts.
• Notifications : pour vous informer lorsqu'un appel est bloqué.
• Filtrage d'appels : pour intercepter et bloquer les appels indésirables.

Conservation des données
• Les enregistrements d'appels bloqués sont automatiquement supprimés après 90 jours.
• Seuls les 200 appels les plus récents sont affichés dans l'historique.

Vos droits
• Vous pouvez supprimer l'historique des appels bloqués à tout moment via le bouton « Vider l'historique ».
• Désinstaller l'application supprime toutes les données associées.

Contact
Pour toute question, ouvrez un ticket sur le dépôt GitHub du projet.

── English ──

Callblocker is a call blocking application that operates entirely on your device.

Data collected
• Phone numbers of blocked calls
• Date and time of blocking
• Blocking mode applied

Storage and sharing
• All data is stored locally on your device (SQLite database).
• No data is sent to any remote server.
• No data is shared with third parties.
• No analytics or tracking tools are used.

Permissions used
• Read contacts: to identify whether a caller is in your contacts.
• Notifications: to inform you when a call is blocked.
• Call screening: to intercept and block unwanted calls.

Data retention
• Blocked call records are automatically deleted after 90 days.
• Only the 200 most recent calls are displayed in the history.

Your rights
• You can delete the blocked call history at any time using the "Clear history" button.
• Uninstalling the app removes all associated data.

Contact
For any questions, open an issue on the project's GitHub repository.
""".trimIndent()
