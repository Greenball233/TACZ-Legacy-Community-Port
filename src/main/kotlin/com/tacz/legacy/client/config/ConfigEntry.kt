package com.tacz.legacy.client.config

/**
 * 单个客户端配置项的声明式描述。
 *
 * 条目只持有 cfg 节点定位（[category] / [key]）、控件类型、范围、翻译键与读写访问器；
 * 实际值存放在 [LegacyConfigManager.client]。注册表（[ClientConfigRegistry]）按分组登记，
 * 设置屏据此渲染控件，改值经 [set] 写回 data class，再由配置管理器持久化到 tacz-client.cfg。
 *
 * @param T 配置值类型：Boolean / Int / Float / String。
 */
internal class ConfigEntry<T>(
    val category: ConfigCategory,
    /** 配置文件中的节点分组名（cfg category），与屏分组 [category] 解耦。 */
    val cfgGroup: String,
    val key: String,
    val control: ConfigControl,
    val translationKey: String,
    val min: T? = null,
    val max: T? = null,
    val options: List<String> = emptyList(),
    private val getter: () -> T,
    private val setter: (T) -> Unit,
) {
    fun get(): T = getter()

    fun set(value: T) = setter(value)

    /** 通配符条目下的原始读写，供界面层按控件类型分发。 */
    fun getRaw(): Any? = getter()

    @Suppress("UNCHECKED_CAST")
    fun setRaw(value: Any?) {
        (setter as (Any?) -> Unit)(value)
    }
}
