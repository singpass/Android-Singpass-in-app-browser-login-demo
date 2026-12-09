package sg.ndi.sample.model

import kotlinx.serialization.Serializable

@Serializable
sealed class SessionParametersResponse {

    @Serializable
    data class FapiPkceSessionParametersResponse(
        val state: String,
        val nonce: String,
        val requestUri: String,
        val expiresIn: Int,
        val authType: AUTH_TYPE? = AUTH_TYPE.SINGPASS,
    ) : SessionParametersResponse() {
        companion object {
            fun createInstance(
                fapiPkceSessionParametersResponse: FapiPkceSessionParametersResponse?,
                authType: AUTH_TYPE,
            ): FapiPkceSessionParametersResponse? {

                if (fapiPkceSessionParametersResponse == null) return null

                return FapiPkceSessionParametersResponse(
                    state = fapiPkceSessionParametersResponse.state,
                    nonce = fapiPkceSessionParametersResponse.nonce,
                    authType = authType,
                    requestUri = fapiPkceSessionParametersResponse.requestUri,
                    expiresIn = fapiPkceSessionParametersResponse.expiresIn
                )
            }
        }
    }
}
