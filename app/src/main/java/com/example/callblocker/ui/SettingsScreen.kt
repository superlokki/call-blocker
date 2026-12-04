package com.example.callblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callblocker.R
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.FilterMode
import com.example.callblocker.data.ScreeningSettings
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    settings : ScreeningSettings ,
    arcepSyncedCount : Int ,
    arcepLastSyncMillis : Long? ,
    isSyncingArcep : Boolean ,
    callLogGranted : Boolean ,
    snackbarHostState : SnackbarHostState ,
    onBack : () -> Unit ,
    onFilterModeSelected : (FilterMode) -> Unit ,
    onBlockingModeSelected : (BlockingAction) -> Unit ,
    onAllowVerifiedChanged : (Boolean) -> Unit ,
    onSyncArcep : () -> Unit ,
    onRequestCallLogPermission : () -> Unit ,
    onOpenPrivacyPolicy : () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) ,
        containerColor = MaterialTheme.colorScheme.surface ,
        snackbarHost = { SnackbarHost(snackbarHostState) } ,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title) ,
                        fontWeight = FontWeight.SemiBold
                    )
                } ,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack ,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                } ,
                scrollBehavior = scrollBehavior ,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface ,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding) ,
            contentPadding = PaddingValues(horizontal = 16.dp , vertical = 12.dp) ,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // --- Section 1: Filtering ---
            item(key = "section_filtering") {
                ExpressiveSectionHeader(title = stringResource(R.string.settings_section_filtering))
            }

            item(key = "setting_strategy") {
                FilterStrategyGroupItem(
                    selectedMode = settings.filterMode ,
                    onSelected = onFilterModeSelected ,
                    enabled = settings.isBlockingEnabled ,
                    index = 0 ,
                    count = 3
                )
            }

            item(key = "setting_action") {
                BlockingActionGroupItem(
                    selectedAction = settings.blockingMode ,
                    onSelected = onBlockingModeSelected ,
                    enabled = settings.isBlockingEnabled ,
                    index = 1 ,
                    count = 3
                )
            }

            item(key = "setting_stir_shaken") {
                StirShakenGroupItem(
                    allowVerified = settings.allowVerifiedCalls ,
                    filterMode = settings.filterMode ,
                    blockingEnabled = settings.isBlockingEnabled ,
                    onChanged = onAllowVerifiedChanged ,
                    index = 2 ,
                    count = 3
                )
            }

            // --- Section 2: ARCEP Database ---
            item(key = "section_arcep") {
                Spacer(Modifier.height(20.dp))
                ExpressiveSectionHeader(title = stringResource(R.string.arcep_card_title))
            }

            item(key = "setting_arcep") {
                ArcepDatabaseCard(
                    syncedCount = arcepSyncedCount ,
                    lastSyncMillis = arcepLastSyncMillis ,
                    isSyncing = isSyncingArcep ,
                    onSyncClick = onSyncArcep
                )
            }

            // --- Section 3: System & Privacy ---
            item(key = "section_system") {
                Spacer(Modifier.height(20.dp))
                ExpressiveSectionHeader(title = stringResource(R.string.settings_section_system))
            }

            item(key = "setting_call_log") {
                CallLogCleanupGroupItem(
                    granted = callLogGranted ,
                    onRequestPermission = onRequestCallLogPermission ,
                    index = 0 ,
                    count = 2
                )
            }

            item(key = "setting_privacy") {
                PrivacyPolicyGroupItem(
                    onClick = onOpenPrivacyPolicy ,
                    index = 1 ,
                    count = 2
                )
            }

            item(key = "settings_bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FilterStrategyGroupItem(
    selectedMode : FilterMode ,
    onSelected : (FilterMode) -> Unit ,
    enabled : Boolean ,
    index : Int ,
    count : Int
) {
    val options = FilterMode.entries
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f) ,
        shape = segmentedListItemShape(index , count) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp) ,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.filter_mode_title) ,
                style = MaterialTheme.typography.titleMedium ,
                fontWeight = FontWeight.Medium
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { optionIndex , mode ->
                    val labelRes = when (mode) {
                        FilterMode.ALL_UNKNOWN -> R.string.filter_mode_short_all
                        FilterMode.ARCEP_AND_SUSPECTS -> R.string.filter_mode_short_arcep
                    }
                    SegmentedButton(
                        selected = mode == selectedMode ,
                        onClick = { onSelected(mode) } ,
                        enabled = enabled ,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = optionIndex ,
                            count = options.size
                        ) ,
                        label = {
                            Text(
                                text = stringResource(labelRes) ,
                                maxLines = 1 ,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
            val descRes = when (selectedMode) {
                FilterMode.ALL_UNKNOWN -> R.string.filter_mode_all_unknown_desc
                FilterMode.ARCEP_AND_SUSPECTS -> R.string.filter_mode_arcep_suspects_desc
            }
            Text(
                text = stringResource(descRes) ,
                style = MaterialTheme.typography.bodySmall ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BlockingActionGroupItem(
    selectedAction : BlockingAction ,
    onSelected : (BlockingAction) -> Unit ,
    enabled : Boolean ,
    index : Int ,
    count : Int
) {
    val options = BlockingAction.entries
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f) ,
        shape = segmentedListItemShape(index , count) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp) ,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.blocking_mode_title) ,
                style = MaterialTheme.typography.titleMedium ,
                fontWeight = FontWeight.Medium
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { optionIndex , action ->
                    SegmentedButton(
                        selected = action == selectedAction ,
                        onClick = { onSelected(action) } ,
                        enabled = enabled ,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = optionIndex ,
                            count = options.size
                        ) ,
                        label = {
                            Text(
                                text = stringResource(blockingModeLabelRes(action)) ,
                                maxLines = 1 ,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StirShakenGroupItem(
    allowVerified : Boolean ,
    filterMode : FilterMode ,
    blockingEnabled : Boolean ,
    onChanged : (Boolean) -> Unit ,
    index : Int ,
    count : Int
) {
    val switchEnabled = blockingEnabled && filterMode == FilterMode.ALL_UNKNOWN
    val descriptionRes = if (filterMode == FilterMode.ALL_UNKNOWN) {
        R.string.trust_verified_description
    } else {
        R.string.trust_verified_description_arcep_mode
    }
    val switchDesc = stringResource(R.string.cd_toggle_verified)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (switchEnabled) 1f else 0.55f) ,
        shape = segmentedListItemShape(index , count) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp) ,
            horizontalArrangement = Arrangement.spacedBy(14.dp) ,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer) ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer ,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f) ,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.trust_verified_label) ,
                    style = MaterialTheme.typography.bodyLarge ,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(descriptionRes) ,
                    style = MaterialTheme.typography.bodySmall ,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = allowVerified ,
                onCheckedChange = onChanged ,
                enabled = switchEnabled ,
                modifier = Modifier.semantics { contentDescription = switchDesc }
            )
        }
    }
}

