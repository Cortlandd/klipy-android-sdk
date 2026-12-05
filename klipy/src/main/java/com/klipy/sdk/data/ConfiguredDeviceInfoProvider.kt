package com.klipy.sdk.data

internal class ConfiguredDeviceInfoProvider(
    private val delegate: DeviceInfoProvider,
    private val customerId: String?
) : DeviceInfoProvider by delegate {
    override fun getDeviceId(): String = customerId ?: delegate.getDeviceId()
}

internal object DisabledAdvertisingInfoProvider : AdvertisingInfoProvider {
    override fun getAdvertisingId(): String? = null
}
