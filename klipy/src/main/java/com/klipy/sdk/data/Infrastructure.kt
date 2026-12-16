package com.klipy.sdk.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import android.webkit.WebSettings
import com.google.android.gms.ads.identifier.AdvertisingIdClient
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.Invocation
import retrofit2.Response as RetrofitResponse
import java.util.Locale
import java.util.concurrent.CancellationException

class ApiCallHelper {

    /**
     * Wraps a Retrofit [apiCall] into a [Result], handling HTTP errors and null bodies.
     */
    suspend fun <T> makeApiCall(
        apiCall: suspend () -> RetrofitResponse<T>
    ): Result<T> {
        return try {
            val response = apiCall()
            if (response.isSuccessful) {
                Result.success(response.body() ?: throw EmptyResponseBodyException())
            } else {
                throw retrofit2.HttpException(response)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /** Legacy acknowledgement bodies remain valid, but a declared result must be true. */
    internal suspend fun makeMutationCall(
        apiCall: suspend () -> RetrofitResponse<Any>
    ): Result<Any> = makeApiCall(apiCall).mapCatching { body ->
        if (body is Map<*, *> && body.containsKey("result") && body["result"] != true) {
            throw InvalidApiResponseException()
        }
        body
    }
}

interface AdvertisingInfoProvider {
    fun getAdvertisingId(): String?
}

class AdvertisingInfoProviderImpl(
    private val context: Context
) : AdvertisingInfoProvider {

    override fun getAdvertisingId(): String? {
        return try {
            val info = AdvertisingIdClient.getAdvertisingIdInfo(context)
            info.id
        } catch (e: Exception) {
            null
        }
    }
}

interface DeviceInfoProvider {
    fun getDeviceId(): String
    fun getUserAgent(): String?
    fun getCarrier(): String?
    fun getNetworkOperator(): String?
}

class DeviceInfoProviderImpl(
    private val context: Context
) : DeviceInfoProvider {

    override fun getDeviceId(): String {
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )
    }

    override fun getUserAgent(): String? {
        return WebSettings.getDefaultUserAgent(context)
    }

    override fun getCarrier(): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        return tm.networkOperatorName
    }

    override fun getNetworkOperator(): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        return tm.networkOperator
    }
}

interface ScreenMeasurementsProvider {
    var device: Measurements
    var mediaSelectorContainer: Measurements
    fun getDensityScaleFactor(): Float
}

class ScreenMeasurementsProviderImpl(
    private val context: Context
) : ScreenMeasurementsProvider {

    override var device: Measurements
    override var mediaSelectorContainer: Measurements

    init {
        val metrics = context.resources.displayMetrics
        val defaultMeasurements = Measurements(
            width = metrics.widthPixels,
            height = metrics.heightPixels
        )
        device = defaultMeasurements
        mediaSelectorContainer = defaultMeasurements
    }

    override fun getDensityScaleFactor(): Float {
        val metrics = context.resources.displayMetrics
        return metrics.densityDpi / 160f
    }
}

data class Measurements(
    val width: Int,
    val height: Int
)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class AdsQueryParameters

