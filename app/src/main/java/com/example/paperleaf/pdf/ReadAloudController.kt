package com.example.paperleaf.pdf

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

data class OfflineVoiceOption(
    val name: String,
    val displayLabel: String,
    val languageTag: String
)

data class ReadAloudState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val speechRate: Float = 1.0f,
    val currentPageIndex: Int = 0,
    val availableOfflineVoices: List<OfflineVoiceOption> = emptyList(),
    val selectedVoiceName: String? = null,
    val statusMessage: String? = null
)

/**
 * Strictly offline Android [TextToSpeech] controller (`CAN-AUDIO-001`, `CAN-AUDIO-002`).
 * Lists and selects ONLY installed voices with `!voice.isNetworkConnectionRequired` so Paperleaf
 * never silently downloads voice data or sends text to a remote speech server.
 */
class ReadAloudController(
    context: Context
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var installedVoicesByName: Map<String, Voice> = emptyMap()
    private var onPageFinishedCallback: (() -> Unit)? = null

    private val _state = MutableStateFlow(ReadAloudState())
    val state: StateFlow<ReadAloudState> = _state.asStateFlow()

    fun preloadOfflineVoices(preferredVoiceName: String? = null) {
        ensureInitialized(preferredVoiceName = preferredVoiceName, onReadyAction = null)
    }

    private fun ensureInitialized(
        preferredVoiceName: String? = null,
        onReadyAction: (() -> Unit)? = null
    ) {
        if (tts != null && _state.value.isReady) {
            if (!preferredVoiceName.isNullOrBlank()) {
                applyVoiceInternal(preferredVoiceName)
            }
            onReadyAction?.invoke()
            return
        }
        if (tts != null) return

        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                val offlineVoices = runCatching {
                    engine?.voices
                        ?.filter { !it.isNetworkConnectionRequired }
                        ?.sortedWith(compareBy({ it.locale.displayName }, { it.name }))
                        .orEmpty()
                }.getOrDefault(emptyList())

                installedVoicesByName = offlineVoices.associateBy { it.name }
                val options = offlineVoices.map { voice ->
                    OfflineVoiceOption(
                        name = voice.name,
                        displayLabel = "${voice.locale.displayLanguage} (${voice.locale.country.ifBlank { voice.locale.toLanguageTag() }})",
                        languageTag = voice.locale.toLanguageTag()
                    )
                }

                val initialVoice = preferredVoiceName?.let { installedVoicesByName[it] }
                    ?: offlineVoices.firstOrNull { it.locale.language == Locale.getDefault().language }
                    ?: offlineVoices.firstOrNull()

                if (initialVoice != null) {
                    runCatching { engine?.voice = initialVoice }
                } else {
                    runCatching { engine?.language = Locale.getDefault() }
                }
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
                            it.copy(
                                isSpeaking = false,
                                statusMessage = "Offline speech engine could not read this page."
                            )
                        }
                    }
                })
                _state.update {
                    it.copy(
                        isReady = true,
                        availableOfflineVoices = options,
                        selectedVoiceName = initialVoice?.name,
                        statusMessage = if (options.isEmpty()) {
                            "No installed offline Text-to-Speech voices detected on this device."
                        } else null
                    )
                }
                onReadyAction?.invoke()
            } else {
                _state.update {
                    it.copy(
                        isReady = false,
                        isSpeaking = false,
                        statusMessage = "Offline Text-to-Speech engine is unavailable on this device."
                    )
                }
            }
        }
    }

    fun selectVoice(voiceName: String): Boolean {
        val applied = applyVoiceInternal(voiceName)
        if (!applied) {
            _state.update {
                it.copy(statusMessage = "Selected voice is not installed offline on this device.")
            }
        }
        return applied
    }

    private fun applyVoiceInternal(voiceName: String): Boolean {
        val voice = installedVoicesByName[voiceName] ?: return false
        if (voice.isNetworkConnectionRequired) return false
        runCatching { tts?.voice = voice }
        _state.update { it.copy(selectedVoiceName = voice.name, statusMessage = null) }
        return true
    }

    fun speakPage(
        pageIndex: Int,
        text: String,
        preferredVoiceName: String? = null,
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

        ensureInitialized(preferredVoiceName = preferredVoiceName) {
            val engine = tts ?: return@ensureInitialized
            if (installedVoicesByName.isEmpty() && _state.value.availableOfflineVoices.isEmpty()) {
                val langSupport = runCatching { engine.isLanguageAvailable(Locale.getDefault()) }
                    .getOrDefault(TextToSpeech.LANG_MISSING_DATA)
                if (langSupport < TextToSpeech.LANG_AVAILABLE) {
                    _state.update {
                        it.copy(
                            isSpeaking = false,
                            statusMessage = "No installed offline TTS voice is available for this language."
                        )
                    }
                    return@ensureInitialized
                }
            }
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
        installedVoicesByName = emptyMap()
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
