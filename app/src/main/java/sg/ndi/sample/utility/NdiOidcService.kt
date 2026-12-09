package sg.ndi.sample.utility

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.HeaderMap
import retrofit2.http.POST
import retrofit2.http.Query
import sg.ndi.sample.model.AUTH_TYPE
import sg.ndi.sample.model.PostAuthCodeResponse
import sg.ndi.sample.model.SessionParametersResponse

interface NdiOidcService {

    @GET("/rpSampleFapiGenerateRequestUri")
    suspend fun getFAPIRequestUri(
        @HeaderMap attestationHeaders: Map<String, String>,
        @Query("authType") authType: AUTH_TYPE = AUTH_TYPE.SINGPASS
    ): Response<SessionParametersResponse.FapiPkceSessionParametersResponse>

    @POST("/rpSampleFapiReceiveAuthCode")
    @FormUrlEncoded
    suspend fun postFAPIAuthCode(
        @HeaderMap attestationHeaders: Map<String, String>,
        @Field("code") code: String,
        @Field("state") state: String,
        @Field("nonce") nonce: String,
        @Field("redirectUri") redirectUri: String
    ): Response<PostAuthCodeResponse>

    @GET("/rpSampleAmIStillLoggedIn")
    suspend fun getAmIStillLoggedIn(
        @HeaderMap attestationHeaders: Map<String, String>,
        @Header("Authorization") bearerToken: String
    ): Response<ResponseBody>

}
