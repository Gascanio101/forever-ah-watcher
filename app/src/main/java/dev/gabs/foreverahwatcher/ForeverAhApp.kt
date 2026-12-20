package dev.gabs.foreverahwatcher

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import dev.gabs.foreverahwatcher.data.network.createOkHttp
import dev.gabs.foreverahwatcher.work.CheckScheduler
import okhttp3.OkHttpClient

class ForeverAhApp : Application(), ImageLoaderFactory {
    private val http: OkHttpClient by lazy { createOkHttp(this) }
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, http)
        container.notifier.ensureChannel()
        CheckScheduler.schedule(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(http)
            .crossfade(true)
            .build()
    }
}
