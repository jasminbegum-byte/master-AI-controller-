package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "AndroidVoiceEngine"

data class DeviceVoiceInfo(
    val name: String,
    val localeTag: String,
    val isNetworkRequired: Boolean
)

class AndroidVoiceEngine(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<DeviceVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<DeviceVoiceInfo>> = _availableVoices.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    val bnLocale = Locale.forLanguageTag("bn-BD")
                    val res = tts?.setLanguage(bnLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                    refreshVoices()
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status $status")
                }
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TTS", e)
        }
    }

    private fun refreshVoices() {
        val voices = try {
            tts?.voices?.map { v: Voice ->
                DeviceVoiceInfo(
                    name = v.name,
                    localeTag = v.locale.toLanguageTag(),
                    isNetworkRequired = v.isNetworkConnectionRequired
                )
            }?.sortedWith(
                compareByDescending<DeviceVoiceInfo> { it.localeTag.startsWith("bn") }
                    .thenBy { it.localeTag }
                    .thenBy { it.name }
            ) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        _availableVoices.value = voices
    }

    fun selectVoiceByName(name: String) {
        val voice = tts?.voices?.firstOrNull { it.name == name } ?: return
        tts?.voice = voice
    }

    fun speak(text: String, languageCode: String = "bn") {
        if (!ttsReady || text.isBlank()) return
        val locale = if (languageCode == "bn") Locale.forLanguageTag("bn-BD") else Locale.US
        val langResult = tts?.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (languageCode == "bn") tts?.setLanguage(Locale.forLanguageTag("bn-IN"))
        }
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    suspend fun synthesizeToWavFile(
        text: String,
        languageCode: String,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.Main) {
        if (!ttsReady) {
            return@withContext Result.failure(IllegalStateException("Device Text-to-Speech engine not ready."))
        }
        val locale = if (languageCode == "bn") Locale.forLanguageTag("bn-BD") else Locale.US
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (languageCode == "bn") tts?.setLanguage(Locale.forLanguageTag("bn-IN"))
        }
        suspendCancellableCoroutine { cont ->
            val utteranceId = "synth_${UUID.randomUUID()}"
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Result.success(targetFile))
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("TTS file synthesis failed.")))
                    }
                }
            })
            val params = Bundle()
            val status = tts?.synthesizeToFile(text, params, targetFile, utteranceId)
            if (status != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(Result.failure(IllegalStateException("TTS synthesizeToFile returned error $status")))
            }
        }
    }

    fun startListening(
        languageCode: String,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            val msg = "Speech recognition service is not available on this device."
            _voiceError.value = msg
            onError(msg)
            return
        }
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _voiceError.value = null
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }
                    override fun onError(error: Int) {
                        _isListening.value = false
                        val msg = "Speech recognition error ($error)"
                        _voiceError.value = msg
                        onError(msg)
                    }
                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty()
                        if (text.isNotBlank()) onFinalResult(text)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty()
                        if (text.isNotBlank()) onPartialResult(text)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (languageCode == "bn") "bn-BD" else "en-US")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            onError(e.localizedMessage ?: "Failed to start microphone recognition.")
        }
    }

    fun stopListening() {
        _isListening.value = false
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
    }

    fun playAudioFile(path: String) {
        stopAudioPlayback()
        try {
            val file = File(path)
            if (!file.exists()) {
                _voiceError.value = "Audio file not found: $path"
                return
            }
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _playingPath.value = null
                    release()
                    mediaPlayer = null
                }
                setOnErrorListener { _, what, extra ->
                    _playingPath.value = null
                    _voiceError.value = "Playback error ($what/$extra)"
                    true
                }
                prepare()
                start()
            }
            _playingPath.value = path
        } catch (e: Exception) {
            _playingPath.value = null
            _voiceError.value = e.localizedMessage ?: "Cannot play audio file."
        }
    }

    fun stopAudioPlayback() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        _playingPath.value = null
    }

    fun release() {
        stopAudioPlayback()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
    }
}
