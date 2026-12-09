package sg.ndi.tokenprovider

import android.app.Application
import android.content.Context

/**
 * Holds an app-attestation token along with the HTTP header name under which it should be sent.
 */
data class AttestationToken(
    val headerName: String,
    val token: String,
) {
    fun toHeaderMap(): Map<String, String> = mapOf(headerName to token)
}

/**
 * Abstraction for obtaining app-attestation tokens (e.g. Firebase App Check or Huawei Safety Detect)
 * to attach to backend API calls.
 */
interface TokenProvider {

    /**
     * Performs one-time SDK initialization during [Application.onCreate].
     */
    fun initialize(application: Application, isDebug: Boolean)

    /**
     * Retrieves an attestation token to attach to an outgoing API request.
     */
    suspend fun getToken(context: Context): AttestationToken
}
