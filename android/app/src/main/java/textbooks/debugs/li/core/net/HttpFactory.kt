package textbooks.debugs.li.core.net

import textbooks.debugs.li.core.model.CrawlSettings
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** OkHttpClient 工厂：仅装配超时，拦截器由 HttpPageFetcher 自行添加。 */
object HttpFactory {
    fun create(settings: CrawlSettings): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(settings.connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(settings.readTimeoutSec, TimeUnit.SECONDS)
            .build()
}