@Composable
private fun ArcepDatabaseCard(
    syncedCount : Int ,
    lastSyncMillis : Long? ,
    isSyncing : Boolean ,
    onSyncClick : () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = RoundedCornerShape(24.dp) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp) ,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiaryContainer) ,
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload ,
                        contentDescription = null ,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer ,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f) ,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.arcep_builtin_status) ,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val syncStatusText = if (syncedCount > 0 && lastSyncMillis != null) {
                        val formattedDate = Instant.ofEpochMilli(lastSyncMillis)
                            .atZone(ZoneId.systemDefault())
                            .format(appDateTimeFormatter)
                        pluralStringResource(
                            R.plurals.arcep_synced_status ,
                            syncedCount ,
                            syncedCount ,
                            formattedDate
                        )
                    } else {
                        stringResource(R.string.arcep_not_synced_status)
                    }
                    Text(
                        text = syncStatusText ,
                        style = MaterialTheme.typography.bodySmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FilledTonalButton(
                onClick = onSyncClick ,
                enabled = ! isSyncing ,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(16.dp) ,
                        strokeWidth = 2.dp
                    )
                    Text(stringResource(R.string.arcep_syncing))
                } else {
                    Text(stringResource(R.string.arcep_sync_button))
                }
            }
        }
    }
}

@Composable
private fun CallLogCleanupGroupItem(
    granted : Boolean ,
    onRequestPermission : () -> Unit ,
    index : Int ,
    count : Int
) {
    val shape = segmentedListItemShape(index , count)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (! granted) Modifier.clickable(onClick = onRequestPermission)
                else Modifier
            ) ,
        shape = shape ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp) ,
            horizontalArrangement = Arrangement.spacedBy(14.dp) ,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest) ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CleaningServices ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant ,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f) ,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.call_log_card_title) ,
                    style = MaterialTheme.typography.bodyLarge ,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(
                        if (granted) R.string.call_log_status_active
                        else R.string.call_log_card_description
                    ) ,
                    style = MaterialTheme.typography.bodySmall ,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.primary ,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant ,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PrivacyPolicyGroupItem(
    onClick : () -> Unit ,
    index : Int ,
    count : Int
) {
    val shape = segmentedListItemShape(index , count)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick) ,
        shape = shape ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp) ,
            horizontalArrangement = Arrangement.spacedBy(14.dp) ,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest) ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant ,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = stringResource(R.string.privacy_policy) ,
                style = MaterialTheme.typography.bodyLarge ,
                fontWeight = FontWeight.Medium ,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight ,
                contentDescription = null ,
                tint = MaterialTheme.colorScheme.onSurfaceVariant ,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
