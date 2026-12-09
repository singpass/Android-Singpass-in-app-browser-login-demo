package sg.ndi.tokenprovider.firebase

import android.app.Application
import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize
import kotlinx.coroutines.tasks.await
import sg.ndi.tokenprovider.AttestationToken
import sg.ndi.tokenprovider.TokenProvider

class FirebaseTokenProvider : TokenProvider {

    override fun initialize(application: Application, isDebug: Boolean) {
        Firebase.initialize(application)
        Firebase.appCheck.installAppCheckProviderFactory(
            if (isDebug) {
                DebugAppCheckProviderFactory.getInstance()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
        )
    }

    override suspend fun getToken(context: Context): AttestationToken {
        val appCheckToken = Firebase.appCheck.getAppCheckToken(false).await()
        return AttestationToken(
            headerName = HEADER_NAME,
            token = appCheckToken.token,
        )
    }

    companion object {
        const val HEADER_NAME = "X-Firebase-AppCheck"
    }
}
