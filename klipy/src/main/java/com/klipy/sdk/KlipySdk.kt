package com.klipy.sdk

import android.content.Context
import com.klipy.sdk.data.*
import com.klipy.sdk.model.Category
import com.klipy.sdk.model.MediaData
import com.klipy.sdk.model.MediaRequestOptions
import com.klipy.sdk.model.MediaType
import com.klipy.sdk.model.ShareTriggerOptions
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

private const val ProductionApiRoot = "https://api.klipy.com/api/v1/"

/**
 * Entry point for creating a Klipy client / repository.
 */
object KlipySdk {

    /**
     * Create a new [KlipyRepository] instance.
     *
     * @param context Android context; will be converted to applicationContext internally.
     * @param apiKey Your Klipy API key (path segment in the base URL).
     * @param enableLogging If true, configures OkHttp's HttpLoggingInterceptor with BASIC level.
     */
    @JvmStatic
    fun create(
        context: Context,
        apiKey: String,
        enableLogging: Boolean = false
    ): KlipyRepository = create(context, apiKey, ProductionApiRoot, KlipyClientConfig(), enableLogging)

    /** Create a client with an installation identity and explicit advertising-ID behavior. */
    @JvmStatic
    fun create(
        context: Context,
        apiKey: String,
        config: KlipyClientConfig,
        enableLogging: Boolean = false
    ): KlipyRepository = create(context, apiKey, ProductionApiRoot, config, enableLogging)

    /**
     * Create a client for an explicit API root, before the API-key path segment.
     * For example, use `https://api-playground.klipy.com/api/v1/` with a Playground key.
     */
    @JvmStatic
    fun create(
        context: Context,
        apiKey: String,
        baseApiUrl: String,
        config: KlipyClientConfig = KlipyClientConfig(),
        enableLogging: Boolean = false
    ): KlipyRepository {
        val appContext = context.applicationContext

        val advertisingInfoProvider = if (config.collectAdvertisingId) {
            AdvertisingInfoProviderImpl(appContext)
        } else {
            DisabledAdvertisingInfoProvider
        }
        val deviceInfoProvider = ConfiguredDeviceInfoProvider(DeviceInfoProviderImpl(appContext), config.customerId)
        val screenMeasurementsProvider = ScreenMeasurementsProviderImpl(appContext)

        val adsInterceptor = AdsQueryParametersInterceptor(
            deviceInfoProvider = deviceInfoProvider,
            screenMeasurementsProvider = screenMeasurementsProvider,
            advertisingInfoProvider = advertisingInfoProvider
        )

        val clientBuilder = OkHttpClient.Builder()
            .addInterceptor(SdkIdentificationInterceptor(deviceInfoProvider))
            .addInterceptor(adsInterceptor)
            .addInterceptor(AdDimensionSanitizerInterceptor())
            .readTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(30, TimeUnit.SECONDS)

        if (enableLogging) {
            clientBuilder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }

        val client = clientBuilder.build()

        val gson = createApiGson()

        val retrofit = Retrofit.Builder()
            .baseUrl(apiBaseUrl(apiKey, baseApiUrl))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

        val gifService = retrofit.create(GifService::class.java)
        val stickersService = retrofit.create(StickersService::class.java)
        val clipsService = retrofit.create(ClipsService::class.java)
        val memesService = retrofit.create(MemesService::class.java)

        val apiCallHelper = ApiCallHelper()
        val mapper = MediaItemMapperImpl()

        val gifsDataSource = MediaDataSourceImpl(apiCallHelper, gifService, mapper, deviceInfoProvider)
        val stickersDataSource = MediaDataSourceImpl(apiCallHelper, stickersService, mapper, deviceInfoProvider)
        val clipsDataSource = MediaDataSourceImpl(apiCallHelper, clipsService, mapper, deviceInfoProvider)
        val memesDataSource = MediaDataSourceImpl(apiCallHelper, memesService, mapper, deviceInfoProvider)

        val selector = MediaDataSourceSelectorImpl(
            gifsDataSource = gifsDataSource,
            stickersDataSource = stickersDataSource,
            clipsDataSource = clipsDataSource,
            memesDataSource = memesDataSource
        )

        return KlipyRepositoryImpl(
            mediaDataSourceSelector = selector,
            screenMeasurementsProvider = screenMeasurementsProvider
        )
    }

    internal fun apiBaseUrl(apiKey: String, baseApiUrl: String = ProductionApiRoot): HttpUrl {
        val normalizedBase = if (baseApiUrl.endsWith('/')) baseApiUrl else "$baseApiUrl/"
        return normalizedBase.toHttpUrl().newBuilder()
            .addPathSegment(apiKey.trimEnd('/'))
            .addPathSegment("")
            .build()
    }

