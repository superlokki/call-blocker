# CallBlocker - Document de Design V1

## Objectif

Application Android personnelle pour Pixel 9 qui bloque les appels provenant de
numeros non enregistres dans les contacts. Les appels des contacts passent
normalement.

## Cible

- Appareil : Google Pixel 9
- Android : derniere version (API 35+)
- Utilisateur unique (usage personnel)

## Architecture

### Approche technique

**CallScreeningService** (API 29+) - API officielle de filtrage d'appels Android.
Le telephone doit definir l'app comme "app de filtrage d'appels par defaut" via une
popup systeme au premier lancement.

### Composants

```
MainActivity (Jetpack Compose + M3)
  |
  +-- CallBlockerService (extends CallScreeningService)
  |     +-- ContactsHelper (lookup contacts)
  |     +-- Room DB (log appels bloques)
  |     +-- DataStore (preferences)
  |
  +-- UI
        +-- MainScreen (toggle, mode selector, historique)
```

### Stack technique

| Couche | Technologie |
|--------|-------------|
| Langage | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Theme | Dynamic Color (Material You) |
| Stockage preferences | DataStore Preferences |
| Stockage historique | Room Database |
| Filtrage appels | CallScreeningService |
| Icones | Material Symbols (material-icons-extended) |

## UI - Material Design 3

### Ecran principal (MainScreen)

- **SmallTopAppBar** : titre "CallBlocker" (titleLarge, 22sp)
- **ElevatedCard** (Shape Large 16dp) : toggle activation avec M3 Switch
- **OutlinedCard** (Shape Medium 12dp) : selection du mode via RadioButton
  - Rejet silencieux
  - Rejet + notification
  - Envoi vers messagerie vocale
- **LazyColumn** : historique des appels bloques avec ListItem

### Tokens M3

| Element | Token |
|---------|-------|
| Couleur | Dynamic Color (wallpaper-based) |
| Fond | colorScheme.surface |
| Carte | ElevatedCard, Level 1 |
| Titre app | Typography.titleLarge (22sp) |
| Titres sections | Typography.titleSmall (14sp, Medium) |
| Texte principal | Typography.bodyLarge (16sp) |
| Texte secondaire | Typography.bodySmall (12sp) |
| Labels | Typography.labelSmall (11sp, Medium) |
| Switch / Radio | colorScheme.primary |
| Theme sombre | Suivi automatique du mode systeme |

## Permissions

| Permission | Raison | Type |
|------------|--------|------|
| READ_CONTACTS | Verifier si appelant est un contact | Runtime |
| POST_NOTIFICATIONS | Notification d'appel bloque | Runtime (API 33+) |
| Role CallScreening | App de filtrage par defaut | Popup systeme |

## Flux de donnees

1. Appel entrant detecte par `CallBlockerService.onScreenCall()`
2. Verification : blocage active ? Non -> laisser passer
3. Extraction du numero depuis `Call.Details`
4. `ContactsHelper.isContact(number)` : lookup dans les contacts
5. Contact trouve -> laisser passer
6. Contact non trouve -> appliquer le mode :
   - Silencieux : `rejectCall()` sans notification
   - Notification : `rejectCall()` + notification locale
   - Messagerie : `rejectCall()` avec redirection voicemail
7. Logger dans Room DB (numero, timestamp, action)

## Stockage

### DataStore Preferences
- `blocking_enabled` : Boolean (defaut: true)
- `blocking_mode` : String enum (SILENT | NOTIFY | VOICEMAIL, defaut: NOTIFY)

### Room Database - Table `blocked_calls`
| Colonne | Type | Description |
|---------|------|-------------|
| id | Long (PK, auto) | Identifiant unique |
| number | String | Numero de telephone |
| timestamp | Long | Epoch millis |
| action | String | SILENT / NOTIFY / VOICEMAIL |

## V2 (futur)

- Auto-decrocher + lecture d'un fichier audio personnalise (InCallService)
- Whitelist/blacklist manuelle en complement des contacts
