package com.jido.drive.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.Window
import com.jido.drive.BuildConfig
import com.jido.drive.R
import com.jido.drive.databinding.DialogUpdateBinding
import com.jido.drive.extension.OtaUpdateManager
import com.jido.drive.extension.UpdateInfo
import com.jido.drive.ui.theme.CarResponsive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class UpdateDialog(
    context: Context,
    private val updateInfo: UpdateInfo
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private lateinit var binding: DialogUpdateBinding
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var downloadJob: Job? = null
    private var downloadedApk: File? = null
    private var isDownloading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogUpdateBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val dimens = CarResponsive.compute(context)
        val dm = context.resources.displayMetrics
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dialogW = (dm.widthPixels * dimens.dialogWidthFraction).toInt()
                .coerceAtMost(dimens.dpToPx(context, 560))
            setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        binding.tvUpdateTitle.text = "Có bản cập nhật Jido Drive v${updateInfo.versionName}"
        binding.tvUpdateSubtitle.text = "Bản hiện tại: v${BuildConfig.VERSION_NAME} → v${updateInfo.versionName}"
        binding.tvReleaseNotes.text = updateInfo.releaseNotes.ifBlank {
            "Cải thiện hiệu năng, độ mượt chia đôi màn hình và sửa lỗi cho Android Box."
        }

        binding.btnCloseUpdate.setOnClickListener {
            cancelAndDismiss()
        }
        binding.btnUpdateLater.setOnClickListener {
            cancelAndDismiss()
        }

        binding.btnUpdateNow.setOnClickListener {
            startDownloadOrInstall()
        }
    }

    private fun cancelAndDismiss() {
        downloadJob?.cancel()
        downloadJob = null
        isDownloading = false
        dismiss()
    }

    private fun startDownloadOrInstall() {
        if (isDownloading) return

        val existing = downloadedApk
        if (existing != null && existing.exists()) {
            val launched = OtaUpdateManager.installApk(context, existing)
            if (launched) {
                dismiss()
            } else {
                showStatus("Hãy bật quyền 'Cho phép từ nguồn này' rồi quay lại bấm Cài đặt ngay.")
            }
            return
        }

        isDownloading = true
        binding.btnUpdateNow.isEnabled = false
        binding.btnUpdateNow.text = "Đang tải..."
        binding.btnUpdateLater.text = "Hủy tải"
        binding.progressContainer.visibility = View.VISIBLE
        binding.tvUpdateStatus.visibility = View.GONE
        binding.pbDownload.isIndeterminate = false
        binding.pbDownload.progress = 0
        binding.tvProgressText.text = "Đang tải: 0%"

        downloadJob = scope.launch {
            val result = OtaUpdateManager.downloadApk(context, updateInfo.downloadUrl) { percent ->
                binding.root.post {
                    if (percent < 0) {
                        binding.pbDownload.isIndeterminate = true
                        binding.tvProgressText.text = "Đang tải..."
                    } else {
                        binding.pbDownload.isIndeterminate = false
                        binding.pbDownload.progress = percent
                        binding.tvProgressText.text = "Đang tải: $percent%"
                    }
                }
            }

            isDownloading = false
            binding.btnUpdateNow.isEnabled = true
            binding.btnUpdateLater.text = "Để sau"

            result.onSuccess { apkFile ->
                downloadedApk = apkFile
                binding.btnUpdateNow.text = "Cài đặt ngay"
                val launched = OtaUpdateManager.installApk(context, apkFile)
                if (launched) {
                    dismiss()
                } else {
                    showStatus("Đã tải xong! Hãy bật quyền 'Cài đặt ứng dụng không rõ nguồn gốc' rồi bấm 'Cài đặt ngay'.")
                }
            }.onFailure { err ->
                binding.btnUpdateNow.text = "Thử tải lại"
                showStatus(err.localizedMessage ?: "Không tải được bản cập nhật. Kiểm tra kết nối mạng.")
            }
        }
    }

    private fun showStatus(msg: String) {
        binding.tvUpdateStatus.text = msg
        binding.tvUpdateStatus.visibility = View.VISIBLE
    }

    override fun onStop() {
        scope.cancel()
        super.onStop()
    }
}