class AdsQueryParametersInterceptor(
    private val deviceInfoProvider: DeviceInfoProvider,
    private val screenMeasurementsProvider: ScreenMeasurementsProvider,
    private val advertisingInfoProvider: AdvertisingInfoProvider
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val invocation = originalRequest.tag(Invocation::class.java)

        val hasAnnotation =
            invocation?.method()?.getAnnotation(AdsQueryParameters::class.java) != null

        if (!hasAnnotation) {
            return chain.proceed(originalRequest)
        }

        val originalUrl = originalRequest.url
        val builder = originalUrl.newBuilder()
            .apply {
                addQueryParameterIfMissing(originalUrl, CUSTOMER_ID, deviceInfoProvider.getDeviceId())
                addQueryParameterIfMissing(originalUrl, LOCALE, Locale.getDefault().language)
                addQueryParameterIfMissing(originalUrl, AD_IFRAME, "1")
                addQueryParameterIfMissing(originalUrl, AD_MIN_WIDTH, "50")
                addQueryParameterIfMissing(
                    originalUrl,
                    AD_MAX_WIDTH,
                    screenMeasurementsProvider.mediaSelectorContainer.width.toString()
                )
                addQueryParameterIfMissing(originalUrl, AD_MIN_HEIGHT, "50")
                addQueryParameterIfMissing(originalUrl, AD_MAX_HEIGHT, "200")
            }
            .apply {
                advertisingInfoProvider.getAdvertisingId()?.let { ifa ->
                    addQueryParameterIfMissing(originalUrl, IFA, ifa)
                }
            }
            .apply {
                addQueryParameterIfMissing(originalUrl, OS, "Android")
                addQueryParameterIfMissing(originalUrl, OS_VERSION, Build.VERSION.RELEASE)
                addQueryParameterIfMissing(originalUrl, MANUFACTURER, Build.MANUFACTURER)
                addQueryParameterIfMissing(originalUrl, MODEL, Build.MODEL)
                addQueryParameterIfMissing(
                    originalUrl,
                    AD_DEVICE_WIDTH,
                    screenMeasurementsProvider.device.width.toString()
                )
                addQueryParameterIfMissing(
                    originalUrl,
                    AD_DEVICE_HEIGHT,
                    screenMeasurementsProvider.device.height.toString()
                )
                addQueryParameterIfMissing(
                    originalUrl,
                    AD_PXRATIO,
                    screenMeasurementsProvider.getDensityScaleFactor().toString()
                )
                addQueryParameterIfMissing(originalUrl, AD_LANGUAGE, Locale.getDefault().language)
            }
            .apply {
                deviceInfoProvider.getCarrier()?.let { carrier ->
                    addQueryParameterIfMissing(originalUrl, AD_CARRIER, carrier)
                }
            }
            .apply {
                deviceInfoProvider.getNetworkOperator()?.let { op ->
                    addQueryParameterIfMissing(originalUrl, AD_MCCMNC, op)
                }
            }

        val newUrl = builder.build()
        val newRequest = originalRequest.newBuilder()
            .url(newUrl)
            .apply {
                deviceInfoProvider.getUserAgent()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { userAgent ->
                        header(USER_AGENT, userAgent)
                    }
            }
            .build()

        return chain.proceed(newRequest)
    }

    private fun okhttp3.HttpUrl.Builder.addQueryParameterIfMissing(
        originalUrl: okhttp3.HttpUrl,
        name: String,
        value: String?
    ) {
        if (originalUrl.queryParameter(name) == null && !value.isNullOrBlank()) {
            addQueryParameter(name, value)
        }
    }

    private companion object {
        const val CUSTOMER_ID = "customer_id"
        const val AD_IFRAME = "ad-iframe"
        const val AD_MIN_WIDTH = "ad-min-width"
        const val AD_MAX_WIDTH = "ad-max-width"
        const val AD_MIN_HEIGHT = "ad-min-height"
        const val AD_MAX_HEIGHT = "ad-max-height"
        const val USER_AGENT = "User-Agent"
        const val OS = "ad-os"
        const val OS_VERSION = "ad-osv"
        const val MANUFACTURER = "ad-make"
        const val MODEL = "ad-model"
        const val IFA = "ad-ifa"
        const val LOCALE = "locale"
        const val AD_DEVICE_WIDTH = "ad-device-w"
        const val AD_DEVICE_HEIGHT = "ad-device-h"
        const val AD_PXRATIO = "ad-pxratio"
        const val AD_CARRIER = "ad-carrier"
        const val AD_MCCMNC = "ad-mccmnc"
        const val AD_LANGUAGE = "ad-language"
    }
}

internal class SdkIdentificationInterceptor(
    private val deviceInfoProvider: DeviceInfoProvider
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        if (originalRequest.header(USER_AGENT) != null) {
            return chain.proceed(originalRequest)
        }

        val resolvedUserAgent = buildUserAgent(deviceInfoProvider.getUserAgent())

        return chain.proceed(
            originalRequest.newBuilder()
                .header(USER_AGENT, resolvedUserAgent)
                .build()
        )
    }

    private fun buildUserAgent(deviceUserAgent: String?): String {
        val trimmedDeviceUserAgent = deviceUserAgent?.trim().orEmpty()
        return if (trimmedDeviceUserAgent.isEmpty()) {
            SDK_USER_AGENT
        } else {
            "$SDK_USER_AGENT $trimmedDeviceUserAgent"
        }
    }

    private companion object {
        const val USER_AGENT = "User-Agent"
        const val SDK_USER_AGENT = "klipy-android-sdk (Android; community SDK)"
    }
}
