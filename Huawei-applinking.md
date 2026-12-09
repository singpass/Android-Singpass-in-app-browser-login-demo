# Integrating Huawei App Linking

## Overview

Singpass FAPI2 login requires HTTPS `redirect_uri` callbacks (Android App Links). On Huawei devices without Google Mobile Services (GMS), **Huawei Browser does not honor standard Android App Links (`assetlinks.json`) verification**, causing the OAuth redirect (`https://<host><path>?code=...&state=...`) to remain inside the browser as a web page instead of returning to the app.

Integrating the **Huawei AppGallery Connect (AGC) App Linking SDK** resolves this by intercepting the redirect through AGC App Linking and delivering the resolved deep link (including `code` and `state`) back to the app, while keeping standard Android App Links working for Chrome and other non-Huawei browsers.

---

## Prerequisites

Before following the Android integration steps below, ensure the AppGallery Connect (AGC) console setup from the earlier section is complete:

- An Android app matching your `applicationId` (e.g., `sg.ndi.sample`) is created in AppGallery Connect.
- SHA-256 signing certificate fingerprints (debug, release, and AppGallery App Signing if enabled) are registered in AGC.
- **App Linking** is enabled in AGC and your URL prefix / redirect domain is configured.
- `agconnect-services.json` has been downloaded from AGC and placed in `app/agconnect-services.json`.

---

## 1. Gradle & Repository Configuration

### 1.1 Add the Huawei Maven Repository

In `settings.gradle`, add `https://developer.huawei.com/repo/` to both `pluginManagement` and `dependencyResolutionManagement`:

```groovy
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven {
            url "https://developer.huawei.com/repo/"
            content {
                includeGroup("com.huawei.agconnect")
            }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url 'https://developer.huawei.com/repo/' }
    }
}
```

### 1.2 Declare AGC Dependencies in the Version Catalog

In `gradle/libs.versions.toml`, declare the AGC Gradle plugin and App Linking SDK:

```toml
[versions]
agp = "9.5.3"
agcp = "1.9.5.302"
huaweiAgconnect = "1.9.5.302"

[libraries]
huawei-agcp = { module = "com.huawei.agconnect:agcp", version.ref = "agcp" }
huawei-agconnect-applinking = { module = "com.huawei.agconnect:agconnect-applinking", version.ref = "huaweiAgconnect" }
```

> **Note:** `com.huawei.agconnect:agcp` (>= 1.9.3) inspects the `libs` version catalog for the `agp` version entry. Keep `agp` defined in `[versions]`.

### 1.3 Load the AGC Plugin on the Buildscript Classpath

Because `com.huawei.agconnect:agcp` does not publish a Gradle plugin marker, load it in the root `build.gradle` `buildscript` block and exclude its bundled legacy AGP dependency:

```groovy
buildscript {
    repositories {
        google()
        mavenCentral()
        maven {
            url "https://developer.huawei.com/repo/"
            content {
                includeGroup("com.huawei.agconnect")
            }
        }
    }

    dependencies {
        classpath(libs.huawei.agcp) {
            // agcp pulls in an older AGP; use the AGP version declared in plugins {} instead
            exclude group: "com.android.tools.build", module: "gradle"
        }
    }
}
```

### 1.4 Apply the Plugin and Add the SDK Dependency

In `app/build.gradle`, apply the `com.huawei.agconnect` plugin when `agconnect-services.json` is present and add the App Linking SDK:

```groovy
if (file("agconnect-services.json").exists()) {
    apply plugin: 'com.huawei.agconnect'
} else {
    logger.warn("app/agconnect-services.json not found - Huawei App Linking will not be initialised.")
}

dependencies {
    implementation(libs.huawei.agconnect.applinking)
}
```

In `login/build.gradle`, add the App Linking SDK dependency and define the manifest placeholders for both the default redirect path and the Huawei redirect path:

