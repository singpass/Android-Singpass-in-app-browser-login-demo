# Singpass Login Android Library

This library provides a simplified and secure way to integrate **FAPI2** Singpass login into your Android application. It handles launching in-app browsers (Auth Tab and Custom Tabs) with a default browser fallback and manages HTTPS App Link redirects (including Huawei AppGallery Connect App Linking), ensuring compliance with **RFC8252** and the **FAPI2** standard.

## Table of Contents
1. [Key Features](#key-features)
2. [Getting Started](#getting-started)
3. [FAPI2 Flow Overview](#fapi2-flow-overview)
4. [Library Usage](#library-usage)
5. [Configuration](#configuration)
6. [Known Issues](#known-issues)
7. [FAQ & Troubleshooting](#faq--troubleshooting)

---

## Key Features
- **[Chrome Auth Tab Support](https://developer.chrome.com/docs/android/custom-tabs/guide-auth-tab)**: Primary flow on Android 10+ devices with an Auth Tab-capable browser, providing a trusted ephemeral browsing UI.
- **3-Tier Browser Fallback (No AppAuth)**: Automatically falls back from **Auth Tab** → **Custom Tabs** (`CustomTabsIntent`) → **Default Browser** (`ACTION_VIEW` intent) when Auth Tab or Custom Tabs are unavailable.
- **FAPI2 PAR Support**: Uses `LoginParams.SingpassFapiLoginParam` so authorization requests only expose `client_id` and `request_uri` in the browser URL.
- **Huawei App Linking Support**: Resolves incoming Huawei AppGallery Connect App Links via `AGConnectAppLinking` and supports a separate Huawei redirect path (`huawei_path`). See [Huawei-applinking.md](../Huawei-applinking.md) for full Huawei integration details.
- **Headless Activity**: Minimal impact on your app's UI structure; integrates via the AndroidX Activity Result API (`SingpassLoginActivityContract`).

---

## Getting Started

### 1. Add the Library Module
Ensure the `:login` module is included in your project's `settings.gradle` and added as a dependency in your app's `build.gradle`:

```gradle
dependencies {
    implementation(project(":login"))
}
```

### 2. Configure Redirect URI Placeholders
The library uses manifest placeholders to configure the HTTPS App Link redirect URIs (for both standard Android App Links and Huawei App Linking). Define these in `build.gradle`:

```gradle
android {
    defaultConfig {
        manifestPlaceholders["host"] = "your.redirect.host"          // e.g., "stg-app.singpass.gov.sg"
        manifestPlaceholders["path"] = "/your/redirect/path"         // e.g., "/rp/sample"
        manifestPlaceholders["huawei_path"] = "/your/huawei/path"    // e.g., "/rp/sample/huawei"
    }
}
```

---

## FAPI2 Flow Overview

Singpass FAPI2 uses **Pushed Authorization Requests (PAR)**:

1. Your app calls your RP backend to initiate login.
2. Your backend pushes all authorization parameters (`scope`, `nonce`, `state`, `code_challenge`, `redirect_uri`, `redirect_uri_https_type=app_claimed_https`, etc.) to the Singpass PAR endpoint.
3. Singpass returns a `request_uri`.
4. Your app passes `clientId`, `requestUri`, and `redirectUri` to the `:login` library via `LoginParams.SingpassFapiLoginParam`.
5. The library launches the authorization URL (`https://stg-id.singpass.gov.sg/fapi/auth?client_id=...&request_uri=...`) using Auth Tab, Custom Tabs, or the default browser, and returns the resulting `code` and `state` once Singpass redirects back to your app.

---

## Library Usage

The library simplifies integration using `SingpassLoginActivityContract`.

### 1. Register the Launcher
In your Activity or Fragment:

```kotlin
val singpassLoginLauncher = registerForActivityResult(SingpassLoginActivityContract()) { result ->
    if (!result.error.isNullOrBlank()) {
        // Handle error
        Toast.makeText(context, "Login Failed: ${result.error}", Toast.LENGTH_LONG).show()
    } else {
        // Successful login
        val code = result.code
        val state = result.state
        // Relay code and state to your RP Backend
        viewModel.sendAuthCodeToBackend(code = code, state = state)
    }
}
```

### 2. Launch the FAPI2 Login Flow
```kotlin
val fapiParams = LoginParams.SingpassFapiLoginParam(
    clientId = "YOUR_CLIENT_ID",
    requestUri = "urn:ietf:params:oauth:request_uri:YOUR_UNIQUE_REQUEST_URI",
    redirectUri = "https://your.redirect.host/your/redirect/path".toUri(),
    state = "OPTIONAL_PAR_STATE"
)
singpassLoginLauncher.launch(fapiParams)
```

---

## Configuration

### Customizing the UI
You can customize the toolbar and navigation bar colors for Auth Tab and Custom Tabs:

```kotlin
val params = LoginParams.SingpassFapiLoginParam(
    clientId = "YOUR_CLIENT_ID",
    requestUri = "urn:ietf:params:oauth:request_uri:YOUR_UNIQUE_REQUEST_URI",
    redirectUri = "https://your.redirect.host/your/redirect/path".toUri(),
    customTabAppBarColor = Color.RED,
    customTabAppBarColorDark = Color.DKGRAY,
    customTabNavigationBarColor = Color.RED,
    customTabNavigationBarColorDark = Color.DKGRAY
)
```

### Browser Selection & Denylist
The library selects the browser in the following order:
1. **Auth Tab**: Non-blacklisted browser supporting both Custom Tabs and Auth Tab (Android 10+, excluding Motorola devices).
2. **Custom Tabs**: Non-blacklisted browser supporting Custom Tabs (preferring the user's default browser if eligible).
3. **Default Browser Intent**: Standard `ACTION_VIEW` + `CATEGORY_BROWSABLE` intent if no eligible Auth Tab or Custom Tabs browser is found.

Known problematic browsers (such as Microsoft Edge, UC Browser, and search wrapper apps) are excluded from Auth Tab / Custom Tabs selection via `browserBlackList` in `SingpassLoginHeadlessActivityViewModel`.

### Debug Logging
In debug builds (`BuildConfig.DEBUG`), the library logs the exact authorization URL right before launching the browser under the Logcat tag `SingpassAuthUrl`.

---

## Known Issues

- **Microsoft Edge App Linking Bug**: As of May 2023, `Microsoft Edge v113.0.1774.63` and certain versions have shown issues with app linking where the fallback URL is opened mistakenly during Singpass app launch. Microsoft Edge (`com.microsoft.emmx`) is excluded via `browserBlackList`.
  <br><br>
  <img src="../edge_browser_issue.gif" alt="Edge browser issue" width="300px" height="480px"></img>
  <br><br>
- **Samsung Internet Browser Redirect Issue**: As of June 2023, `Samsung Internet Browser v21.0.0.41` has an issue where custom tabs may close prematurely when launching the Singpass app.
  <br><br>
  <img src="../samsung_internet_browser_issue.gif" alt="Samsung browser issue" width="300px" height="480px"></img>

---

## FAQ & Troubleshooting

- **Why use this library instead of a WebView?**
  WebViews are strictly prohibited for Singpass login due to security risks defined in [RFC8252](https://www.rfc-editor.org/rfc/rfc8252). This library uses external user-agents (Auth Tab, Custom Tabs, or the default browser) as mandated.

- **How does the redirect return to my app?**
  `SingpassLoginHeadlessActivity` receives the HTTPS App Link (via `.AuthTabActivityAlias` and `.HuaweiAuthTabActivityAlias`), resolves Huawei AGC App Links if needed, extracts `code` and `state`, and returns them via `SingpassLoginActivityContract`. Ensure your `manifestPlaceholders` match the `redirect_uri` registered with Singpass.

- **What if the device doesn't support Auth Tab or Custom Tabs?**
  The library automatically falls back to launching the device's default browser via an `ACTION_VIEW` intent and completes the FAPI2 login flow once the browser redirects back to `SingpassLoginHeadlessActivity`.

---

*RP stands for **Relying Party** (Your App/Backend). For more details on the Singpass ecosystem, visit the official developer documentation.*
