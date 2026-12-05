package com.klipy.sdk.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfiguredDeviceInfoProviderTest {
    @Test
    fun `installation identity avoids the platform identifier read and retains nonidentity metadata`() {
        val provider = ConfiguredDeviceInfoProvider(object : DeviceInfoProvider {
            override fun getDeviceId(): String = error("Android ID must not be read")
            override fun getUserAgent() = "test-browser"
            override fun getCarrier(): String? = null
            override fun getNetworkOperator(): String? = null
        }, "installation-uuid")

        assertEquals("installation-uuid", provider.getDeviceId())
        assertEquals("test-browser", provider.getUserAgent())
    }
}
