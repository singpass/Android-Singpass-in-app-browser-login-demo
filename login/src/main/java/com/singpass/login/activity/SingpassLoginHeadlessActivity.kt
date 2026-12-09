package com.singpass.login.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.browser.auth.AuthTabIntent
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.huawei.agconnect.applinking.AGConnectAppLinking
import com.singpass.login.BuildConfig
import com.singpass.login.model.AuthState
import com.singpass.login.model.LoginParams
import com.singpass.login.model.SingpassLoginResult
import com.singpass.login.util.SingpassLoginDatastore
import com.singpass.login.viewmodel.SingpassLoginHeadlessActivityViewModel
import kotlinx.coroutines.launch

class SingpassLoginHeadlessActivity : ComponentActivity() {

    private val viewModel: SingpassLoginHeadlessActivityViewModel by viewModels()

    private lateinit var authTabActivityLauncher: ActivityResultLauncher<Intent>

    private var isResolvingHuaweiAppLink = false
    private var hasLaunchedBrowser = false

    private fun checkIfIntentIsAuthTab(): Boolean {

        val redirectUriHost = when (val params = viewModel.getAuthorizationParams()) {
            is LoginParams.SingpassFapiLoginParam -> params.redirectUri.host
            null -> null
        }

        if (intent != null && !redirectUriHost.isNullOrBlank()) {
            val data = intent.data ?: return false
            val host = data.host ?: return false
            if (host.startsWith(redirectUriHost)) {
                handleAuthTabUri(data, true)
                return true
            }
        }
        return false
    }

