package com.jido.drive.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.widget.PopupMenu
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.databinding.DialogAppDrawerBinding
import com.jido.drive.databinding.ItemAppGridBinding
import com.jido.drive.model.AppItem
import com.jido.drive.model.PaneSide
import com.jido.drive.ui.theme.CarDimens
import com.jido.drive.ui.theme.CarResponsive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppDrawerDialog(
    context: Context,
    private val appRepo: AppRepository,
    private val pickerTitle: String? = null,
    private val onAppPicked: ((AppItem) -> Unit)? = null,
    private val onOpenFullscreen: (AppItem) -> Unit,
    private val onAssignToPane: (AppItem, PaneSide) -> Unit,
    private val onPinToDock: (AppItem) -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private lateinit var binding: DialogAppDrawerBinding
    private var allApps: List<AppItem> = emptyList()
    private lateinit var adapter: AppGridAdapter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogAppDrawerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val dimens = CarResponsive.compute(context)
        val dm = context.resources.displayMetrics

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dialogW = (dm.widthPixels * dimens.dialogWidthFraction).toInt()
                .coerceAtMost(dimens.dialogMaxWidthPx)
            setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // Responsive RecyclerView height & search width (prevents COMPACT 800x480 clipping)
        binding.rvApps.layoutParams = binding.rvApps.layoutParams.apply {
            height = (dm.heightPixels * 0.50f).toInt()
                .coerceIn(dimens.dpToPx(context, 150), dimens.dpToPx(context, 380))
        }
        binding.etSearchApp.layoutParams = binding.etSearchApp.layoutParams.apply {
            width = (dm.widthPixels * 0.22f).toInt()
                .coerceIn(dimens.dpToPx(context, 120), dimens.dpToPx(context, 220))
        }

        binding.tvDrawerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, dimens.dialogTitleSp)

        if (pickerTitle != null) {
            binding.tvDrawerTitle.text = pickerTitle
            binding.tvDrawerSubtitle.text = "Chạm để chọn ứng dụng"
        }

        binding.btnCloseDrawer.setOnClickListener { dismiss() }

        val firstPaneLabel = if (dimens.isPortrait) "Đưa vào Ô trên" else "Đưa vào Ô trái"
        val secondPaneLabel = if (dimens.isPortrait) "Đưa vào Ô dưới" else "Đưa vào Ô phải"

        adapter = AppGridAdapter(
            items = emptyList(),
            dimens = dimens,
            onClick = { item ->
                if (onAppPicked != null) {
                    onAppPicked.invoke(item)
                } else {
                    onOpenFullscreen(item)
                }
                dismiss()
            },
            onLongClick = { view, item ->
                if (onAppPicked != null) return@AppGridAdapter
                val popup = PopupMenu(context, view)
                popup.menu.add(0, 1, 0, firstPaneLabel)
                popup.menu.add(0, 2, 1, secondPaneLabel)
                popup.menu.add(0, 3, 2, "Ghim lên thanh Dock")
                popup.menu.add(0, 4, 3, "Gỡ cài đặt")
                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        1 -> {
                            onAssignToPane(item, PaneSide.LEFT)
                            dismiss()
                        }
                        2 -> {
                            onAssignToPane(item, PaneSide.RIGHT)
                            dismiss()
                        }
                        3 -> {
                            onPinToDock(item)
                        }
                        4 -> {
                            val uninstallIntent = Intent(
                                Intent.ACTION_DELETE,
                                Uri.parse("package:${item.packageName}")
                            )
                            context.startActivity(uninstallIntent)
                            dismiss()
                        }
                    }
                    true
                }
                popup.show()
            }
        )

        binding.rvApps.layoutManager = GridLayoutManager(context, dimens.drawerSpanCount)
        binding.rvApps.adapter = adapter

        // Load fresh app list off the main thread so install/uninstall changes are always reflected
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                appRepo.getInstalledApps(forceRefresh = true)
            }
            allApps = loaded
            applyFilter(binding.etSearchApp.text?.toString().orEmpty())
        }

        binding.etSearchApp.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        adapter.update(filtered)
    }

    override fun onStop() {
        scope.cancel()
        super.onStop()
    }

    private class AppGridAdapter(
        private var items: List<AppItem>,
        private val dimens: CarDimens,
        private val onClick: (AppItem) -> Unit,
        private val onLongClick: (android.view.View, AppItem) -> Unit
    ) : RecyclerView.Adapter<AppGridAdapter.VH>() {

        inner class VH(val binding: ItemAppGridBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemAppGridBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            val iconPx = dimens.dpToPx(parent.context, dimens.drawerIconSizeDp)
            b.ivAppIcon.layoutParams = b.ivAppIcon.layoutParams.apply {
                width = iconPx
                height = iconPx
            }
            b.tvAppName.setTextSize(TypedValue.COMPLEX_UNIT_SP, dimens.drawerLabelSp)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.binding.ivAppIcon.setImageDrawable(item.icon)
            holder.binding.tvAppName.text = item.label
            holder.binding.root.setOnClickListener { onClick(item) }
            holder.binding.root.setOnLongClickListener {
                onLongClick(it, item)
                true
            }
        }

        override fun getItemCount(): Int = items.size

        fun update(newItems: List<AppItem>) {
            items = newItems
            notifyDataSetChanged()
        }
    }
}
