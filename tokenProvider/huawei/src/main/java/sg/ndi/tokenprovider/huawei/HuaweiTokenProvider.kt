package sg.ndi.tokenprovider.huawei

import android.app.Application
import android.content.Context
import android.util.Log
import com.huawei.agconnect.AGConnectOptionsBuilder
import com.huawei.hms.support.api.entity.safetydetect.SysIntegrityRequest
import com.huawei.hms.support.api.safetydetect.SafetyDetect
import kotlinx.coroutines.suspendCancellableCoroutine
import sg.ndi.tokenprovider.AttestationToken
import sg.ndi.tokenprovider.TokenProvider
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HuaweiTokenProvider : TokenProvider {

    @Volatile
    private var appId: String? = null

    @Volatile
    private var isDebug: Boolean = false

    private val secureRandom = SecureRandom()

    override fun initialize(application: Application, isDebug: Boolean) {
        this.isDebug = isDebug
        appId = resolveAppId(application)
    }

    override suspend fun getToken(context: Context): AttestationToken {
        val resolvedAppId = appId ?: resolveAppId(context).also { appId = it }
        require(resolvedAppId.isNotBlank()) {
            "Huawei AppGallery Connect app_id not found in agconnect-services.json"
        }

        val nonce = ByteArray(NONCE_BYTE_LENGTH).also(secureRandom::nextBytes)
        val request = SysIntegrityRequest().apply {
            this.appId = resolvedAppId
            this.nonce = nonce
            this.alg = SIGNATURE_ALGORITHM
        }

        return suspendCancellableCoroutine { continuation ->
            SafetyDetect.getClient(context.applicationContext)
                .sysIntegrity(request)
                .addOnSuccessListener { response ->
                    val jws = response.result
                    if (jws.isNullOrBlank()) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IllegalStateException("Huawei Safety Detect returned an empty JWS token"),
                            )
                        }
                    } else {
                        if (isDebug) {
                            logToken(jws)
                        }
                        if (continuation.isActive) {
                            continuation.resume(
                                AttestationToken(
                                    headerName = HEADER_NAME,
                                    token = jws,
                                ),
                            )
                        }
                    }
                }
                .addOnFailureListener { exception ->
                    if (isDebug) {
                        Log.e(TAG, "Failed to obtain Huawei Safety Detect token", exception)
                    }
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
    }

    private fun logToken(jws: String) {
        if (jws.length <= MAX_LOG_CHUNK_SIZE) {
            Log.d(TAG, "Huawei Safety Detect token: $jws")
            return
        }
        val chunks = jws.chunked(MAX_LOG_CHUNK_SIZE)
        chunks.forEachIndexed { index, chunk ->
            Log.d(TAG, "Huawei Safety Detect token [${index + 1}/${chunks.size}]: $chunk")
        }
    }

    private fun resolveAppId(context: Context): String {
        return AGConnectOptionsBuilder()
            .build(context.applicationContext)
            .getString("client/app_id")
            .orEmpty()
    }

    companion object {
        const val HEADER_NAME = "X-Huawei-SafetyDetect"
        private const val TAG = "HuaweiTokenProvider"
        private const val NONCE_BYTE_LENGTH = 24
        private const val SIGNATURE_ALGORITHM = "PS256"
        private const val MAX_LOG_CHUNK_SIZE = 3500
    }
}
