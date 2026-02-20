# CallBlocker Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Application Android qui bloque les appels de numeros non-contacts sur Pixel 9, avec UI Material Design 3.

**Architecture:** CallScreeningService filtre les appels entrants, lookup contacts via ContentResolver, preferences dans DataStore, historique dans Room, UI Jetpack Compose M3 avec Dynamic Color.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Room, DataStore Preferences, CallScreeningService API 29+

---

## Task 0: Creer le projet Android Studio

**Contexte:** Ce task doit etre fait manuellement dans Android Studio car le scaffolding d'un projet Android necessite l'IDE.

**Instructions pour l'utilisateur:**

1. Ouvrir Android Studio
2. File > New > New Project
3. Choisir "Empty Activity" (Compose)
4. Configuration :
   - Name: `CallBlocker`
   - Package name: `com.supernono.callblocker`
   - Save location: `/Users/supernono/CallBlocker`
   - Language: Kotlin
   - Minimum SDK: API 35
   - Build configuration language: Kotlin DSL
5. Cliquer Finish
6. Attendre que Gradle sync termine

**Resultat attendu:** Projet Android compile avec un Hello World Compose.

---

## Task 1: Configurer les dependances Gradle

**Files:**
- Modify: `app/build.gradle.kts`

**Step 1: Ajouter les dependances**

Dans le bloc `dependencies` de `app/build.gradle.kts`, ajouter :

```kotlin
// Room
val roomVersion = "2.7.1"
implementation("androidx.room:room-runtime:$roomVersion")
implementation("androidx.room:room-ktx:$roomVersion")
ksp("androidx.room:room-compiler:$roomVersion")

// DataStore
implementation("androidx.datastore:datastore-preferences:1.1.4")

// Material Icons Extended
implementation("androidx.compose.material:material-icons-extended")

// Lifecycle
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
```

Dans le bloc `plugins` en haut du fichier, ajouter KSP :

```kotlin
plugins {
    // ... existants
    id("com.google.devtools.ksp") version "2.1.0-1.0.29"
}
```

**Step 2: Sync Gradle**

Run: Cliquer "Sync Now" dans Android Studio ou :
```bash
cd /Users/supernono/CallBlocker && ./gradlew build
```
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add app/build.gradle.kts
git commit -m "chore: add Room, DataStore, and Material Icons dependencies"
```

---

## Task 2: Modele Room - Entity BlockedCall

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/data/BlockedCall.kt`
- Create: `app/src/test/java/com/supernono/callblocker/data/BlockedCallTest.kt`

**Step 1: Ecrire le test**

```kotlin
package com.supernono.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockedCallTest {
    @Test
    fun `create BlockedCall with all fields`() {
        val call = BlockedCall(
            number = "+33612345678",
            timestamp = 1708300000000L,
            action = BlockingAction.NOTIFY
        )
        assertEquals("+33612345678", call.number)
        assertEquals(1708300000000L, call.timestamp)
        assertEquals(BlockingAction.NOTIFY, call.action)
        assertEquals(0L, call.id)
    }
}
```

**Step 2: Verifier que le test echoue**

Run: `./gradlew testDebugUnitTest --tests "com.supernono.callblocker.data.BlockedCallTest"`
Expected: FAIL - class not found

**Step 3: Implementer l'entity et l'enum**

```kotlin
package com.supernono.callblocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BlockingAction {
    SILENT, NOTIFY, VOICEMAIL
}

@Entity(tableName = "blocked_calls")
data class BlockedCall(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val number: String,
    val timestamp: Long,
    val action: BlockingAction
)
```

**Step 4: Verifier que le test passe**

Run: `./gradlew testDebugUnitTest --tests "com.supernono.callblocker.data.BlockedCallTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/data/BlockedCall.kt \
       app/src/test/java/com/supernono/callblocker/data/BlockedCallTest.kt
git commit -m "feat: add BlockedCall Room entity and BlockingAction enum"
```

---

