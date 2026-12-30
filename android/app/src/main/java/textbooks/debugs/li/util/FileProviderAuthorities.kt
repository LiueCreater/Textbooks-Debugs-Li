package textbooks.debugs.li.util

import textbooks.debugs.li.BuildConfig

/** FileProvider authorities，与 Manifest 中 `${applicationId}.fileprovider` 对应。 */
object FileProviderAuthorities {
    const val SUFFIX = ".fileprovider"
    val authority: String get() = BuildConfig.APPLICATION_ID + SUFFIX
}
