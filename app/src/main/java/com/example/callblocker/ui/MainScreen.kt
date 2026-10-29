package com.example.callblocker.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PhoneCallback
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.callblocker.R
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.hasPermission
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel : MainViewModel = viewModel()
) {
    val settings by viewModel.screeningSettings.collectAsStateWithLifecycle()
    val enabled = settings.isBlockingEnabled
    val mode = settings.blockingMode
    val allowVerified = settings.allowVerifiedCalls
    val calls by viewModel.blockedCalls.collectAsStateWithLifecycle()
    val count by viewModel.blockedCount.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val showPrivacyPolicy = rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val activity = context as? Activity

    // Permission state
    var contactsGranted by remember {
        mutableStateOf(hasContactsPermission(context))
    }
    var notificationsGranted by remember {
        mutableStateOf(hasNotificationsPermission(context))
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
        roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        if (contactsGranted && notificationsGranted) permanentlyDenied = false
    }

    // Permission launcher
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
    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasCallLogPermissions(context)) {
            viewModel.clearHistory()
        } else {
            viewModel.reportError(callLogPermissionDeniedMsg)
        }
    }

    // Role launcher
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

    if (showPrivacyPolicy.value) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy.value = false })
    }

    LaunchedEffect(Unit) {
        viewModel.errorEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) } ,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) } ,
                actions = {
                    IconButton(onClick = { showPrivacyPolicy.value = true }) {
                        Icon(
                            Icons.Outlined.Info ,
                            contentDescription = stringResource(R.string.privacy_policy)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp) ,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Permission card — shown when required permissions are missing
            if (! contactsGranted || ! notificationsGranted) {
                item {
                    PermissionCard(
                        showContactsRationale = ! contactsGranted ,
                        showNotificationsRationale = ! notificationsGranted ,
                        permanentlyDenied = permanentlyDenied ,
                        onRequestPermissions = { permissionLauncher.launch(requiredPermissions) } ,
                        onOpenSettings = { context.openAppSettings() }
                    )
                }
            }

            // Role card — shown once contacts access is available and role not held
            if (contactsGranted && ! roleHeld) {
                item {
                    val roleUnavailableMsg = stringResource(R.string.error_role_unavailable)
                    RoleCard(
                        onActivate = {
                            if (
                                roleManager != null &&
                                roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
                            ) {
                                roleLauncher.launch(
                                    roleManager.createRequestRoleIntent(
                                        RoleManager.ROLE_CALL_SCREENING
                                    )
                                )
                            } else {
                                viewModel.reportError(roleUnavailableMsg)
                            }
                        }
                    )
                }
            }

            item {
                StatusCard(
                    enabled = enabled ,
                    blockedCount = count ,
                    onToggle = viewModel::setBlockingEnabled
                )
            }

            item {
                ModeCard(
                    selectedMode = mode ,
                    onModeSelected = viewModel::setBlockingMode ,
                    enabled = enabled
                )
            }

            item {
                TrustSignalsCard(
                    allowVerified = allowVerified ,
                    onAllowVerifiedChanged = viewModel::setAllowVerifiedCalls ,
                    enabled = enabled
                )
            }

            if (calls.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth() ,
                        horizontalArrangement = Arrangement.SpaceBetween ,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.recent_blocked_calls) ,
                            style = MaterialTheme.typography.titleSmall ,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = {
                                if (hasCallLogPermissions(context)) {
                                    viewModel.clearHistory()
                                } else {
                                    callLogPermissionLauncher.launch(callLogPermissions)
                                }
                            }
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline ,
                                contentDescription = stringResource(R.string.clear_history) ,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(calls , key = { it.id }) { call ->
                    BlockedCallItem(call)
                }
            } else {
                item { EmptyStateCard() }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PermissionCard(
    showContactsRationale : Boolean ,
    showNotificationsRationale : Boolean ,
    permanentlyDenied : Boolean ,
    onRequestPermissions : () -> Unit ,
    onOpenSettings : () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp) ,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Security ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    stringResource(R.string.permission_card_title) ,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (permanentlyDenied) {
                Text(
                    stringResource(R.string.permission_denied_permanently) ,
                    style = MaterialTheme.typography.bodyMedium ,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onOpenSettings ,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.permission_open_settings))
                }
            } else {
                if (showContactsRationale) {
                    Text(
                        stringResource(R.string.permission_contacts_rationale) ,
                        style = MaterialTheme.typography.bodyMedium ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showNotificationsRationale) {
                    Text(
                        stringResource(R.string.permission_notifications_rationale) ,
                        style = MaterialTheme.typography.bodyMedium ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun RoleCard(
    onActivate : () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp) ,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.PhoneCallback ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.role_card_title) ,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                stringResource(R.string.role_card_description) ,
                style = MaterialTheme.typography.bodyMedium ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun StatusCard(
    enabled : Boolean ,
    blockedCount : Int ,
    onToggle : (Boolean) -> Unit
) {
    val statusTitleRes = if (enabled) R.string.blocking_active else R.string.blocking_inactive

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp) ,
            horizontalArrangement = Arrangement.SpaceBetween ,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Shield ,
                    contentDescription = stringResource(R.string.cd_status_icon) ,
                    tint = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column {
                    Text(
                        stringResource(statusTitleRes) ,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        pluralStringResource(
                            R.plurals.blocked_count ,
                            blockedCount ,
                            blockedCount
                        ) ,
                        style = MaterialTheme.typography.bodySmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
    }
}

@Composable
private fun ModeCard(
    selectedMode : BlockingAction ,
    onModeSelected : (BlockingAction) -> Unit ,
    enabled : Boolean
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                stringResource(R.string.blocking_mode_title) ,
                style = MaterialTheme.typography.titleSmall ,
                color = MaterialTheme.colorScheme.onSurfaceVariant ,
                modifier = Modifier.padding(horizontal = 16.dp , vertical = 8.dp)
            )
            BlockingAction.entries.forEach { action ->
                val modeUi = blockingModeUi(action)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = action == selectedMode ,
                            enabled = enabled ,
                            onClick = { onModeSelected(action) } ,
                            role = Role.RadioButton
                        )
                        .padding(horizontal = 16.dp , vertical = 12.dp) ,
                    verticalAlignment = Alignment.CenterVertically ,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RadioButton(
                        selected = action == selectedMode ,
                        onClick = null ,
                        enabled = enabled
                    )
                    Icon(
                        modeUi.icon ,
                        contentDescription = null , // adjacent Text provides the label
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(modeUi.labelRes) ,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun TrustSignalsCard(
    allowVerified : Boolean ,
    onAllowVerifiedChanged : (Boolean) -> Unit ,
    enabled : Boolean
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp , vertical = 8.dp) ,
                horizontalArrangement = Arrangement.spacedBy(12.dp) ,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.VerifiedUser ,
                    contentDescription = null ,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.trust_signals_title) ,
                    style = MaterialTheme.typography.titleSmall ,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LabeledSwitch(
                label = stringResource(R.string.trust_verified_label) ,
                description = stringResource(R.string.trust_verified_description) ,
                checked = allowVerified ,
                onCheckedChange = onAllowVerifiedChanged ,
                enabled = enabled ,
                switchContentDescription = stringResource(R.string.cd_toggle_verified)
            )
        }
    }
}

