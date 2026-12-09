package sg.ndi.tokenprovider

import sg.ndi.tokenprovider.firebase.FirebaseTokenProvider

object TokenProviderFactory {
    fun create(): TokenProvider = FirebaseTokenProvider()
}
