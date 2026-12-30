package textbooks.debugs.li.data.export

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException

/** 通过 SAF（Storage Access Framework）向用户选定的 URI 写入字节。 */
object SafWriter {

    @Throws(IOException::class)
    fun writeBytes(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        resolver.openOutputStream(uri)?.use { output ->
            output.write(bytes)
        } ?: throw IOException("无法打开输出流：$uri")
    }
}
