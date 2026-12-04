package com.example.callblocker.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PhoneCallback
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.callblocker.R
import com.example.callblocker.data.BlockReason
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.FilterMode
import com.example.callblocker.hasPermission
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MainScreen(
    viewModel : MainViewModel = viewModel()
) {
    val settings by viewModel.screeningSettings.collectAsStateWithLifecycle()
    val arcepSyncedCount by viewModel.arcepSyncedCount.collectAsStateWithLifecycle()
    val arcepLastSyncMillis by viewModel.arcepLastSyncMillis.collectAsStateWithLifecycle()
    val isSyncingArcep by viewModel.isSyncingArcep.collectAsStateWithLifecycle()
    val calls by viewModel.blockedCalls.collectAsStateWithLifecycle()
    val count by viewModel.blockedCount.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPrivacyPolicy by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val activity = context as? Activity

    // Permission state
    var contactsGranted by remember {
        mutableStateOf(hasContactsPermission(context))
    }
    var notificationsGranted by remember {
        mutableStateOf(hasNotificationsPermission(context))
    }
    var callLogGranted by remember {
        mutableStateOf(hasCallLogPermissions(context))
    }
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }

    // Role state
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var roleHeld by remember {
        mutableStateOf(roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true)
    }
    val requiredPermissions = remember {
        arrayOf(
            android.Manifest.permission.READ_CONTACTS ,
            android.Manifest.permission.POST_NOTIFICATIONS
        )
    }
    val callLogPermissions = remember {
        arrayOf(
            android.Manifest.permission.READ_CALL_LOG ,
            android.Manifest.permission.WRITE_CALL_LOG
        )
    }

    fun refreshAccessState() {
        contactsGranted = hasContactsPermission(context)
        notificationsGranted = hasNotificationsPermission(context)
        callLogGranted = hasCallLogPermissions(context)
        roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        if (contactsGranted && notificationsGranted) permanentlyDenied = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val updatedContactsGranted =
            results[android.Manifest.permission.READ_CONTACTS] == true ||
                    hasContactsPermission(context)
        val updatedNotificationsGranted =
            results[android.Manifest.permission.POST_NOTIFICATIONS] == true ||
                    hasNotificationsPermission(context)

        if (activity != null) {
            val contactsPermanentlyDenied = activity.isPermissionPermanentlyDenied(
                permission = android.Manifest.permission.READ_CONTACTS ,
                isGranted = updatedContactsGranted
            )
            val notificationsPermanentlyDenied = activity.isPermissionPermanentlyDenied(
                permission = android.Manifest.permission.POST_NOTIFICATIONS ,
                isGranted = updatedNotificationsGranted
            )
            permanentlyDenied = contactsPermanentlyDenied || notificationsPermanentlyDenied
        }

        contactsGranted = updatedContactsGranted
        notificationsGranted = updatedNotificationsGranted
    }

    val callLogPermissionDeniedMsg = stringResource(R.string.error_call_log_permission)
    var clearAfterCallLogGrant by remember { mutableStateOf(false) }
    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = hasCallLogPermissions(context)
        callLogGranted = granted
        val shouldClear = clearAfterCallLogGrant
        clearAfterCallLogGrant = false
        if (granted) {
            if (shouldClear) viewModel.clearHistory()
        } else if (shouldClear) {
            viewModel.reportError(callLogPermissionDeniedMsg)
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    }

    // Re-check permissions and role when returning from Settings or other apps
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _ , event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAccessState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showPrivacyPolicy) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })
    }

    LaunchedEffect(Unit) {
        viewModel.errorEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.statusEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    val roleUnavailableMsg = stringResource(R.string.error_role_unavailable)

    AnimatedContent(
        targetState = showSettings ,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { - it / 6 } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(tween(260)) { - it / 6 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(180)))
            }
        } ,
        label = "main_settings_transition"
    ) { inSettings ->
        if (inSettings) {
            SettingsScreen(
                settings = settings ,
                arcepSyncedCount = arcepSyncedCount ,
                arcepLastSyncMillis = arcepLastSyncMillis ,
                isSyncingArcep = isSyncingArcep ,
                callLogGranted = callLogGranted ,
                snackbarHostState = snackbarHostState ,
                onBack = { showSettings = false } ,
                onFilterModeSelected = viewModel::setFilterMode ,
                onBlockingModeSelected = viewModel::setBlockingMode ,
                onAllowVerifiedChanged = viewModel::setAllowVerifiedCalls ,
                onSyncArcep = viewModel::syncArcepRanges ,
                onRequestCallLogPermission = {
                    clearAfterCallLogGrant = false
                    callLogPermissionLauncher.launch(callLogPermissions)
                } ,
                onOpenPrivacyPolicy = { showPrivacyPolicy = true }
            )
        } else {
            HomeScreen(
                enabled = settings.isBlockingEnabled ,
                filterMode = settings.filterMode ,
                blockingMode = settings.blockingMode ,
                blockedCalls = calls ,
                blockedCount = count ,
                contactsGranted = contactsGranted ,
                notificationsGranted = notificationsGranted ,
                permanentlyDenied = permanentlyDenied ,
                roleHeld = roleHeld ,
                snackbarHostState = snackbarHostState ,
                onToggleBlocking = viewModel::setBlockingEnabled ,
                onOpenSettings = { showSettings = true } ,
                onRequestPermissions = { permissionLauncher.launch(requiredPermissions) } ,
                onOpenAppSettings = { context.openAppSettings() } ,
                onActivateRole = {
                    if (
                        roleManager != null &&
                        roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
                    ) {
                        roleLauncher.launch(
                            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                        )
                    } else {
                        viewModel.reportError(roleUnavailableMsg)
                    }
                } ,
                onClearHistory = {
                    if (hasCallLogPermissions(context)) {
                        viewModel.clearHistory()
                    } else {
                        clearAfterCallLogGrant = true
                        callLogPermissionLauncher.launch(callLogPermissions)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    enabled : Boolean ,
    filterMode : FilterMode ,
    blockingMode : BlockingAction ,
    blockedCalls : List<BlockedCall> ,
    blockedCount : Int ,
    contactsGranted : Boolean ,
    notificationsGranted : Boolean ,
    permanentlyDenied : Boolean ,
    roleHeld : Boolean ,
    snackbarHostState : SnackbarHostState ,
    onToggleBlocking : (Boolean) -> Unit ,
    onOpenSettings : () -> Unit ,
    onRequestPermissions : () -> Unit ,
    onOpenAppSettings : () -> Unit ,
    onActivateRole : () -> Unit ,
    onClearHistory : () -> Unit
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
                        text = stringResource(R.string.app_name) ,
                        fontWeight = FontWeight.SemiBold
                    )
                } ,
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings ,
                            contentDescription = stringResource(R.string.cd_open_settings)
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
            if (! contactsGranted || ! notificationsGranted) {
                item(key = "permission_banner") {
                    PermissionBanner(
                        showContactsRationale = ! contactsGranted ,
                        showNotificationsRationale = ! notificationsGranted ,
                        permanentlyDenied = permanentlyDenied ,
                        onRequestPermissions = onRequestPermissions ,
                        onOpenSettings = onOpenAppSettings
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }

            if (contactsGranted && ! roleHeld) {
                item(key = "role_banner") {
                    RoleBanner(onActivate = onActivateRole)
                    Spacer(Modifier.height(14.dp))
                }
            }

            // Expressive hero protection card
            item(key = "hero_protection") {
                ProtectionHeroCard(
                    enabled = enabled ,
                    blockedCount = blockedCount ,
                    filterMode = filterMode ,
                    blockingMode = blockingMode ,
                    onToggle = onToggleBlocking ,
                    onOpenSettings = onOpenSettings
                )
                Spacer(Modifier.height(22.dp))
            }

            // History section directly visible on home screen
            if (blockedCalls.isNotEmpty()) {
                item(key = "history_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp , end = 4.dp , bottom = 4.dp) ,
                        horizontalArrangement = Arrangement.SpaceBetween ,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.recent_blocked_calls) ,
                            style = MaterialTheme.typography.titleSmall ,
                            fontWeight = FontWeight.SemiBold ,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = onClearHistory) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline ,
                                contentDescription = null ,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(18.dp)
                            )
                            Text(stringResource(R.string.clear_history_short))
                        }
                    }
                }

                itemsIndexed(
                    items = blockedCalls ,
                    key = { _ , call -> call.id }
                ) { index , call ->
                    BlockedCallRow(
                        call = call ,
                        index = index ,
                        totalCount = blockedCalls.size
                    )
                }
            } else {
                item(key = "empty_state") {
                    EmptyStateCard()
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ProtectionHeroCard(
    enabled : Boolean ,
    blockedCount : Int ,
    filterMode : FilterMode ,
    blockingMode : BlockingAction ,
    onToggle : (Boolean) -> Unit ,
    onOpenSettings : () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } ,
        label = "hero_container_color"
    )
    val contentColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        } ,
        label = "hero_content_color"
    )
    val badgeBgColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } ,
        label = "hero_badge_bg"
    )
    val badgeIconColor by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        } ,
        label = "hero_badge_icon"
    )
    val summaryPillColor = if (enabled) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = RoundedCornerShape(28.dp) ,
        color = containerColor ,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier.padding(20.dp) ,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth() ,
                horizontalArrangement = Arrangement.SpaceBetween ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f) ,
                    horizontalArrangement = Arrangement.spacedBy(14.dp) ,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(badgeBgColor) ,
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield ,
                            contentDescription = stringResource(R.string.cd_status_icon) ,
                            tint = badgeIconColor ,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(
                                if (enabled) R.string.blocking_active else R.string.blocking_inactive
                            ) ,
                            style = MaterialTheme.typography.titleLarge ,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = pluralStringResource(
                                R.plurals.blocked_count ,
                                blockedCount ,
                                blockedCount
                            ) ,
                            style = MaterialTheme.typography.bodyMedium ,
                            color = contentColor.copy(alpha = 0.78f)
                        )
                    }
                }

                val toggleDesc = stringResource(R.string.cd_toggle_blocking)
                Switch(
                    checked = enabled ,
                    onCheckedChange = onToggle ,
                    modifier = Modifier.semantics { contentDescription = toggleDesc }
                )
            }

            // Compact clickable summary pill leading directly to Settings
            val strategyShort = stringResource(filterModeShortLabelRes(filterMode))
            val actionShort = stringResource(blockingModeLabelRes(blockingMode))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenSettings) ,
                shape = RoundedCornerShape(16.dp) ,
                color = summaryPillColor ,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp , vertical = 10.dp) ,
                    horizontalArrangement = Arrangement.SpaceBetween ,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f) ,
                        horizontalArrangement = Arrangement.spacedBy(10.dp) ,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune ,
                            contentDescription = null ,
                            tint = MaterialTheme.colorScheme.primary ,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.home_settings_summary ,
                                strategyShort ,
                                actionShort
                            ) ,
                            style = MaterialTheme.typography.labelLarge ,
                            maxLines = 1 ,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
}

