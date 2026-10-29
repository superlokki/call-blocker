package com.example.callblocker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.callblocker.R

@Composable
fun OnboardingScreen(
    onGetStarted : () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(32.dp) ,
        horizontalAlignment = Alignment.CenterHorizontally ,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.Shield ,
            contentDescription = null ,
            modifier = Modifier.size(80.dp) ,
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(24.dp))

        Text(
            stringResource(R.string.onboarding_title) ,
            style = MaterialTheme.typography.headlineLarge ,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            stringResource(R.string.onboarding_subtitle) ,
            style = MaterialTheme.typography.bodyLarge ,
            color = MaterialTheme.colorScheme.onSurfaceVariant ,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(48.dp))

        FeatureRow(Icons.Outlined.People , stringResource(R.string.onboarding_feature_contacts))
        Spacer(Modifier.height(20.dp))
        FeatureRow(Icons.Outlined.CallEnd , stringResource(R.string.onboarding_feature_block))
        Spacer(Modifier.height(20.dp))
        FeatureRow(Icons.Outlined.History , stringResource(R.string.onboarding_feature_history))

        Spacer(Modifier.height(48.dp))

        Button(
            onClick = onGetStarted ,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.onboarding_get_started))
        }
    }
}

@Composable
private fun FeatureRow(
    icon : ImageVector ,
    text : String
) {
    Row(
        modifier = Modifier.fillMaxWidth() ,
        horizontalArrangement = Arrangement.spacedBy(16.dp) ,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon ,
            contentDescription = null ,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text ,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
