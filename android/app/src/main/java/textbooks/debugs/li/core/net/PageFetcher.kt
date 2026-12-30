package textbooks.debugs.li.core.net

import textbooks.debugs.li.core.model.FetchedPage
import java.io.IOException

/** 页面抓取抽象；便于单测注入 Fake 实现，生产使用 HttpPageFetcher。 */
interface PageFetcher {
    @Throws(IOException::class)
    fun fetch(url: String, referer: String? = null): FetchedPage
}
