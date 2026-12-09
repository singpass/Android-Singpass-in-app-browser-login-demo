package com.singpass.login.viewmodel

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.annotation.ColorInt
import androidx.browser.auth.AuthTabColorSchemeParams
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.singpass.login.model.AuthState
import com.singpass.login.model.LoginParams
import com.singpass.login.util.SingpassLoginDatastore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class SingpassLoginHeadlessActivityViewModel(val app: Application) : AndroidViewModel(app) {

    companion object {
        val browserBlackList = listOf(
            "com.microsoft.emmx",
//            "com.huawei.browser",
            "com.huawei.search",
            "com.huawei.hwsearch",
            "com.UCMobile.intl",
            "com.microsoft.bingintl"
        )
    }

    private val _authState = MutableStateFlow<AuthState>(AuthState.INITIAL)
    val authState: StateFlow<AuthState>
        get() = _authState

    private var singpassLoginParam: LoginParams? = null

    fun setAuthorizationParams(singpassLoginParam: LoginParams) {
        this.singpassLoginParam = singpassLoginParam
        viewModelScope.launch(Dispatchers.IO) {
            SingpassLoginDatastore.saveSingpassLoginParam(getApplication(), singpassLoginParam)
        }
    }

    fun getAuthorizationParams(): LoginParams? {
        return if (singpassLoginParam == null) {
            singpassLoginParam = SingpassLoginDatastore.getSingpassLoginParam(getApplication())
            singpassLoginParam
        } else singpassLoginParam
    }

    fun clearAuthorizationParams() {
        viewModelScope.launch(Dispatchers.IO) {
            SingpassLoginDatastore.clearDataStore(getApplication())
        }
    }

    var customTabColorSchemes: Pair<CustomTabColorSchemeParams, CustomTabColorSchemeParams> = internalCreateCustomTabColorSchemes()
    var authTabColorSchemes: Pair<AuthTabColorSchemeParams, AuthTabColorSchemeParams> = internalCreateAuthTabColorSchemes()

    private fun internalCreateCustomTabColorSchemes(
        @ColorInt appBarColor: Int? = null,
        @ColorInt appBarColorDark: Int? = null,
        @ColorInt navBarColor: Int? = null,
        @ColorInt navBarColorDark: Int? = null,
    ): Pair<CustomTabColorSchemeParams, CustomTabColorSchemeParams> {

        val customTabColorSchemeParams = CustomTabColorSchemeParams.Builder().apply {
            appBarColor?.run {
                setToolbarColor(this)
                Log.d("createCustomTabColorSchemes", "appbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
            navBarColor?.run {
                setNavigationBarColor(this)
                Log.d("createCustomTabColorSchemes", "navbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
        }.build()

        val darkCustomTabColorSchemeParams = CustomTabColorSchemeParams.Builder().apply {
            appBarColorDark?.run {
                setToolbarColor(this)
                Log.d("createCustomTabColorSchemes", "dark appbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
            navBarColorDark?.run {
                setNavigationBarColor(this)
                Log.d("createCustomTabColorSchemes", "dark navbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
        }.build()

        customTabColorSchemes = customTabColorSchemeParams to darkCustomTabColorSchemeParams
        return customTabColorSchemes
    }

    private fun internalCreateAuthTabColorSchemes(
        @ColorInt appBarColor: Int? = null,
        @ColorInt appBarColorDark: Int? = null,
        @ColorInt navBarColor: Int? = null,
        @ColorInt navBarColorDark: Int? = null
    ): Pair<AuthTabColorSchemeParams, AuthTabColorSchemeParams> {

        val authTabColorSchemeParams = AuthTabColorSchemeParams.Builder().apply {
            appBarColor?.run {
                setToolbarColor(this)
                Log.d("createCustomTabColorSchemes", "appbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
            navBarColor?.run {
                setNavigationBarColor(this)
                Log.d("createCustomTabColorSchemes", "navbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
        }.build()

        val darkAuthTabColorSchemeParams = AuthTabColorSchemeParams.Builder().apply {
            appBarColorDark?.run {
                setToolbarColor(this)
                Log.d("createCustomTabColorSchemes", "dark appbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
            navBarColorDark?.run {
                setNavigationBarColor(this)
                Log.d("createCustomTabColorSchemes", "dark navbar color: ${String.format("#%06X", (0xFFFFFF and this))}")
            }
        }.build()

        authTabColorSchemes = authTabColorSchemeParams to darkAuthTabColorSchemeParams
        return authTabColorSchemes
    }

    fun createCustomTabColorSchemes(loginParams: LoginParams?) {
        if (loginParams is LoginParams.SingpassFapiLoginParam) {
            customTabColorSchemes = internalCreateCustomTabColorSchemes(
                appBarColor = loginParams.customTabAppBarColor,
                appBarColorDark = loginParams.customTabAppBarColorDark,
                navBarColor = loginParams.customTabNavigationBarColor,
                navBarColorDark = loginParams.customTabNavigationBarColorDark
            )
        }
    }

    fun createAuthTabColorSchemes(loginParams: LoginParams?) {
        if (loginParams is LoginParams.SingpassFapiLoginParam) {
            authTabColorSchemes = internalCreateAuthTabColorSchemes(
                appBarColor = loginParams.customTabAppBarColor,
                appBarColorDark = loginParams.customTabAppBarColorDark,
                navBarColor = loginParams.customTabNavigationBarColor,
                navBarColorDark = loginParams.customTabNavigationBarColorDark
            )
        }
    }

    private fun getAuthTabBrowsers(): String? {
        // auth tab only works on > android 9, android 9 and below crashes
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null

        val isMotorolaDevice = Build.MANUFACTURER.lowercase() == "motorola"
        if (isMotorolaDevice) return null

        val activityIntent = Intent(Intent.ACTION_VIEW, "http://www.example.com".toUri())
        val packageManager = getApplication<Application>().packageManager
        val resolveInfos = packageManager.queryIntentActivities(activityIntent, PackageManager.MATCH_ALL)
        val defaultResolveInfo = packageManager.resolveActivity(activityIntent, PackageManager.MATCH_DEFAULT_ONLY)

        val packageNames = resolveInfos.map {
            Log.d("getAuthTabBrowsers, Browsers:", it.activityInfo.packageName)
            it.activityInfo.packageName
        }

        val filtered = packageNames.filter {
            val authTabSupported = CustomTabsClient.isAuthTabSupported(getApplication(), it)
            val customTabSupported = !CustomTabsClient.getPackageName(getApplication(), listOf(it)).isNullOrBlank()
            val isBlackListed = browserBlackList.contains(it)
            Log.d("getAuthTabBrowsers", "packageName: $it, customtab: $customTabSupported, authtab: $authTabSupported, blacklisted: $isBlackListed")
            customTabSupported && authTabSupported && !isBlackListed
        }

        if (filtered.isNotEmpty()) {
            Log.d("getAuthTabBrowsers, authtab supported:", filtered.joinToString(","))
        } else {
            Log.d("getAuthTabBrowsers, authtab supported:", "false")
        }

        return if (defaultResolveInfo != null) {
            filtered.find { it == defaultResolveInfo.activityInfo.packageName } ?: filtered.firstOrNull()
        } else {
            filtered.firstOrNull()
        }
    }

    private fun getCustomTabBrowser(): String? {
        val activityIntent = Intent(Intent.ACTION_VIEW, "http://www.example.com".toUri())
        val packageManager = getApplication<Application>().packageManager
        val resolveInfos = packageManager.queryIntentActivities(activityIntent, PackageManager.MATCH_ALL)
        val defaultPackageName = packageManager.resolveActivity(activityIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName

        val customTabPackages = resolveInfos
            .map { it.activityInfo.packageName }
            .distinct()
            .filterNot { browserBlackList.contains(it) }
            .filter { !CustomTabsClient.getPackageName(getApplication(), listOf(it)).isNullOrBlank() }

        return when {
            defaultPackageName != null && customTabPackages.contains(defaultPackageName) -> defaultPackageName
            customTabPackages.isNotEmpty() -> customTabPackages.first()
            else -> null
        }
    }

    fun startSingpassAuthorizationFlow() {

        if (_authState.value !is AuthState.INITIAL) {
            return
        }

        _authState.tryEmit(AuthState.STARTED)

        when (val loginParam = singpassLoginParam) {
            is LoginParams.SingpassFapiLoginParam -> {
                viewModelScope.launch(Dispatchers.IO) {

                    val authorizationEndpointUri = "https://stg-id.singpass.gov.sg/fapi/auth".toUri().buildUpon()
                        .appendQueryParameter("client_id", loginParam.clientId)
                        .appendQueryParameter("request_uri", loginParam.requestUri)
                        .build()

                    Log.d("startSingpassAuthorizationFlow", "SingpassFapiLoginParam: $authorizationEndpointUri")

                    val authTabPackageName: String? = getAuthTabBrowsers()

                    if (!authTabPackageName.isNullOrBlank()) {
                        Log.d("startSingpassAuthorizationFlow", "using auth tab ($authTabPackageName)")

                        val authTabIntent = AuthTabIntent.Builder().apply {
                            authTabColorSchemes.run {
                                setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, second)
                                setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_LIGHT, first)
                            }
                        }
                            .setEphemeralBrowsingEnabled(true)
                            .build().apply { intent.setPackage(authTabPackageName) }

                        val authTab = AuthState.AuthTab(
                            authTabIntent = authTabIntent,
                            authorizationEndpointUri = authorizationEndpointUri,
                            redirectUri = loginParam.redirectUri
                        )

                        _authState.tryEmit(authTab)
                    } else {
                        val customTabPackageName = getCustomTabBrowser()
                        if (!customTabPackageName.isNullOrBlank()) {
                            launchCustomTabFapiAuthorization(customTabPackageName, authorizationEndpointUri)
                        } else {
                            launchDefaultBrowserFapiAuthorization(authorizationEndpointUri)
                        }
                    }
                }
            }
            null -> _authState.tryEmit(AuthState.Error("Login params are missing!"))
        }
    }

    private fun launchCustomTabFapiAuthorization(browserPackage: String, authorizationEndpointUri: Uri) {
        Log.d("startSingpassAuthorizationFlow", "using custom tab ($browserPackage)")

        val customTabsIntent = CustomTabsIntent.Builder().apply {
            customTabColorSchemes.run {
                setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, second)
                setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_LIGHT, first)
            }
            setShowTitle(true)
            setStartAnimations(app, android.R.anim.slide_in_left, android.R.anim.fade_out)
            setExitAnimations(app, android.R.anim.fade_in, android.R.anim.slide_out_right)
            setEphemeralBrowsingEnabled(false)
        }.build().apply {
            intent.setPackage(browserPackage)
        }

        _authState.tryEmit(AuthState.CustomTab(customTabsIntent, authorizationEndpointUri))
    }

    private suspend fun launchDefaultBrowserFapiAuthorization(authorizationEndpointUri: Uri) {
        val browserIntent = Intent(Intent.ACTION_VIEW, authorizationEndpointUri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val canHandle = app.packageManager.resolveActivity(browserIntent, PackageManager.MATCH_DEFAULT_ONLY) != null ||
            app.packageManager.queryIntentActivities(browserIntent, PackageManager.MATCH_ALL).isNotEmpty()

        if (!canHandle) {
            _authState.tryEmit(AuthState.Error("No suitable web browser found!"))
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "No suitable web browser found!", Toast.LENGTH_SHORT).show()
            }
            return
        }

        Log.d("startSingpassAuthorizationFlow", "using default browser intent")
        _authState.tryEmit(AuthState.ExternalBrowser(browserIntent, authorizationEndpointUri))
    }

    fun consumeAuthEvents() {
        when (val value = _authState.value) {
            is AuthState.ExternalBrowser -> {
                _authState.tryEmit(
                    AuthState.ExternalBrowser(
                        browserIntent = value.browserIntent,
                        authorizationEndpointUri = value.authorizationEndpointUri,
                        consumed = true
                    )
                )
            }
            is AuthState.CustomTab -> {
                _authState.tryEmit(
                    AuthState.CustomTab(
                        customTabsIntent = value.customTabsIntent,
                        authorizationEndpointUri = value.authorizationEndpointUri,
                        consumed = true
                    )
                )
            }
            is AuthState.AuthTab -> {
                _authState.tryEmit(
                    AuthState.AuthTab(
                        authTabIntent = value.authTabIntent,
                        authorizationEndpointUri = value.authorizationEndpointUri,
                        redirectUri = value.redirectUri,
                        consumed = true
                    )
                )
            }
            else -> Unit
        }
    }
}
