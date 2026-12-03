package com.novabeat.music.core.model

/**
 * 音源导入的可见进度与结果。
 *
 * 放在设置面板内持久显示，不依赖会被 ModalBottomSheet 盖住的主 Scaffold Snackbar。
 * progress 为 0f..1f 的确定性进度；finished 后仍保留结果文字，直到用户点关闭。
 */
data class SourceImportState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val stage: String = "",
    val finished: Boolean = false,
    val success: Boolean = false,
    val message: String = "",
) {
    companion object {
        val IDLE = SourceImportState()
        fun running(progress: Float, stage: String) =
            SourceImportState(active = true, progress = progress.coerceIn(0f, 1f), stage = stage)
        fun done(success: Boolean, message: String) =
            SourceImportState(active = false, progress = 1f, finished = true, success = success, message = message)
    }
}
