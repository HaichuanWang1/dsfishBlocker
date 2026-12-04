package dev.dsfish.blocker.ui.settings

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import dev.dsfish.blocker.R
import dev.dsfish.blocker.databinding.ItemActionBinding
import dev.dsfish.blocker.databinding.ItemChoiceBinding
import dev.dsfish.blocker.databinding.ItemHeroBinding
import dev.dsfish.blocker.databinding.ItemNoteBinding
import dev.dsfish.blocker.databinding.ItemSectionBinding
import dev.dsfish.blocker.databinding.ItemSliderBinding
import dev.dsfish.blocker.databinding.ItemStatusBinding
import dev.dsfish.blocker.databinding.ItemSwitchBinding
import dev.dsfish.blocker.databinding.ItemTextBinding
import java.text.NumberFormat
import kotlin.math.roundToInt

class SettingsAdapter(
    private val onEvent: (SettingEvent) -> Unit,
) : ListAdapter<SettingItem, SettingsAdapter.Holder<*>>(DIFF) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is SettingItem.Hero -> TYPE_HERO
        is SettingItem.Status -> TYPE_STATUS
        is SettingItem.Section -> TYPE_SECTION
        is SettingItem.Toggle -> TYPE_TOGGLE
        is SettingItem.Slider -> TYPE_SLIDER
        is SettingItem.Choice -> TYPE_CHOICE
        is SettingItem.TextRow -> TYPE_TEXT
        is SettingItem.Action -> TYPE_ACTION
        is SettingItem.Note -> TYPE_NOTE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder<*> {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HERO -> HeroHolder(ItemHeroBinding.inflate(inflater, parent, false), onEvent)
            TYPE_STATUS -> StatusHolder(ItemStatusBinding.inflate(inflater, parent, false), onEvent)
            TYPE_SECTION -> SectionHolder(ItemSectionBinding.inflate(inflater, parent, false), onEvent)
            TYPE_TOGGLE -> ToggleHolder(ItemSwitchBinding.inflate(inflater, parent, false), onEvent)
            TYPE_SLIDER -> SliderHolder(ItemSliderBinding.inflate(inflater, parent, false), onEvent)
            TYPE_CHOICE -> ChoiceHolder(ItemChoiceBinding.inflate(inflater, parent, false), onEvent)
            TYPE_TEXT -> TextHolder(ItemTextBinding.inflate(inflater, parent, false), onEvent)
            TYPE_ACTION -> ActionHolder(ItemActionBinding.inflate(inflater, parent, false), onEvent)
            else -> NoteHolder(ItemNoteBinding.inflate(inflater, parent, false), onEvent)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun onBindViewHolder(holder: Holder<*>, position: Int) {
        (holder as Holder<SettingItem>).bind(getItem(position))
    }

    abstract class Holder<T : SettingItem>(
        view: View,
        protected val onEvent: (SettingEvent) -> Unit,
    ) : RecyclerView.ViewHolder(view) {
        abstract fun bind(item: T)
    }

    private class HeroHolder(
        private val binding: ItemHeroBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Hero>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Hero) {
            val format = NumberFormat.getIntegerInstance()
            binding.total.text = format.format(item.total)
            binding.cn.text = "国内版 ${format.format(item.cn)}"
            binding.intl.text = "国际版 ${format.format(item.intl)}"
            binding.caption.text = item.caption

            val (background, icon, label) = when (item.health) {
                Health.ACTIVE -> Triple(R.drawable.bg_hero_active, R.drawable.ic_check_circle, "运行中")
                Health.UNVERIFIED -> Triple(R.drawable.bg_hero_unverified, R.drawable.ic_help_circle, "未验证")
                Health.ERROR -> Triple(R.drawable.bg_hero_error, R.drawable.ic_cancel_circle, "异常")
            }
            binding.root.setBackgroundResource(background)
            binding.badgeIcon.setImageResource(icon)
            binding.badgeText.text = label
        }
    }

    private class StatusHolder(
        private val binding: ItemStatusBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Status>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Status) {
            binding.title.text = item.title
            binding.detail.text = item.detail
            binding.icon.setImageResource(
                when (item.health) {
                    Health.ACTIVE -> R.drawable.ic_check_circle
                    Health.UNVERIFIED -> R.drawable.ic_help_circle
                    Health.ERROR -> R.drawable.ic_cancel_circle
                },
            )
            val color = when (item.health) {
                Health.ACTIVE -> MaterialColors.getColor(
                    binding.icon,
                    com.google.android.material.R.attr.colorPrimary,
                )
                Health.UNVERIFIED -> ContextCompat.getColor(binding.icon.context, R.color.status_warn)
                Health.ERROR -> MaterialColors.getColor(
                    binding.icon,
                    com.google.android.material.R.attr.colorError,
                )
            }
            binding.icon.imageTintList = ColorStateList.valueOf(color)
        }
    }

    private class SectionHolder(
        private val binding: ItemSectionBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Section>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Section) {
            binding.title.text = item.title
            binding.subtitle.text = item.subtitle
            binding.subtitle.visibility = if (item.subtitle.isBlank()) View.GONE else View.VISIBLE
            if (item.icon == 0) {
                binding.icon.visibility = View.GONE
            } else {
                binding.icon.visibility = View.VISIBLE
                binding.icon.setImageResource(item.icon)
            }
        }
    }

    private class ToggleHolder(
        private val binding: ItemSwitchBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Toggle>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Toggle) {
            binding.title.text = item.title
            binding.summary.text = item.summary
            binding.badge.text = item.badge.orEmpty()
            binding.badge.visibility = if (item.badge.isNullOrBlank()) View.GONE else View.VISIBLE

            // 先摘监听再赋值，避免复用时把绑定当成用户操作
            binding.switchView.setOnCheckedChangeListener(null)
            binding.switchView.isChecked = item.value
            binding.switchView.setOnCheckedChangeListener { _, checked ->
                if (checked != item.value) onEvent(SettingEvent.Toggled(item.key, checked))
            }
            binding.root.setOnClickListener {
                onEvent(SettingEvent.Toggled(item.key, !item.value))
            }
            binding.root.isClickable = true
        }
    }

    private class SliderHolder(
        private val binding: ItemSliderBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Slider>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Slider) {
            binding.title.text = item.title
            binding.summary.text = item.summary
            binding.value.text = item.valueText

            val slider = binding.slider
            slider.clearOnChangeListeners()
            slider.valueFrom = item.min.toFloat()
            slider.valueTo = item.max.toFloat()
            slider.stepSize = item.step.toFloat()
            val aligned = item.min + ((item.value - item.min).toFloat() / item.step).roundToInt() * item.step
            slider.value = aligned.toFloat().coerceIn(item.min.toFloat(), item.max.toFloat())
            slider.addOnChangeListener { _, value, fromUser ->
                if (fromUser) onEvent(SettingEvent.SliderMoved(item.key, value.roundToInt()))
            }
        }
    }

    private class ChoiceHolder(
        private val binding: ItemChoiceBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Choice>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Choice) {
            binding.title.text = item.title
            binding.summary.text = item.summary

            val group = binding.chips
            group.setOnCheckedStateChangeListener(null)
            group.removeAllViews()
            val inflater = LayoutInflater.from(group.context)
            item.options.forEach { option ->
                val chip = inflater.inflate(R.layout.chip_choice, group, false) as Chip
                chip.text = option.label
                chip.isChecked = option.value == item.selected
                chip.id = View.generateViewId()
                chip.tag = option.value
                group.addView(chip)
            }
            group.setOnCheckedStateChangeListener { g, checkedIds ->
                val chip = g.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
                    ?: return@setOnCheckedStateChangeListener
                val value = chip.tag as? String ?: return@setOnCheckedStateChangeListener
                if (value != item.selected) onEvent(SettingEvent.Chosen(item.key, value))
            }
        }
    }

    private class TextHolder(
        private val binding: ItemTextBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.TextRow>(binding.root, onEvent) {
        override fun bind(item: SettingItem.TextRow) {
            binding.title.text = item.title
            binding.preview.text = item.preview
            binding.summary.text = item.summary
            binding.root.setOnClickListener { onEvent(SettingEvent.EditRequested(item.key)) }
        }
    }

    private class ActionHolder(
        private val binding: ItemActionBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Action>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Action) {
            binding.title.text = item.title
            binding.summary.text = item.summary
            binding.icon.setImageResource(item.icon)

            val attr = if (item.destructive) {
                com.google.android.material.R.attr.colorError
            } else {
                com.google.android.material.R.attr.colorOnSurfaceVariant
            }
            val color = MaterialColors.getColor(binding.icon, attr)
            binding.icon.imageTintList = ColorStateList.valueOf(color)
            if (item.destructive) binding.title.setTextColor(color)
            binding.root.setOnClickListener { onEvent(SettingEvent.ActionClicked(item.key)) }
        }
    }

    private class NoteHolder(
        private val binding: ItemNoteBinding,
        onEvent: (SettingEvent) -> Unit,
    ) : Holder<SettingItem.Note>(binding.root, onEvent) {
        override fun bind(item: SettingItem.Note) {
            binding.text.text = item.text
        }
    }

    private companion object {
        const val TYPE_HERO = 0
        const val TYPE_STATUS = 1
        const val TYPE_SECTION = 2
        const val TYPE_TOGGLE = 3
        const val TYPE_SLIDER = 4
        const val TYPE_CHOICE = 5
        const val TYPE_TEXT = 6
        const val TYPE_ACTION = 7
        const val TYPE_NOTE = 8

        val DIFF = object : DiffUtil.ItemCallback<SettingItem>() {
            override fun areItemsTheSame(oldItem: SettingItem, newItem: SettingItem): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: SettingItem, newItem: SettingItem): Boolean =
                oldItem.signature == newItem.signature
        }
    }
}
