package textbooks.debugs.li.data.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import textbooks.debugs.li.util.FileProviderAuthorities
import java.io.File

/** 把导出的 TXT 先写入 cacheDir/exports/，再通过 FileProvider 提供分享。 */
object ShareHelper {

    private const val DIR_EXPORTS = "exports"

    /** 写入临时分享文件；失败返回 null。 */
    fun prepareTempFile(context: Context, fileName: String, bytes: ByteArray): File? {
        return try {
            val dir = File(context.cacheDir, DIR_EXPORTS).apply { mkdirs() }
            val file = File(dir, fileName)
            file.outputStream().use { it.write(bytes) }
            file
        } catch (_: Throwable) {
            null
        }
    }

    /** 构造 ACTION_SEND 分享 Intent，授予读取 URI 权限。 */
    fun buildShareIntent(context: Context, file: File): Intent {
        val uri: Uri =
            FileProvider.getUriForFile(context, FileProviderAuthorities.authority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
