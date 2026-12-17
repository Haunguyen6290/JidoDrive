package com.jido.drive.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.data.PrefsManager
import com.jido.drive.databinding.DialogLayoutBinding
import com.jido.drive.databinding.ItemPresetBinding
import com.jido.drive.model.PaneModule
import com.jido.drive.model.SplitPreset
import com.jido.drive.ui.theme.CarResponsive

class LayoutDialog(
    context: Context,
    private val prefs: PrefsManager,
    private val appRepo: AppRepository,
    private val onRatioPreview: (Int) -> Unit,
    private val onCommitRelaunch: () -> Unit,
    private val onSwapPanes: () -> Unit,
    private val onApplyPreset: (SplitPreset) -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private lateinit var binding: DialogLayoutBinding
    private lateinit var presetAdapter: PresetAdapter
    private lateinit var ratioButtons: Map<Int, TextView>
    private var ratioChanged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogLayoutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val dimens = CarResponsive.compute(context)
        val dm = context.resources.displayMetrics

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dialogW = (dm.widthPixels * dimens.dialogWidthFraction).toInt()
                .coerceAtMost(dimens.dialogMaxWidthPx)
            setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // Responsive preset list height for COMPACT 800x480 / 1280x480 screens
        binding.rvPresets.layoutParams = binding.rvPresets.layoutParams.apply {
            height = (dm.heightPixels * 0.28f).toInt()
                .coerceIn(dimens.dpToPx(context, 100), dimens.dpToPx(context, 220))
        }

        binding.tvSwapLabel.text = if (dimens.isPortrait) {
            "Hoán đổi trên ⇅ dưới"
        } else {
            "Hoán đổi trái ⇄ phải"
        }

        binding.btnCloseLayout.setOnClickListener { dismiss() }

        ratioButtons = mapOf(
            30 to binding.btnRatio30,
            40 to binding.btnRatio40,
            50 to binding.btnRatio50,
            60 to binding.btnRatio60,
            70 to binding.btnRatio70
        )

        ratioButtons.forEach { (ratio, tv) ->
            tv.setOnClickListener {
                prefs.splitRatioPercent = ratio
                highlightRatio(ratio)
                ratioChanged = true
                onRatioPreview(ratio)
            }
        }
        highlightRatio(prefs.splitRatioPercent)

        binding.btnSwapPanes.setOnClickListener {
            ratioChanged = false
            dismiss()
            onSwapPanes()
        }

        binding.btnSavePreset.setOnClickListener {
            val left = prefs.leftPanePackage.orEmpty()
            val right = prefs.rightPanePackage.orEmpty()
            if (left.isBlank() && right.isBlank()) {
                Toast.makeText(context, "Hãy chọn ít nhất 1 ứng dụng trước khi lưu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.addPreset(left, right, prefs.splitRatioPercent)
            refreshPresets()
            Toast.makeText(context, "Đã lưu bộ cài sẵn!", Toast.LENGTH_SHORT).show()
        }

        presetAdapter = PresetAdapter(
            appRepo = appRepo,
            onApply = { preset ->
                ratioChanged = false
                dismiss()
                onApplyPreset(preset)
            },
            onToggleStar = { preset ->
                prefs.toggleBootPreset(preset.id)
                refreshPresets()
            },
            onDelete = { preset ->
                prefs.deletePreset(preset.id)
                refreshPresets()
            }
        )

        binding.rvPresets.layoutManager = LinearLayoutManager(context)
        binding.rvPresets.adapter = presetAdapter
        refreshPresets()

        // Relaunch Freeform windows only after dialog closes so they never cover the dialog
        setOnDismissListener {
            if (ratioChanged) {
                onCommitRelaunch()
            }
        }
    }

    private fun highlightRatio(selected: Int) {
        val closest = ratioButtons.keys.minByOrNull { kotlin.math.abs(it - selected) } ?: 50
        ratioButtons.forEach { (ratio, tv) ->
            tv.setBackgroundResource(
                if (ratio == closest) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline
            )
        }
    }

    private fun refreshPresets() {
        val list = prefs.getPresets()
        presetAdapter.submit(list)
        binding.tvNoPresets.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.rvPresets.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    private class PresetAdapter(
        private val appRepo: AppRepository,
        private val onApply: (SplitPreset) -> Unit,
        private val onToggleStar: (SplitPreset) -> Unit,
        private val onDelete: (SplitPreset) -> Unit
    ) : RecyclerView.Adapter<PresetAdapter.VH>() {

        private var items: List<SplitPreset> = emptyList()

        inner class VH(val binding: ItemPresetBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemPresetBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = items[position]
            val leftLabel = PaneModule.fromId(p.leftPackage)?.displayName
                ?: appRepo.getAppLabel(p.leftPackage).ifBlank { "Trống" }
            val rightLabel = PaneModule.fromId(p.rightPackage)?.displayName
                ?: appRepo.getAppLabel(p.rightPackage).ifBlank { "Trống" }

            val leftIcon = appRepo.getAppIcon(p.leftPackage)
            val rightIcon = appRepo.getAppIcon(p.rightPackage)
            if (leftIcon != null) holder.binding.ivPresetLeft.setImageDrawable(leftIcon)
            else holder.binding.ivPresetLeft.setImageResource(R.drawable.jido_orb_idle)
            if (rightIcon != null) holder.binding.ivPresetRight.setImageDrawable(rightIcon)
            else holder.binding.ivPresetRight.setImageResource(R.drawable.jido_orb_idle)
            holder.binding.tvPresetTitle.text = "$leftLabel  |  $rightLabel"
            val bootTag = if (p.isBootDefault) " · mở khi bật máy" else ""
            holder.binding.tvPresetMeta.text = "${p.leftRatioPercent}:${p.rightRatioPercent}$bootTag"
            holder.binding.btnPresetStar.setImageResource(
                if (p.isBootDefault) R.drawable.ic_star else R.drawable.ic_star_outline
            )

            holder.binding.root.setOnClickListener { onApply(p) }
            holder.binding.btnPresetStar.setOnClickListener { onToggleStar(p) }
            holder.binding.btnPresetDelete.setOnClickListener { onDelete(p) }
        }

        override fun getItemCount(): Int = items.size

        fun submit(newItems: List<SplitPreset>) {
            items = newItems
            notifyDataSetChanged()
        }
    }
}
