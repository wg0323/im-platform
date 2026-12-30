package com.im.platform.demo

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import okhttp3.OkHttpClient

/**
 * 应用入口：容器首次使用时才创建，避免在 onCreate 里做网络/存储初始化。
 * 图片加载统一走带登录态的 OkHttp：媒体下载接口要求 Authorization 头。
 */
class ImDemoApp : Application(), ImageLoaderFactory {

    val container: AppContainer by lazy { AppContainer(this) }

    private val imageHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = container.sdkFlow.value.tokenStore.current?.accessToken
                val request = if (token.isNullOrBlank()) {
                    chain.request()
                } else {
                    chain.request().newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                }
                chain.proceed(request)
            }
            .build()
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .build()
}
