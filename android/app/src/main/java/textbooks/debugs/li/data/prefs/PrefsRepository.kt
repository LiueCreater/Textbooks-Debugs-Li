package textbooks.debugs.li.data.prefs

import android.content.Context
import android.content.SharedPreferences

/**
 * SharedPreferences 封装。键名与契约 §5.5 保持一致：
 * compliance_accepted / selector_rules_json / interval_ms / last_url。
 * 存储文件名为 wodu_spider_prefs。
 */
class PrefsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var complianceAccepted: Boolean
        get() = prefs.getBoolean(KEY_COMPLIANCE, false)
        set(value) = prefs.edit().putBoolean(KEY_COMPLIANCE, value).apply()

    var lastUrl: String
        get() = prefs.getString(KEY_LAST_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_URL, value).apply()

    /** 请求间隔（毫秒），读写均收敛在 [MIN_INTERVAL, MAX_INTERVAL] 内。 */
    var intervalMs: Long
        get() = prefs.getLong(KEY_INTERVAL_MS, DEFAULT_INTERVAL)
            .coerceIn(MIN_INTERVAL, MAX_INTERVAL)
        set(value) = prefs.edit()
            .putLong(KEY_INTERVAL_MS, value.coerceIn(MIN_INTERVAL, MAX_INTERVAL))
            .apply()

    var selectorRulesJson: String?
        get() = prefs.getString(KEY_SELECTOR_RULES, null)
        set(value) = prefs.edit().putString(KEY_SELECTOR_RULES, value).apply()

    /** 网络恢复后是否自动继续批量抓取（默认关闭，v0.3）。 */
    var autoResumeNetwork: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RESUME_NETWORK, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_RESUME_NETWORK, value).apply()

    companion object {
        const val PREFS_NAME = "wodu_spider_prefs"
        const val KEY_COMPLIANCE = "compliance_accepted"
        const val KEY_SELECTOR_RULES = "selector_rules_json"
        const val KEY_INTERVAL_MS = "interval_ms"
        const val KEY_LAST_URL = "last_url"
        const val KEY_AUTO_RESUME_NETWORK = "auto_resume_network"

        const val DEFAULT_INTERVAL = 1500L
        const val MIN_INTERVAL = 800L
        const val MAX_INTERVAL = 5000L
    }
}
