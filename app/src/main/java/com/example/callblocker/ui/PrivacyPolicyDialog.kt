package com.example.callblocker.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.callblocker.R

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ok))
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

private val PRIVACY_POLICY_TEXT = listOf(
    "Dernière mise à jour : février 2026",
    "",
    "Callblocker est une application de blocage d'appels qui fonctionne entièrement en local " +
            "sur votre appareil.",
    "",
    "Données collectées",
    "• Numéros de téléphone des appels bloqués",
    "• Date et heure du blocage",
    "• Mode de blocage appliqué",
    "",
    "Stockage et partage",
    "• Toutes les données sont stockées localement sur votre appareil (base de données " +
            "chiffrée).",
    "• Aucune donnée n'est envoyée à un serveur distant.",
    "• Aucune donnée n'est partagée avec des tiers.",
    "• Aucun outil d'analyse ou de suivi n'est utilisé.",
    "",
    "Permissions utilisées",
    "• Lecture des contacts : pour identifier si un appelant fait partie de vos contacts.",
    "• Notifications : pour vous informer lorsqu'un appel est bloqué.",
    "• Filtrage d'appels : pour intercepter et bloquer les appels indésirables.",
    "",
    "Conservation des données",
    "• Les enregistrements d'appels bloqués sont automatiquement supprimés après 90 jours.",
    "• Seuls les 200 appels les plus récents sont affichés dans l'historique.",
    "",
    "Vos droits",
    "• Vous pouvez supprimer l'historique des appels bloqués à tout moment via le bouton " +
            "« Vider l'historique ».",
    "• Désinstaller l'application supprime toutes les données associées."
).joinToString("\n")