    /**
     * Huawei Browser does not honour Android App Links verification, so https redirects are
     * delivered through Huawei AppGallery Connect App Linking instead. Resolve the link with the
     * App Linking SDK and use the resolved deep link (falling back to the raw intent data).
     *
     * @return true if the intent is a VIEW redirect that is being resolved asynchronously.
     */
    private fun resolveHuaweiAppLinkIfNeeded(): Boolean {
        val currentIntent = intent ?: return false
        if (currentIntent.action != Intent.ACTION_VIEW || currentIntent.data == null) return false
        if (currentIntent.hasExtra(SINGPASS_LOGIN_PARAM)) return false

        isResolvingHuaweiAppLink = true
        val rawUri = currentIntent.data

        try {
            AGConnectAppLinking.getInstance().getAppLinking(this)
                .addOnSuccessListener { resolvedLinkData ->

                    Log.d("HuaweiAppLinking", "raw uri = $rawUri")

                    val deepLink = resolvedLinkData?.deepLink ?: rawUri
                    Log.d("HuaweiAppLinking", "resolved deep link = $deepLink")
                    if (deepLink != null) {
                        handleAuthTabUri(deepLink, true)
                    } else {
                        finishWithError("App Linking deep link is null!")
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("HuaweiAppLinking", "getAppLinking failed", e)
                    rawUri?.let { handleAuthTabUri(it, true) }
                        ?: finishWithError(e.message ?: "App Linking failed!")
                }
        } catch (e: Exception) {
            // AGConnect not initialised (e.g. agconnect-services.json missing) - use raw uri.
            Log.e("HuaweiAppLinking", "App Linking unavailable", e)
            rawUri?.let { handleAuthTabUri(it, true) }
                ?: finishWithError(e.message ?: "App Linking unavailable!")
        }
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.enableEdgeToEdge(window)
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { v, insets -> insets }

        if (checkIfIntentIsAuthTab() || resolveHuaweiAppLinkIfNeeded()) {
            // Redirect handled directly or being resolved asynchronously via Huawei App Linking.
            return
        }

        hasLaunchedBrowser = savedInstanceState?.getBoolean(KEY_HAS_LAUNCHED_BROWSER, false) ?: false

        createAuthTabActivityResultLauncher()

        val singpassLoginParams = IntentCompat.getParcelableExtra(intent, SINGPASS_LOGIN_PARAM, LoginParams::class.java)

        viewModel.createCustomTabColorSchemes(singpassLoginParams)
        viewModel.createAuthTabColorSchemes(singpassLoginParams)

        if (singpassLoginParams == null) {
            finishWithError("Invalid params")
        } else {
            viewModel.setAuthorizationParams(singpassLoginParams)

            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    viewModel.authState.collect {
                        when (it) {
                            is AuthState.ExternalBrowser if (!it.consumed) -> {
                                viewModel.consumeAuthEvents()
                                if (BuildConfig.DEBUG) {
                                    Log.d("SingpassAuthUrl", "Launching Default Browser URL: ${it.authorizationEndpointUri}")
                                }
                                try {
                                    hasLaunchedBrowser = true
                                    startActivity(it.browserIntent)
                                } catch (_: ActivityNotFoundException) {
                                    hasLaunchedBrowser = false
                                    finishWithError("No suitable web browser found!")
                                }
                            }
                            is AuthState.CustomTab if (!it.consumed) -> {
                                viewModel.consumeAuthEvents()
                                if (BuildConfig.DEBUG) {
                                    Log.d("SingpassAuthUrl", "Launching CustomTab URL: ${it.authorizationEndpointUri}")
                                }
                                try {
                                    hasLaunchedBrowser = true
                                    it.customTabsIntent.launchUrl(this@SingpassLoginHeadlessActivity, it.authorizationEndpointUri)
                                } catch (_: ActivityNotFoundException) {
                                    hasLaunchedBrowser = false
                                    finishWithError("No suitable web browser found!")
                                }
                            }
                            is AuthState.AuthTab if (!it.consumed) -> {
                                viewModel.consumeAuthEvents()
                                if (BuildConfig.DEBUG) {
                                    Log.d("SingpassAuthUrl", "Launching AuthTab URL: ${it.authorizationEndpointUri}")
                                }
                                it.authTabIntent.launch(
                                    authTabActivityLauncher,
                                    it.authorizationEndpointUri,
                                    it.redirectUri.host ?: "",
                                    it.redirectUri.path ?: ""
                                )
                            }
                            is AuthState.Error -> finishWithError(it.error)
                            AuthState.INITIAL -> Unit
                            AuthState.STARTED -> Unit
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_HAS_LAUNCHED_BROWSER, hasLaunchedBrowser)
    }

    override fun onResume() {
        super.onResume()
        if (hasLaunchedBrowser) {
            hasLaunchedBrowser = false
            val codeState = SingpassLoginDatastore.getMemoryCodeState()
            if (codeState != null) {
                finishWithSuccess(state = codeState.second, code = codeState.first)
            } else {
                finishWithError("User cancelled!")
            }
        }
    }

    private fun createAuthTabActivityResultLauncher() {
        authTabActivityLauncher = AuthTabIntent.registerActivityResultLauncher(this) { authResult ->
            when (authResult.resultCode) {
                AuthTabIntent.RESULT_OK -> {
                    val uri = authResult.resultUri
                    if (uri == null) {
                        finishWithError("redirect Uri is null!")
                        return@registerActivityResultLauncher
                    }
                    handleAuthTabUri(uri)
                }
                AuthTabIntent.RESULT_VERIFICATION_TIMED_OUT -> {
                    finishWithError("Timeout!")
                }
                AuthTabIntent.RESULT_CANCELED -> {
                    finishWithError("User cancelled!")
                }
                AuthTabIntent.RESULT_UNKNOWN_CODE -> {
                    finishWithError("Unknown error!")
                }
                AuthTabIntent.RESULT_VERIFICATION_FAILED -> {
                    finishWithError("Verification failed!")
                }
                else -> {
                    finishWithError("Unknown result code (${authResult.resultCode})!")
                }
            }
        }
    }

    private fun finishWithError(error: String) {
        val resultIntent = Intent().apply {
            putExtra(SINGPASS_AUTH_RESULT, SingpassLoginResult.createErrorObject(error))
        }
        viewModel.clearAuthorizationParams()
        setResult(RESULT_CANCELED, resultIntent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d("onDestroy", this::class.java.simpleName)
    }

    private fun finishWithSuccess(state: String, code: String) {
        val resultIntent = Intent().apply {
            putExtra(SINGPASS_AUTH_RESULT, SingpassLoginResult(state = state, code = code))
        }

        Log.d("finishWithSuccess", "${resultIntent.hashCode()}")

        viewModel.clearAuthorizationParams()
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    override fun onStart() {
        super.onStart()
        if (isResolvingHuaweiAppLink || hasLaunchedBrowser) return
        viewModel.startSingpassAuthorizationFlow()
    }

    private fun handleAuthTabUri(uri: Uri, fromOnCreate: Boolean = false) {
        val code = uri.getQueryParameter("code")

        if (code.isNullOrBlank()) {
            Log.d("handleAuthTabUri", "code is missing!")
            finishWithError("code is missing!")
            return
        }

        val state = uri.getQueryParameter("state")

        if (state.isNullOrBlank()) {
            Log.d("handleAuthTabUri", "state is missing!")
            finishWithError("state is missing!")
            return
        }

        if (fromOnCreate) {
            SingpassLoginDatastore.authCodeStateMemoryStore = code to state
        }

        Log.d("handleAuthTabUri", "finishWithSuccess: code:$code, state:$state")

        finishWithSuccess(
            state = state,
            code = code
        )
    }

    companion object {
        const val SINGPASS_LOGIN_PARAM = "singpass_login_param"
        const val SINGPASS_AUTH_RESULT = "singpass_auth_result"
        private const val KEY_HAS_LAUNCHED_BROWSER = "has_launched_browser"
    }
}
