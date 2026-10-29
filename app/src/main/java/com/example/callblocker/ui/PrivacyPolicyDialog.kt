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
    onDismiss : () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss ,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ok))
            }
        } ,
        title = {
            Text(stringResource(R.string.privacy_policy))
        } ,
        text = {
            Text(
                text = stringResource(R.string.privacy_policy_content) ,
                modifier = Modifier.verticalScroll(rememberScrollState()) ,
                style = MaterialTheme.typography.bodySmall
            )
        }
    )
}