## Task 3: Room DAO - BlockedCallDao

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/data/BlockedCallDao.kt`

**Step 1: Implementer le DAO**

```kotlin
package com.supernono.callblocker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedCallDao {
    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC")
    fun getAll(): Flow<List<BlockedCall>>

    @Insert
    suspend fun insert(call: BlockedCall)

    @Query("SELECT COUNT(*) FROM blocked_calls")
    fun getCount(): Flow<Int>

    @Query("DELETE FROM blocked_calls")
    suspend fun deleteAll()
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/data/BlockedCallDao.kt
git commit -m "feat: add BlockedCallDao with insert, getAll, count, deleteAll"
```

---

## Task 4: Room Database

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/data/AppDatabase.kt`

**Step 1: Implementer la database**

```kotlin
package com.supernono.callblocker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [BlockedCall::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedCallDao(): BlockedCallDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "callblocker.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/data/AppDatabase.kt
git commit -m "feat: add Room AppDatabase singleton"
```

---

## Task 5: DataStore Preferences

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/data/SettingsRepository.kt`
- Create: `app/src/test/java/com/supernono/callblocker/data/BlockingActionParseTest.kt`

**Step 1: Ecrire le test pour le parsing de BlockingAction**

```kotlin
package com.supernono.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockingActionParseTest {
    @Test
    fun `parse valid action string`() {
        assertEquals(BlockingAction.SILENT, BlockingAction.valueOf("SILENT"))
        assertEquals(BlockingAction.NOTIFY, BlockingAction.valueOf("NOTIFY"))
        assertEquals(BlockingAction.VOICEMAIL, BlockingAction.valueOf("VOICEMAIL"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse invalid action string throws`() {
        BlockingAction.valueOf("INVALID")
    }
}
```

**Step 2: Verifier que les tests passent** (l'enum existe deja)

Run: `./gradlew testDebugUnitTest --tests "com.supernono.callblocker.data.BlockingActionParseTest"`
Expected: PASS

**Step 3: Implementer SettingsRepository**

```kotlin
package com.supernono.callblocker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val BLOCKING_MODE = stringPreferencesKey("blocking_mode")
    }

    val isBlockingEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BLOCKING_ENABLED] ?: true
    }

    val blockingMode: Flow<BlockingAction> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.BLOCKING_MODE] ?: BlockingAction.NOTIFY.name
        try { BlockingAction.valueOf(raw) } catch (_: Exception) { BlockingAction.NOTIFY }
    }

    suspend fun setBlockingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCKING_ENABLED] = enabled }
    }

    suspend fun setBlockingMode(mode: BlockingAction) {
        context.dataStore.edit { it[Keys.BLOCKING_MODE] = mode.name }
    }
}
```

**Step 4: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/data/SettingsRepository.kt \
       app/src/test/java/com/supernono/callblocker/data/BlockingActionParseTest.kt
git commit -m "feat: add SettingsRepository with DataStore preferences"
```

---

## Task 6: ContactsHelper

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/service/ContactsHelper.kt`

**Step 1: Implementer ContactsHelper**

```kotlin
package com.supernono.callblocker.service

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

object ContactsHelper {

    fun isContact(context: Context, phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank()) return false
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup._ID),
            null, null, null
        )?.use { cursor ->
            return cursor.moveToFirst()
        }
        return false
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/service/ContactsHelper.kt
git commit -m "feat: add ContactsHelper to lookup phone numbers in contacts"
```

---

## Task 7: CallBlockerService

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/service/CallBlockerService.kt`

**Step 1: Implementer le service**

```kotlin
package com.supernono.callblocker.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.app.NotificationCompat
import com.supernono.callblocker.R
import com.supernono.callblocker.data.AppDatabase
import com.supernono.callblocker.data.BlockedCall
import com.supernono.callblocker.data.BlockingAction
import com.supernono.callblocker.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CallBlockerService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settings: SettingsRepository
    private lateinit var dao: com.supernono.callblocker.data.BlockedCallDao

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(applicationContext)
        dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
    }

    override fun onScreenCall(callDetails: Call.Details) {
        scope.launch {
            val response = processCall(callDetails)
            respondToCall(callDetails, response)
        }
    }

    private suspend fun processCall(callDetails: Call.Details): CallResponse {
        val enabled = settings.isBlockingEnabled.first()
        if (!enabled) return allowCall()

        val number = callDetails.handle?.schemeSpecificPart
        if (ContactsHelper.isContact(applicationContext, number)) return allowCall()

        val mode = settings.blockingMode.first()
        logBlockedCall(number, mode)

        if (mode == BlockingAction.NOTIFY) {
            showNotification(number ?: "Numero inconnu")
        }

        return rejectCall(mode)
    }

    private fun allowCall(): CallResponse {
        return CallResponse.Builder()
            .setDisallowCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
    }

    private fun rejectCall(mode: BlockingAction): CallResponse {
        return CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSkipCallLog(false)
            .setSkipNotification(mode == BlockingAction.SILENT)
            .setSilenceCall(true)
            .build()
    }

    private suspend fun logBlockedCall(number: String?, mode: BlockingAction) {
        dao.insert(
            BlockedCall(
                number = number ?: "Inconnu",
                timestamp = System.currentTimeMillis(),
                action = mode
            )
        )
    }

    private fun showNotification(number: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "blocked_calls"
        val channel = NotificationChannel(
            channelId, "Appels bloques", NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Appel bloque")
            .setContentText("Numero: $number")
            .setAutoCancel(true)
            .build()

        manager.notify(number.hashCode(), notification)
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/service/CallBlockerService.kt
git commit -m "feat: add CallBlockerService with contact lookup and blocking modes"
```

---

## Task 8: Theme Material 3 avec Dynamic Color

**Files:**
- Modify: `app/src/main/java/com/supernono/callblocker/ui/theme/Theme.kt`

**Step 1: Remplacer le theme par defaut**

```kotlin
package com.supernono.callblocker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun CallBlockerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context)
        else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) darkColorScheme() else lightColorScheme()
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/ui/theme/Theme.kt
git commit -m "feat: setup M3 theme with Dynamic Color (Material You)"
```

---

## Task 9: UI - MainScreen Composable

**Files:**
- Create: `app/src/main/java/com/supernono/callblocker/ui/MainScreen.kt`
- Create: `app/src/main/java/com/supernono/callblocker/ui/MainViewModel.kt`

**Step 1: Implementer le ViewModel**

```kotlin
package com.supernono.callblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.supernono.callblocker.data.AppDatabase
import com.supernono.callblocker.data.BlockedCall
import com.supernono.callblocker.data.BlockingAction
import com.supernono.callblocker.data.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)
    private val dao = AppDatabase.getInstance(application).blockedCallDao()

    val isBlockingEnabled = settings.isBlockingEnabled.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    val blockingMode = settings.blockingMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), BlockingAction.NOTIFY
    )

    val blockedCalls: Flow<List<BlockedCall>> = dao.getAll()

    val blockedCount = dao.getCount().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )

    fun setBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setBlockingEnabled(enabled) }
    }

    fun setBlockingMode(mode: BlockingAction) {
        viewModelScope.launch { settings.setBlockingMode(mode) }
    }
}
```

**Step 2: Implementer MainScreen**

```kotlin
package com.supernono.callblocker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.supernono.callblocker.data.BlockedCall
import com.supernono.callblocker.data.BlockingAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val enabled by viewModel.isBlockingEnabled.collectAsState()
    val mode by viewModel.blockingMode.collectAsState()
    val calls by viewModel.blockedCalls.collectAsState(initial = emptyList())
    val count by viewModel.blockedCount.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("CallBlocker") })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(Modifier.height(0.dp)) }

            item {
                StatusCard(
                    enabled = enabled,
                    blockedCount = count,
                    onToggle = viewModel::setBlockingEnabled
                )
            }

            item {
                ModeCard(
                    selectedMode = mode,
                    onModeSelected = viewModel::setBlockingMode
                )
            }

            if (calls.isNotEmpty()) {
                item {
                    Text(
                        "Appels bloques recents",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(calls) { call ->
                    BlockedCallItem(call)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatusCard(enabled: Boolean, blockedCount: Int, onToggle: (Boolean) -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column {
                    Text(
                        if (enabled) "Blocage actif" else "Blocage inactif",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "$blockedCount appel(s) bloque(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun ModeCard(selectedMode: BlockingAction, onModeSelected: (BlockingAction) -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                "Mode de blocage",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            BlockingAction.entries.forEach { action ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = action == selectedMode,
                            onClick = { onModeSelected(action) },
                            role = Role.RadioButton
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RadioButton(
                        selected = action == selectedMode,
                        onClick = null
                    )
                    Icon(
                        when (action) {
                            BlockingAction.SILENT -> Icons.Outlined.CallEnd
                            BlockingAction.NOTIFY -> Icons.Outlined.Notifications
                            BlockingAction.VOICEMAIL -> Icons.Outlined.Voicemail
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        when (action) {
                            BlockingAction.SILENT -> "Rejet silencieux"
                            BlockingAction.NOTIFY -> "Rejet + notification"
                            BlockingAction.VOICEMAIL -> "Messagerie vocale"
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockedCallItem(call: BlockedCall) {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(call.number) },
            supportingContent = {
                Column {
                    Text(dateFormat.format(Date(call.timestamp)))
                    Text(
                        when (call.action) {
                            BlockingAction.SILENT -> "Rejete silencieusement"
                            BlockingAction.NOTIFY -> "Rejete avec notification"
                            BlockingAction.VOICEMAIL -> "Envoye en messagerie"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.CallEnd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        )
    }
}
```

**Step 3: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/ui/MainViewModel.kt \
       app/src/main/java/com/supernono/callblocker/ui/MainScreen.kt
git commit -m "feat: add MainScreen UI with M3 components and MainViewModel"
```

---

## Task 10: MainActivity - Permissions et role CallScreening

**Files:**
- Modify: `app/src/main/java/com/supernono/callblocker/MainActivity.kt`

**Step 1: Remplacer le contenu de MainActivity**

```kotlin
package com.supernono.callblocker

import android.app.role.RoleManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.supernono.callblocker.ui.MainScreen
import com.supernono.callblocker.ui.theme.CallBlockerTheme

class MainActivity : ComponentActivity() {

    private val requestRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* Role accepted or denied */ }

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            requestCallScreeningRole()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestPermissions.launch(
            arrayOf(
                android.Manifest.permission.READ_CONTACTS,
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        )

        setContent {
            CallBlockerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen()
                }
            }
        }
    }

    private fun requestCallScreeningRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        ) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            requestRoleLauncher.launch(intent)
        }
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/supernono/callblocker/MainActivity.kt
git commit -m "feat: add permission requests and CallScreening role setup"
```

---

## Task 11: AndroidManifest

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`

**Step 1: Ajouter permissions et service**

Le manifest doit contenir :

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.READ_CONTACTS" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="CallBlocker"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.CallBlocker"
        tools:targetApi="35">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:theme="@style/Theme.CallBlocker">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".service.CallBlockerService"
            android:exported="true"
            android:permission="android.permission.BIND_SCREENING_SERVICE">
            <intent-filter>
                <action android:name="android.telecom.CallScreeningService" />
            </intent-filter>
        </service>

    </application>
</manifest>
```

**Step 2: Commit**

```bash
git add app/src/main/AndroidManifest.xml
git commit -m "feat: add manifest permissions and CallBlockerService declaration"
```

---

## Task 12: Build et test sur appareil

**Step 1: Build le projet**

Run: `cd /Users/supernono/CallBlocker && ./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 2: Installer sur le Pixel 9**

Run: `adb install app/build/outputs/apk/debug/app-debug.apk`
Expected: Success

**Step 3: Test manuel**

1. Ouvrir l'app -> verifier que les permissions sont demandees
2. Accepter READ_CONTACTS et POST_NOTIFICATIONS
3. Accepter le role "Call Screening"
4. Verifier l'UI : toggle, modes, historique vide
5. Tester avec un appel depuis un numero non-contact -> doit etre bloque
6. Verifier la notification si mode NOTIFY
7. Verifier que l'appel apparait dans l'historique

**Step 4: Commit final**

```bash
git add -A
git commit -m "feat: CallBlocker V1 complete - contact-based call blocking"
```
