package top.boluofan.musictv

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.api.TlsCompat
import top.boluofan.musictv.ui.settings.CrashHandler

@HiltAndroidApp
class MusicTvApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Android < 7.1.1 内置 ISRG Root X1，兼容 Let's Encrypt 服务器
        TlsCompat.initialize(this)
    }

    /** 全局 Coil 单例：带上服务端鉴权头，封面取色与列表加载共用缓存。 */
    override fun newImageLoader(): ImageLoader {
        val client = TlsCompat.apply(OkHttpClient.Builder())
            .addInterceptor(ApiClient.authInterceptor)
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(client)
            .crossfade(true)
            .build()
    }

    companion object {
        private lateinit var instance: MusicTvApp

        @JvmStatic
        fun getInstance(): MusicTvApp = instance

        @JvmStatic
        fun getAppContext(): Context = instance
    }
}
