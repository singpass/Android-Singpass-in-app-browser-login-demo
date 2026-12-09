package sg.ndi.tokenprovider

import sg.ndi.tokenprovider.huawei.HuaweiTokenProvider

object TokenProviderFactory {
    fun create(): TokenProvider = HuaweiTokenProvider()
}