    /**
     * Update screen/container measurements for ad-enabled requests.
     *
     * This is a no-op for custom repository implementations that were not created by [create].
     */
    @JvmStatic
    fun updateScreenMeasurements(
        repository: KlipyRepository,
        context: Context,
        containerWidthPx: Int,
        containerHeightPx: Int
    ) {
        val metrics = context.applicationContext.resources.displayMetrics
        val device = Measurements(
            width = metrics.widthPixels,
            height = metrics.heightPixels
        )
        val container = Measurements(
            width = containerWidthPx.takeIf { it > 0 } ?: device.width,
            height = containerHeightPx.takeIf { it > 0 } ?: device.height
        )

        (repository as? AdMeasurementAwareRepository)?.updateScreenMeasurements(
            device = device,
            container = container
        )
    }
}

private interface AdMeasurementAwareRepository {
    fun updateScreenMeasurements(device: Measurements, container: Measurements)
}

/**
 * Concrete implementation of [KlipyRepository], delegating to [MediaDataSourceSelector].
 */
private class KlipyRepositoryImpl(
    private val mediaDataSourceSelector: MediaDataSourceSelector,
    private val screenMeasurementsProvider: ScreenMeasurementsProvider
) : KlipyRepository, AdMeasurementAwareRepository {

    override suspend fun getAvailableMediaTypes(): List<MediaType> =
        listOf(MediaType.GIF, MediaType.STICKER, MediaType.CLIP, MediaType.MEME)

    override suspend fun getCategories(mediaType: MediaType): Result<List<Category>> {
        return getCategories(mediaType, MediaRequestOptions())
    }

    override suspend fun getCategories(
        mediaType: MediaType,
        options: MediaRequestOptions
    ): Result<List<Category>> {
        return mediaDataSourceSelector.getDataSource(mediaType).getCategories(options)
    }

    override suspend fun getTrending(mediaType: MediaType): Result<MediaData> {
        return getTrending(mediaType, MediaRequestOptions())
    }

    override suspend fun getTrending(
        mediaType: MediaType,
        options: MediaRequestOptions
    ): Result<MediaData> {
        return mediaDataSourceSelector
            .getDataSource(mediaType)
            .getMediaData("trending", options)
    }

    override suspend fun search(
        mediaType: MediaType,
        query: String
    ): Result<MediaData> {
        return search(mediaType, query, MediaRequestOptions())
    }

    override suspend fun search(
        mediaType: MediaType,
        query: String,
        options: MediaRequestOptions
    ): Result<MediaData> {
        if (query.isBlank()) return Result.success(MediaData.EMPTY)

        return mediaDataSourceSelector
            .getDataSource(mediaType)
            .getMediaData(query, options)
    }

    override suspend fun getRecent(mediaType: MediaType): Result<MediaData> {
        return getRecent(mediaType, MediaRequestOptions())
    }

    override suspend fun getRecent(
        mediaType: MediaType,
        options: MediaRequestOptions
    ): Result<MediaData> {
        return mediaDataSourceSelector
            .getDataSource(mediaType)
            .getMediaData("recent", options)
    }

    override suspend fun getItems(
        mediaType: MediaType,
        ids: List<String>,
        slugs: List<String>
    ): Result<MediaData> {
        return mediaDataSourceSelector
            .getDataSource(mediaType)
            .getItems(ids = ids, slugs = slugs)
    }

    override suspend fun getMedia(
        mediaType: MediaType,
        filter: String
    ): Result<MediaData> {
        return getMedia(mediaType, filter, MediaRequestOptions())
    }

    override suspend fun getMedia(
        mediaType: MediaType,
        filter: String,
        options: MediaRequestOptions
    ): Result<MediaData> {
        return mediaDataSourceSelector.getDataSource(mediaType).getMediaData(filter, options)
    }

    override suspend fun triggerShare(mediaType: MediaType, slug: String): Result<Unit> {
        return triggerShare(mediaType, slug, ShareTriggerOptions())
    }

    override suspend fun triggerShare(
        mediaType: MediaType,
        slug: String,
        options: ShareTriggerOptions
    ): Result<Unit> {
        return mediaDataSourceSelector.getDataSource(mediaType)
            .triggerShare(slug, options)
            .map { Unit }
    }

    override suspend fun triggerView(mediaType: MediaType, slug: String): Result<Unit> {
        return mediaDataSourceSelector.getDataSource(mediaType)
            .triggerView(slug)
            .map { Unit }
    }

    override suspend fun report(
        mediaType: MediaType,
        slug: String,
        reason: String
    ): Result<Unit> {
        return mediaDataSourceSelector.getDataSource(mediaType)
            .report(slug, reason)
            .map { Unit }
    }

    override suspend fun hideFromRecent(
        mediaType: MediaType,
        slug: String
    ): Result<Unit> {
        return mediaDataSourceSelector.getDataSource(mediaType)
            .hideFromRecent(slug)
            .map { Unit }
    }

    override fun reset(mediaType: MediaType) {
        mediaDataSourceSelector.getDataSource(mediaType).reset()
    }

    override fun updateScreenMeasurements(device: Measurements, container: Measurements) {
        screenMeasurementsProvider.device = device
        screenMeasurementsProvider.mediaSelectorContainer = container
    }
}