@Composable
private fun EmptyStateCard() {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp) ,
            horizontalAlignment = Alignment.CenterHorizontally ,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Outlined.History ,
                contentDescription = null ,
                modifier = Modifier.size(40.dp) ,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.empty_state_title) ,
                style = MaterialTheme.typography.titleSmall ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.empty_state_description) ,
                style = MaterialTheme.typography.bodySmall ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LabeledSwitch(
    label : String ,
    description : String ,
    checked : Boolean ,
    onCheckedChange : (Boolean) -> Unit ,
    enabled : Boolean ,
    switchContentDescription : String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp , vertical = 8.dp) ,
        horizontalArrangement = Arrangement.SpaceBetween ,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label , style = MaterialTheme.typography.bodyLarge)
            Text(
                description ,
                style = MaterialTheme.typography.bodySmall ,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked ,
            onCheckedChange = onCheckedChange ,
            enabled = enabled ,
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { contentDescription = switchContentDescription }
        )
    }
}

@Composable
private fun BlockedCallItem(
    call : BlockedCall
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = {
                Text(call.number , maxLines = 1 , overflow = TextOverflow.Ellipsis)
            } ,
            supportingContent = {
                Column {
                    Text(
                        Instant.ofEpochMilli(call.timestamp)
                            .atZone(ZoneId.systemDefault())
                            .format(blockedCallDateFormatter)
                    )
                    Text(
                        stringResource(blockedCallActionLabelRes(call.action)) ,
                        style = MaterialTheme.typography.labelSmall ,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } ,
            leadingContent = {
                Icon(
                    Icons.Outlined.CallEnd ,
                    contentDescription = stringResource(R.string.cd_blocked_call) ,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        )
    }
}

private val blockedCallDateFormatter : DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm" , Locale.FRANCE)

private data class BlockingModeUi(
    val icon : ImageVector ,
    @field:StringRes val labelRes : Int
)

private fun blockingModeUi(action : BlockingAction) : BlockingModeUi = when (action) {
    BlockingAction.SILENT -> BlockingModeUi(
        icon = Icons.Outlined.CallEnd ,
        labelRes = R.string.mode_silent
    )

    BlockingAction.NOTIFY -> BlockingModeUi(
        icon = Icons.Outlined.Notifications ,
        labelRes = R.string.mode_notify
    )

    BlockingAction.VOICEMAIL -> BlockingModeUi(
        icon = Icons.Outlined.Voicemail ,
        labelRes = R.string.mode_voicemail
    )
}

@StringRes
private fun blockedCallActionLabelRes(action : BlockingAction) : Int = when (action) {
    BlockingAction.SILENT -> R.string.mode_silent
    BlockingAction.NOTIFY -> R.string.action_notify
    BlockingAction.VOICEMAIL -> R.string.mode_voicemail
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