@Composable
private fun PermissionBanner(
    showContactsRationale : Boolean ,
    showNotificationsRationale : Boolean ,
    permanentlyDenied : Boolean ,
    onRequestPermissions : () -> Unit ,
    onOpenSettings : () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = RoundedCornerShape(24.dp) ,
        color = MaterialTheme.colorScheme.errorContainer ,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp) ,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Security ,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.permission_card_title) ,
                    style = MaterialTheme.typography.titleMedium ,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (permanentlyDenied) {
                Text(
                    text = stringResource(R.string.permission_denied_permanently) ,
                    style = MaterialTheme.typography.bodyMedium
                )
                FilledTonalButton(
                    onClick = onOpenSettings ,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.permission_open_settings))
                }
            } else {
                if (showContactsRationale) {
                    Text(
                        text = stringResource(R.string.permission_contacts_rationale) ,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (showNotificationsRationale) {
                    Text(
                        text = stringResource(R.string.permission_notifications_rationale) ,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Button(
                    onClick = onRequestPermissions ,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.permission_grant_button))
                }
            }
        }
    }
}

@Composable
private fun RoleBanner(
    onActivate : () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = RoundedCornerShape(24.dp) ,
        color = MaterialTheme.colorScheme.secondaryContainer ,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp) ,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.PhoneCallback ,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.role_card_title) ,
                    style = MaterialTheme.typography.titleMedium ,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(R.string.role_card_description) ,
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onActivate ,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.role_activate_button))
            }
        }
    }
}

