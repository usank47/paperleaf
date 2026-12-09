package com.example.paperleaf.pdf

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

data class ReadAloudState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val speechRate: Float = 1.0f,
    val currentPageIndex: Int = 0,
    val statusMessage: String? = null
)

/**
 * Offline Android [TextToSpeech] controller for reading extracted PDF page text aloud
 * with speed adjustment and automatic page-completion notification.
 */
class ReadAloudController(
    context: Context
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var onPageFinishedCallback: (() -> Unit)? = null

    private val _state = MutableStateFlow(ReadAloudState())
    val state: StateFlow<ReadAloudState> = _state.asStateFlow()

    private fun ensureInitialized(onReadyAction: (() -> Unit)? = null) {
        if (tts != null && _state.value.isReady) {
            onReadyAction?.invoke()
            return
        }
        if (tts != null) return

        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                engine?.language = Locale.getDefault()
                engine?.setSpeechRate(_state.value.speechRate)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.update { it.copy(isSpeaking = true, statusMessage = null) }
                    }

                    override fun onDone(utteranceId: String?) {
                        _state.update { it.copy(isSpeaking = false) }
                        if (utteranceId?.endsWith("_LAST") == true) {
                            onPageFinishedCallback?.invoke()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.update {
                            it.copy(isSpeaking = false, statusMessage = "Speech engine could not read this page.")
                        }
                    }
                })
                _state.update { it.copy(isReady = true, statusMessage = null) }
                onReadyAction?.invoke()
            } else {
                _state.update {
                    it.copy(isReady = false, isSpeaking = false, statusMessage = "Text-to-Speech unavailable on this device.")
                }
            }
        }
    }

    fun speakPage(
        pageIndex: Int,
        text: String,
        onPageFinished: () -> Unit = {}
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            _state.update {
                it.copy(
                    isSpeaking = false,
                    currentPageIndex = pageIndex,
                    statusMessage = "No selectable text found on page ${pageIndex + 1}. Run Offline OCR for scanned pages."
                )
            }
            return
        }
        onPageFinishedCallback = onPageFinished
        _state.update { it.copy(currentPageIndex = pageIndex, statusMessage = null) }

        ensureInitialized {
            val engine = tts ?: return@ensureInitialized
            engine.stop()
            engine.setSpeechRate(_state.value.speechRate)

            val chunks = chunkForTts(clean)
            val batchId = UUID.randomUUID().toString()
            chunks.forEachIndexed { idx, chunk ->
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val suffix = if (idx == chunks.lastIndex) "_LAST" else "_$idx"
                engine.speak(chunk, queueMode, null, "$batchId$suffix")
            }
            _state.update { it.copy(isSpeaking = true) }
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 2.2f)
        _state.update { it.copy(speechRate = clamped) }
        tts?.setSpeechRate(clamped)
    }

    fun stop() {
        onPageFinishedCallback = null
        tts?.stop()
        _state.update { it.copy(isSpeaking = false) }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        _state.update { it.copy(isReady = false, isSpeaking = false) }
    }

    private fun chunkForTts(text: String, maxChunkLen: Int = 1800): List<String> {
        if (text.length <= maxChunkLen) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val end = (start + maxChunkLen).coerceAtMost(text.length)
            val breakAt = if (end < text.length) {
                text.lastIndexOf('.', end).takeIf { it > start + 200 }
                    ?: text.lastIndexOf(' ', end).takeIf { it > start + 200 }
                    ?: end
            } else {
                end
            }
            result.add(text.substring(start, breakAt).trim())
            start = breakAt
        }
        return result.filter { it.isNotEmpty() }
    }
}
