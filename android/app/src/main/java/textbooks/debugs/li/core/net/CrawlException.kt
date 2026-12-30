package textbooks.debugs.li.core.net

import textbooks.debugs.li.core.model.CrawlError
import java.io.IOException

/** 携带结构化错误的抓取异常。 */
class CrawlException(val error: CrawlError) : IOException(error.message, error.cause)