@Composable
private fun BlockedCallRow(
    call : BlockedCall ,
    index : Int ,
    totalCount : Int
) {
    val isHighRisk = call.reason != BlockReason.UNKNOWN_CALLER
    val iconContainerColor = if (isHighRisk) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (isHighRisk) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (call.reason) {
        BlockReason.ARCEP_TELEMARKETING -> Icons.Outlined.GppBad
        BlockReason.SPOOFED_NUMBER -> Icons.Outlined.WarningAmber
        BlockReason.UNKNOWN_CALLER -> Icons.Outlined.CallEnd
    }

    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = segmentedListItemShape(index , totalCount) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp , vertical = 14.dp) ,
            horizontalArrangement = Arrangement.spacedBy(14.dp) ,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor) ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon ,
                    contentDescription = stringResource(R.string.cd_blocked_call) ,
                    tint = iconTint ,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f) ,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = call.number ,
                    style = MaterialTheme.typography.titleMedium ,
                    maxLines = 1 ,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp) ,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Instant.ofEpochMilli(call.timestamp)
                            .atZone(ZoneId.systemDefault())
                            .format(appDateTimeFormatter) ,
                        style = MaterialTheme.typography.bodySmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "•" ,
                        style = MaterialTheme.typography.bodySmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(blockedCallActionLabelRes(call.action)) ,
                        style = MaterialTheme.typography.bodySmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Reason badge pill
            Surface(
                shape = RoundedCornerShape(10.dp) ,
                color = if (isHighRisk) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } ,
                contentColor = if (isHighRisk) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            ) {
                Text(
                    text = stringResource(blockReasonShortLabelRes(call.reason)) ,
                    style = MaterialTheme.typography.labelSmall ,
                    modifier = Modifier.padding(horizontal = 8.dp , vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyStateCard() {
    Surface(
        modifier = Modifier.fillMaxWidth() ,
        shape = RoundedCornerShape(28.dp) ,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp , horizontal = 24.dp) ,
            horizontalAlignment = Alignment.CenterHorizontally ,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest) ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History ,
                    contentDescription = null ,
                    modifier = Modifier.size(28.dp) ,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.empty_state_title) ,
                style = MaterialTheme.typography.titleMedium ,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = stringResource(R.string.empty_state_description) ,
                style = MaterialTheme.typography.bodyMedium ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal val appDateTimeFormatter : DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm" , Locale.FRANCE)

@StringRes
internal fun blockingModeLabelRes(action : BlockingAction) : Int = when (action) {
    BlockingAction.SILENT -> R.string.mode_silent
    BlockingAction.NOTIFY -> R.string.mode_notify
    BlockingAction.VOICEMAIL -> R.string.mode_voicemail
}

@StringRes
private fun blockedCallActionLabelRes(action : BlockingAction) : Int = when (action) {
    BlockingAction.SILENT -> R.string.mode_silent
    BlockingAction.NOTIFY -> R.string.action_notify
    BlockingAction.VOICEMAIL -> R.string.mode_voicemail
}

@StringRes
private fun blockReasonShortLabelRes(reason : BlockReason) : Int = when (reason) {
    BlockReason.UNKNOWN_CALLER -> R.string.reason_short_unknown
    BlockReason.ARCEP_TELEMARKETING -> R.string.reason_short_arcep
    BlockReason.SPOOFED_NUMBER -> R.string.reason_short_spoofed
}

@StringRes
private fun filterModeShortLabelRes(mode : FilterMode) : Int = when (mode) {
    FilterMode.ALL_UNKNOWN -> R.string.filter_mode_short_all
    FilterMode.ARCEP_AND_SUSPECTS -> R.string.filter_mode_short_arcep
}

private fun hasContactsPermission(
    context : Context
) : Boolean =
    context.hasPermission(android.Manifest.permission.READ_CONTACTS)

private fun hasNotificationsPermission(
    context : Context
) : Boolean =
    context.hasPermission(android.Manifest.permission.POST_NOTIFICATIONS)

private fun hasCallLogPermissions(context : Context) : Boolean =
    context.hasPermission(android.Manifest.permission.READ_CALL_LOG) &&
            context.hasPermission(android.Manifest.permission.WRITE_CALL_LOG)

private fun Activity.isPermissionPermanentlyDenied(
    permission : String ,
    isGranted : Boolean
) : Boolean = ! isGranted && ! shouldShowRequestPermissionRationale(permission)

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package" , packageName , null)
        }
    )
}