```groovy
android {
    defaultConfig {
        manifestPlaceholders["host"] = "stg-app.singpass.gov.sg"
        manifestPlaceholders["path"] = "/rp/sample"
        manifestPlaceholders["huawei_path"] = "/rp/sample/huawei"
    }
}

dependencies {
    implementation(libs.huawei.agconnect.applinking)
}
```

---

## 2. Manifest & Redirect URI Configuration

### 2.1 Register HTTPS Intent Filters

In `login/src/main/AndroidManifest.xml`, declare `<intent-filter>` entries with `android:autoVerify="true"` for both the standard redirect path (`${path}`) and the Huawei redirect path (`${huawei_path}`), routing both to `SingpassLoginHeadlessActivity`:

```xml
<activity
    android:name=".activity.SingpassLoginHeadlessActivity"
    android:theme="@style/Theme.Transparent" />

<activity-alias
    android:name=".AuthTabActivityAlias"
    android:exported="true"
    android:label="@string/app_name"
    android:targetActivity=".activity.SingpassLoginHeadlessActivity">

    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data
            android:host="${host}"
            android:path="${path}"
            android:scheme="https" />
    </intent-filter>

    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data
            android:host="${host}"
            android:path="${path}/"
            android:scheme="https" />
    </intent-filter>
</activity-alias>

<activity-alias
    android:name=".HuaweiAuthTabActivityAlias"
    android:exported="true"
    android:label="@string/app_name"
    android:targetActivity=".activity.SingpassLoginHeadlessActivity">

    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data
            android:host="${host}"
            android:path="${huawei_path}"
            android:scheme="https" />
    </intent-filter>

    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data
            android:host="${host}"
            android:path="${huawei_path}/"
            android:scheme="https" />
    </intent-filter>
</activity-alias>
```

### 2.2 Select the Huawei Redirect URI by Build Flavor

Define the Huawei redirect URI in `app/src/main/res/values/strings.xml`:

```xml
<string name="redirect_uri">https://stg-app.singpass.gov.sg/rp/sample</string>
<string name="huawei_redirect_uri">https://stg-app.singpass.gov.sg/rp/sample/huawei</string>
```

In `MainActivityViewModel`, select the redirect URI according to `BuildConfig.FLAVOR` so the `huawei` build variant sends `huawei_redirect_uri` in both the authorization launch parameters and the backend token exchange (`postFAPIAuthCode`):

```kotlin
private val redirectUri: String
    get() = app.getString(
        if (BuildConfig.FLAVOR == "huawei") {
            R.string.huawei_redirect_uri
        } else {
            R.string.redirect_uri
        }
    )
```

---

## 3. Handling Browser Launch & Redirect Resolution

### 3.1 Browser Selection Fallback

In `SingpassLoginHeadlessActivityViewModel`, FAPI2 authorization URLs (`https://stg-id.singpass.gov.sg/fapi/auth?client_id=...&request_uri=...`) are launched using a three-tier fallback:

1. **Auth Tab** (`AuthTabIntent`) — used when a supported, non-blacklisted browser supports Auth Tab (Android 10+).
2. **Custom Tabs** (`CustomTabsIntent`) — used when a supported browser provides a Custom Tabs service (including Huawei Browser when not blacklisted).
3. **Default Browser Intent** (`Intent(Intent.ACTION_VIEW, uri)`) — used when neither Auth Tab nor Custom Tabs is available on the device.

### 3.2 Resolving Incoming App Links

When the browser redirects back to the app, `SingpassLoginHeadlessActivity.onCreate()` checks the incoming `ACTION_VIEW` intent before starting a new login flow:

1. **Direct HTTPS redirect (`checkIfIntentIsAuthTab`)**: If `intent.data` already has the expected redirect URI host (e.g., `stg-app.singpass.gov.sg`), it extracts `code` and `state` directly via `handleAuthTabUri(data, fromOnCreate = true)`.
2. **AGC App Linking resolution (`resolveHuaweiAppLinkIfNeeded`)**: For AGC App Linking URLs (e.g., `https://<prefix>.dra.agconnect.link/...`), it calls `AGConnectAppLinking.getInstance().getAppLinking(this)` asynchronously:

