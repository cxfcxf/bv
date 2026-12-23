package dev.aaa1115910.bv

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.webkit.WebViewCompat
import de.schnettler.datastore.manager.DataStoreManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dev.aaa1115910.biliapi.http.BiliHttpApi
import dev.aaa1115910.biliapi.http.BiliHttpProxyApi
import dev.aaa1115910.biliapi.http.util.BiliAppConf
import dev.aaa1115910.biliapi.http.util.BiliWebConf
import dev.aaa1115910.biliapi.repositories.AuthRepository
import dev.aaa1115910.biliapi.repositories.BiliApiModule
import dev.aaa1115910.biliapi.repositories.ChannelRepository
import dev.aaa1115910.bv.dao.AppDatabase
import dev.aaa1115910.bv.util.LogCatcherUtil
import dev.aaa1115910.bv.util.Prefs
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.KoinApplication
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import org.koin.ksp.generated.module
import org.slf4j.impl.HandroidLoggerAdapter

class BVApp : Application(), KoinComponent, ImageLoaderFactory {
    companion object {
        @SuppressLint("StaticFieldLeak")
        lateinit var context: Context
            private set

        lateinit var dataStoreManager: DataStoreManager
            private set

        lateinit var koinApplication: KoinApplication
            private set

        @SuppressLint("StaticFieldLeak")
        var instance: BVApp? = null
            private set

        val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun getAppDatabase(context: Context = this.context) = AppDatabase.getDatabase(context)
    }

    override fun onCreate() {
        super.onCreate()

        instance = this
        context = this.applicationContext

        initCoreLibraries()
        Prefs.init()
        initDeviceInfo()
        initRepository()
        initProxy()

        BiliHttpApi.init(buvid3 = Prefs.buvid3)
    }

    /**
     * B 站图片地址内容不变，但响应头给的有效期很短，照它来会反复重新校验，
     * 滚动列表时封面总是慢一拍，所以忽略响应头，直接用磁盘缓存。
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(200L * 1024 * 1024)
                .build()
        }
        .respectCacheHeaders(false)
        .build()

    private fun initCoreLibraries() {
        HandroidLoggerAdapter.DEBUG = BuildConfig.DEBUG
        LogCatcherUtil.installLogCatcher()

        dataStoreManager = DataStoreManager(applicationContext.dataStore)

        koinApplication = startKoin {
            androidLogger(if (BuildConfig.DEBUG) Level.ERROR else Level.NONE)
            androidContext(this@BVApp)
            modules(AppModule().module, BiliApiModule().module)
        }
    }

    fun initRepository() {
        val channelRepository: ChannelRepository = get()
        val authRepository: AuthRepository = get()

        channelRepository.initDefaultChannel(Prefs.accessToken, Prefs.buvid)

        authRepository.apply {
            sessionData = Prefs.sessData.takeIf { it.isNotEmpty() }
            biliJct = Prefs.biliJct.takeIf { it.isNotEmpty() }
            accessToken = Prefs.accessToken.takeIf { it.isNotEmpty() }
            mid = Prefs.uid.takeIf { it != 0L }
            buvid3 = Prefs.buvid3
            buvid = Prefs.buvid
        }
    }

    fun initProxy() {
        if (!Prefs.enableProxy) return

        BiliHttpProxyApi.createClient(Prefs.proxyHttpServer)

        runCatching {
            val channelRepository: ChannelRepository = get()
            channelRepository.initProxyChannel(
                Prefs.accessToken,
                Prefs.buvid,
                Prefs.proxyGRPCServer
            )
        }
    }

    fun initDeviceInfo() {
        BiliAppConf.osVersion = Build.VERSION.RELEASE
        BiliAppConf.model = Build.MODEL
        BiliWebConf.webViewVersion = runCatching {
            WebViewCompat.getCurrentLoadedWebViewPackage()?.versionName
                ?.substringBefore(".")?.toInt()
        }.getOrDefault(144) ?: 144
    }
}

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "Settings")
