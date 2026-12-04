package dev.dsfish.blocker.ui.settings

import androidx.annotation.DrawableRes

/**
 * 模块的三种健康状态：正常、已激活但还没有计数（未验证）、框架异常。
 * 累计卡和状态行共用它，保证两处不会给出互相矛盾的说法。
 */
enum class Health { ACTIVE, UNVERIFIED, ERROR }

/**
 * 设置页的一行。列表完全由数据驱动：
 * 只读的 value 字段决定显示，交互通过 [SettingEvent] 回传给 Activity，
 * 所以重建列表不会因为 lambda 变化而误判 Diff。
 */
sealed interface SettingItem {

    val id: String

    /** 只包含会影响显示的字段，DiffUtil 用它判断内容是否变化。 */
    val signature: String

    /** 搜索时匹配的文本。 */
    val searchText: String

    fun matches(query: String): Boolean = searchText.contains(query, ignoreCase = true)

    data class Hero(
        val total: Int,
        val cn: Int,
        val intl: Int,
        val health: Health,
        val caption: String,
    ) : SettingItem {
        override val id: String = "hero"
        override val signature: String = "hero|$total|$cn|$intl|$health|$caption"
        override val searchText: String = "累计屏蔽 计数 统计 国内 国际 $total $cn $intl $caption"
    }

    data class Status(
        val title: String,
        val detail: String,
        val health: Health,
    ) : SettingItem {
        override val id: String = "status"
        override val signature: String = "status|$health|$title|$detail"
        override val searchText: String = "框架 状态 连接 $title $detail"
    }

    data class Section(
        val title: String,
        val subtitle: String,
        @param:DrawableRes val icon: Int,
    ) : SettingItem {
        override val id: String = "section|$title"
        override val signature: String = "section|$title|$subtitle"
        override val searchText: String = "$title $subtitle"
    }

    data class Toggle(
        val key: String,
        val title: String,
        val summary: String,
        val value: Boolean,
        val badge: String? = null,
    ) : SettingItem {
        override val id: String = "toggle|$key"
        override val signature: String = "toggle|$key|$value|$title|$summary|$badge"
        override val searchText: String = "$title $summary ${badge.orEmpty()}"
    }

    data class Slider(
        val key: String,
        val title: String,
        val summary: String,
        val value: Int,
        val min: Int,
        val max: Int,
        val step: Int,
        val valueText: String,
    ) : SettingItem {
        override val id: String = "slider|$key"
        override val signature: String = "slider|$key|$value|$title|$summary"
        override val searchText: String = "$title $summary"
    }

    data class ChipOption(val value: String, val label: String)

    data class Choice(
        val key: String,
        val title: String,
        val summary: String,
        val options: List<ChipOption>,
        val selected: String,
    ) : SettingItem {
        override val id: String = "choice|$key"
        override val signature: String = "choice|$key|$selected|$title|$summary"
        override val searchText: String =
            "$title $summary " + options.joinToString(" ") { it.label }
    }

    data class TextRow(
        val key: String,
        val title: String,
        val summary: String,
        val preview: String,
    ) : SettingItem {
        override val id: String = "text|$key"
        override val signature: String = "text|$key|$preview|$title|$summary"
        override val searchText: String = "$title $summary $preview"
    }

    data class Action(
        val key: String,
        val title: String,
        val summary: String,
        @param:DrawableRes val icon: Int,
        val destructive: Boolean = false,
    ) : SettingItem {
        override val id: String = "action|$key"
        override val signature: String = "action|$key|$title|$summary|$icon|$destructive"
        override val searchText: String = "$title $summary"
    }

    data class Note(
        val key: String,
        val text: String,
    ) : SettingItem {
        override val id: String = "note|$key"
        override val signature: String = "note|$key|$text"
        override val searchText: String = text
    }
}

/** 列表中发生的一次交互。 */
sealed interface SettingEvent {
    data class Toggled(val key: String, val value: Boolean) : SettingEvent
    data class SliderMoved(val key: String, val value: Int) : SettingEvent
    data class Chosen(val key: String, val value: String) : SettingEvent
    data class EditRequested(val key: String) : SettingEvent
    data class ActionClicked(val key: String) : SettingEvent
}