```kotlin
AGConnectAppLinking.getInstance().getAppLinking(this)
    .addOnSuccessListener { resolvedLinkData ->
        val deepLink = resolvedLinkData?.deepLink ?: rawUri
        if (deepLink != null) {
            handleAuthTabUri(deepLink, fromOnCreate = true)
        } else {
            finishWithError("App Linking deep link is null!")
        }
    }
    .addOnFailureListener { e ->
        rawUri?.let { handleAuthTabUri(it, fromOnCreate = true) }
            ?: finishWithError(e.message ?: "App Linking failed!")
    }
```

3. **Returning `code` and `state` to the caller**:
   - `handleAuthTabUri(..., fromOnCreate = true)` stores `(code, state)` in `SingpassLoginDatastore.authCodeStateMemoryStore` and finishes the redirect instance of `SingpassLoginHeadlessActivity`.
   - When the original `SingpassLoginHeadlessActivity` resumes (`onResume()`), it reads `(code, state)` from `SingpassLoginDatastore.getMemoryCodeState()` and returns `SingpassLoginResult(state, code)` to the calling activity via `ActivityResultLauncher`.

---

## 4. ProGuard / R8 Keep Rules

Include Huawei AGC and HMS keep rules in `login/consumer-rules.pro` so R8 does not strip App Linking SDK classes in minified release builds:

```proguard
-keepattributes *Annotation*
-keepattributes Exceptions
-keepattributes InnerClasses
-keepattributes Signature
-keep class com.huawei.hianalytics.** { *; }
-keep class com.huawei.updatesdk.** { *; }
-keep class com.huawei.hms.** { *; }
-keep class com.huawei.agconnect.** { *; }
-dontwarn com.huawei.**
```

---

## 5. Verification & Troubleshooting

### Verifying the Integration

1. Build and install the `huawei` variant (`./gradlew :app:assembleHuaweiDebug` or `assembleHuaweiRelease`) on a Huawei device.
2. Start a FAPI2 Singpass login or open an AGC long link carrying `deeplink` and `android_deeplink` pointing to `https://<host><huawei_path>?code=...&state=...` (see `applink-test/index.html`).
3. Inspect Logcat:
   - `SingpassAuthUrl`: Confirms the authorization URL and launch mode (`AuthTab`, `CustomTab`, or `Default Browser`).
   - `HuaweiAppLinking`: Logs `raw uri = ...` and `resolved deep link = ...` when AGC resolves the link.
   - `handleAuthTabUri`: Logs `finishWithSuccess: code:..., state:...` once `code` and `state` are extracted.

### Common Issues

| Symptom | Likely Cause & Fix |
|---|---|
| Huawei Browser stays on the redirect web page and does not open the app | The redirect host/path does not match `<data>` in `login/src/main/AndroidManifest.xml`, the AGC App Linking URL prefix is not configured, or the app's SHA-256 fingerprint is missing in AGC. |
| Logcat shows `App Linking unavailable` or `getAppLinking failed` | `app/agconnect-services.json` is missing, outdated, or does not match `applicationId` (`sg.ndi.sample`). |
| Works in debug/sideloaded builds but fails when installed from AppGallery | The AppGallery App Signing SHA-256 fingerprint has not been added in AGC. |
| Redirect does not open the app after upgrading over an older build | Check `adb shell dumpsys package <applicationId>` for disabled `<activity-alias>` entries from earlier builds; perform a clean uninstall/reinstall. |
| Chrome / non-Huawei browsers stop redirecting to the app | Ensure `https://<host>/.well-known/assetlinks.json` is still hosted and up to date for standard Android App Links. |
