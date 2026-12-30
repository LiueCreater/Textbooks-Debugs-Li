package textbooks.debugs.li.data.prefs

import textbooks.debugs.li.core.model.RuleSet
import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.selector.SelectorDefaults
import textbooks.debugs.li.core.selector.SelectorStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * core SelectorStore 的 Android 持久化实现：
 * 规则序列化为 JSON 存入 SharedPreferences（key selector_rules_json），
 * 结构为 activeDomain 字符串与 rules 规则列表（org.json 序列化）。
 */
class AndroidSelectorStore(private val prefs: PrefsRepository) : SelectorStore {

    override fun load(): RuleSet {
        val raw = prefs.selectorRulesJson ?: return defaultRuleSet()
        return try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("rules") ?: JSONArray()
            val rules = ArrayList<SelectorRule>(arr.length())
            for (i in 0 until arr.length()) {
                rules.add(arr.getJSONObject(i).toRule())
            }
            if (rules.isEmpty()) {
                defaultRuleSet()
            } else {
                RuleSet(
                    rules = rules,
                    activeDomain = obj.optString("activeDomain", SelectorDefaults.DOMAIN_WODUSHU)
                )
            }
        } catch (_: Throwable) {
            defaultRuleSet()
        }
    }

    override fun save(ruleSet: RuleSet) {
        prefs.selectorRulesJson = ruleSet.toJson().toString()
    }

    override fun upsertRule(rule: SelectorRule, activeDomain: String) {
        val current = load().rules.toMutableList()
        val idx = current.indexOfFirst { it.domain == rule.domain }
        if (idx >= 0) current[idx] = rule else current.add(rule)
        val result = RuleSet(current, activeDomain.ifBlank { rule.domain })
        save(result)
    }

    override fun deleteRule(domain: String): RuleSet {
        val current = load().rules.filterNot { it.domain == domain }
        val rules = if (current.isEmpty()) listOf(SelectorDefaults.defaultRule()) else current
        val result = RuleSet(rules, SelectorDefaults.DOMAIN_WODUSHU)
        save(result)
        return result
    }

    override fun resetDefault(): RuleSet {
        val result = RuleSet(
            listOf(SelectorDefaults.defaultRule()),
            SelectorDefaults.DOMAIN_WODUSHU
        )
        save(result)
        return result
    }

    private fun defaultRuleSet() =
        RuleSet(listOf(SelectorDefaults.defaultRule()), SelectorDefaults.DOMAIN_WODUSHU)

    // ---------- org.json 序列化 ----------

    private fun SelectorRule.toJson(): JSONObject = JSONObject().apply {
        put("domain", domain)
        put("catalogListSelector", catalogListSelector)
        put("catalogItemSelector", catalogItemSelector)
        put("titleSelector", titleSelector)
        put("contentSelector", contentSelector)
        put("paragraphSelector", paragraphSelector)
        put("nextPageSelector", nextPageSelector)
        put("catalogPagerSelector", catalogPagerSelector)
        put("builtIn", builtIn)
    }

    private fun JSONObject.toRule(): SelectorRule = SelectorRule(
        domain = optString("domain"),
        catalogListSelector = optString("catalogListSelector"),
        catalogItemSelector = optString("catalogItemSelector"),
        titleSelector = optString("titleSelector"),
        contentSelector = optString("contentSelector"),
        paragraphSelector = optString("paragraphSelector"),
        nextPageSelector = optString("nextPageSelector"),
        catalogPagerSelector = optString("catalogPagerSelector").takeIf { it.isNotBlank() },
        builtIn = optBoolean("builtIn", false)
    )

    private fun RuleSet.toJson(): JSONObject = JSONObject().apply {
        put("activeDomain", activeDomain)
        val arr = JSONArray()
        rules.forEach { arr.put(it.toJson()) }
        put("rules", arr)
    }
}
