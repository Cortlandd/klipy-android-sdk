package com.klipy.sdk

/**
 * Client-wide identity used consistently by feeds, Recents and media actions.
 *
 * Supply an installation-scoped random [customerId] to avoid reading Android ID.
 * Set [collectAdvertisingId] to false to avoid querying the advertising-ID service.
 * Defaults retain the behavior of existing create(context, apiKey) integrations.
 */
data class KlipyClientConfig(
    val customerId: String? = null,
    val collectAdvertisingId: Boolean = true
) {
    init {
        require(customerId == null || customerId.isNotBlank()) { "customerId must not be blank" }
    }
}
