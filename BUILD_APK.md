# Compilation Android Gradle & GitHub Actions (IKA IA)

## Compilation locale (Gradle)

Prérequis : **JDK 21 (Temurin)** et **Android SDK** (`compileSdk 37` / `minSdk 24`).

```bash
# 1. Lancer les tests unitaires
./gradlew :app:testDebugUnitTest

# 2. Générer l'APK de debug (installable directement sur Android)
./gradlew :app:assembleDebug
```

APK généré : `app/build/outputs/apk/debug/app-debug.apk`

Pour générer un **APK Release signé** localement :

```bash
KEYSTORE_PATH=/chemin/vers/my-upload-key.jks \
STORE_PASSWORD=*** \
KEY_PASSWORD=*** \
./gradlew :app:assembleRelease
```

APK généré : `app/build/outputs/apk/release/app-release.apk`

## Workflow GitHub Actions

Le fichier `.github/workflows/build-apk.yml` s'exécute automatiquement :
- à chaque `push` ou `pull_request` sur `main` ou `master` ;
- manuellement depuis l'onglet **Actions** → **Build Android APK (IKA IA)** → **Run workflow**.

### Télécharger l'APK généré
1. Ouvrez votre dépôt GitHub → onglet **Actions**.
2. Cliquez sur la dernière exécution réussie de **Build Android APK (IKA IA)**.
3. Dans la section **Artifacts**, téléchargez **`ika-ia-debug-apk`** (puis décompressez le `.zip` pour obtenir `app-debug.apk`).

### Secrets GitHub optionnels (aucune clé n'est codée en dur)
Dans **Settings → Secrets and variables → Actions** :
- `DEBUG_KEYSTORE_BASE64` : keystore debug encodé en base64 (pour conserver la même empreinte SHA-1/SHA-256 Firebase). À défaut, le workflow utilise `debug.keystore.base64` ou génère un keystore temporaire.
- `GOOGLE_SERVICES_JSON` : contenu complet de `app/google-services.json` s'il n'est pas versionné dans le dépôt.
- Pour un **APK Release signé** (`ika-ia-release-apk`) : `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD` et `KEY_PASSWORD` (alias de clé : `upload`).

> **Note Firebase App Check** : sur un APK debug installé hors d'AI Studio, les appels Gemini nécessitent une attestation App Check valide (jeton debug enregistré dans Firebase, ou build Release signé avec reCAPTCHA).
