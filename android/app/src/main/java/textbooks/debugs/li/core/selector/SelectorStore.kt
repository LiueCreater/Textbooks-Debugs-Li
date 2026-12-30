package textbooks.debugs.li.core.selector

import textbooks.debugs.li.core.model.RuleSet
import textbooks.debugs.li.core.model.SelectorRule

/**
 * 选择器规则持久化抽象。具体存储（SharedPreferences / JSON 序列化）由 data 层实现，
 * core 只定义契约。
 */
interface SelectorStore {
    /** 读取当前规则集合；无持久化数据时返回内置默认。 */
    fun load(): RuleSet

    /** 整体保存规则集合。 */
    fun save(ruleSet: RuleSet)

    /** 新增或按 domain 覆盖一条规则，并切换生效域名。 */
    fun upsertRule(rule: SelectorRule, activeDomain: String)

    /** 删除指定域名规则，返回删除后的规则集合。 */
    fun deleteRule(domain: String): RuleSet

    /** 恢复为内置默认规则集合。 */
    fun resetDefault(): RuleSet
}
