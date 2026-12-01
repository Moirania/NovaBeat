package com.novabeat.podcast.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.novabeat.podcast.core.model.ContentType
import com.novabeat.podcast.core.model.Destination
import com.novabeat.podcast.core.model.LibraryFilter
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.model.ThemeMode

/**
 * 第一阶段：UI 状态集中管理，播放进度暂不自动推进。
 * 接入 Media3 服务后，进度会拆成独立 StateFlow，不并入本对象。
 */
class NovaBeatViewModel : ViewModel() {

    var destination by mutableStateOf(Destination.HOME)
        private set
    var contentType by mutableStateOf(ContentType.PODCAST)
        private set
    var showPlayer by mutableStateOf(false)
        private set
    var detailPodcastId by mutableStateOf<String?>(null)
        private set
    var showSponsor by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var subscribedIds by mutableStateOf(setOf("p1", "p2", "p3", "p5"))
        private set
    var themeMode by mutableStateOf(ThemeMode.DARK)
        private set
    var reduceMotionByUser by mutableStateOf(false)
        private set
    var speed by mutableStateOf(1.0f)
        private set
    var sleepTimerMin by mutableStateOf(0)
        private set
    var libraryFilter by mutableStateOf(LibraryFilter.SUBSCRIBED)
        private set
    var gridView by mutableStateOf(true)
        private set
    var downloadToPublic by mutableStateOf(true)
        private set
    var query by mutableStateOf("")
        private set
    var history by mutableStateOf(SampleData.history)
        private set
    var positionMs by mutableStateOf(SampleData.current.positionMs)
        private set
    var previewPositionMs by mutableStateOf<Long?>(null)
        private set
    var infoText by mutableStateOf<String?>(null)
        private set

    fun selectDestination(value: Destination) {
        destination = value
        detailPodcastId = null
        showSponsor = false
    }

    fun updateContentType(value: ContentType) { contentType = value }
    fun openPlayer() { showPlayer = true }
    fun closePlayer() { showPlayer = false }
    fun openDetail(id: String) { detailPodcastId = id }
    fun closeDetail() { detailPodcastId = null }
    fun openSponsor() { showSponsor = true }
    fun closeSponsor() { showSponsor = false }
    fun togglePlay() { isPlaying = !isPlaying }

    fun toggleSubscribe(id: String) {
        subscribedIds = if (id in subscribedIds) subscribedIds - id else subscribedIds + id
    }

    fun updateThemeMode(value: ThemeMode) { themeMode = value }
    fun updateReduceMotionByUser(value: Boolean) { reduceMotionByUser = value }
    fun updateSpeed(value: Float) { speed = value }
    fun setSleepTimer(value: Int) { sleepTimerMin = value }
    fun updateLibraryFilter(value: LibraryFilter) { libraryFilter = value }
    fun toggleGridView() { gridView = !gridView }
    fun updateDownloadToPublic(value: Boolean) { downloadToPublic = value }
    fun updateQuery(value: String) { query = value }

    fun removeHistory(word: String) { history = history - word }

    fun clearHistory() { history = emptyList() }

    fun addHistory(word: String) {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return
        history = listOf(trimmed) + (history - trimmed).take(11)
    }

    fun onPreviewPosition(value: Float) { previewPositionMs = value.toLong() }

    fun commitSeek() {
        previewPositionMs?.let { positionMs = it }
        previewPositionMs = null
    }

    fun skipBy(deltaMs: Long) {
        val base = previewPositionMs ?: positionMs
        positionMs = (base + deltaMs).coerceIn(0, SampleData.current.durationMs)
        previewPositionMs = null
    }

    fun showInfo(text: String) { infoText = text }
    fun clearInfo() { infoText = null }
}
