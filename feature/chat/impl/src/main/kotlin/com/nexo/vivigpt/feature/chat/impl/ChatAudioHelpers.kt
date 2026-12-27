package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.util.Locale

@Stable
internal class ViviVoiceBridge(
    private val context: Context,
    private val onTranscript: (String) -> Unit,
    private val onActiveChange: (Boolean) -> Unit,
    private val onUnavailable: () -> Unit,
    private val onRmsNormalized: (Float) -> Unit = {},
) {
    private var recognizer: SpeechRecognizer? = null

    fun begin() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onUnavailable()
            return
        }
        val active = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { created ->
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onActiveChange(true)
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    onRmsNormalized(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = onActiveChange(false)
                override fun onError(error: Int) = onActiveChange(false)
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let(onTranscript)
                }

                override fun onResults(results: Bundle?) {
                    onActiveChange(false)
                    results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let(onTranscript)
                }
            })
            recognizer = created
        }

        val launch = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        runCatching {
            active.startListening(launch)
            onActiveChange(true)
        }.onFailure {
            onActiveChange(false)
            onUnavailable()
        }
    }

    fun halt() {
        runCatching { recognizer?.stopListening() }
        onActiveChange(false)
    }

    fun release() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}

@Composable
internal fun rememberViviVoiceBridge(
    context: Context,
    onTranscript: (String) -> Unit,
    onActiveChange: (Boolean) -> Unit,
    onUnavailable: () -> Unit,
    onRmsNormalized: (Float) -> Unit = {},
): ViviVoiceBridge {
    val transcriptRef = rememberUpdatedState(onTranscript)
    val activeRef = rememberUpdatedState(onActiveChange)
    val unavailableRef = rememberUpdatedState(onUnavailable)
    val rmsRef = rememberUpdatedState(onRmsNormalized)

    val bridge = remember(context) {
        ViviVoiceBridge(
            context = context,
            onTranscript = { transcriptRef.value(it) },
            onActiveChange = { activeRef.value(it) },
            onUnavailable = { unavailableRef.value() },
            onRmsNormalized = { rmsRef.value(it) },
        )
    }
    DisposableEffect(bridge) {
        onDispose { bridge.release() }
    }
    return bridge
}

@Stable
internal class ViviSpeechReader(
    context: Context,
    private val onFinished: () -> Unit,
) {
    private val mainLooper = Handler(Looper.getMainLooper())
    private var ready = false
    private var engine: TextToSpeech? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                engine?.language = Locale.getDefault()
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        mainLooper.post { onFinished() }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainLooper.post { onFinished() }
                    }
                })
            }
        }
    }

    fun read(utteranceId: String, content: String, rate: Float) {
        if (!ready) return
        engine?.setSpeechRate(rate.coerceIn(0.6f, 1.8f))
        engine?.speak(content, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        runCatching { engine?.stop() }
        onFinished()
    }

    fun release() {
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
        engine = null
    }
}

@Composable
internal fun rememberViviSpeechReader(
    context: Context,
    onFinished: () -> Unit,
): ViviSpeechReader {
    val finishRef = rememberUpdatedState(onFinished)
    val reader = remember(context) {
        ViviSpeechReader(
            context = context,
            onFinished = { finishRef.value() },
        )
    }
    DisposableEffect(reader) {
        onDispose { reader.release() }
    }
    return reader
}

internal fun resolveUriLabel(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
}

@Stable
internal class GroqAudioRecorder(private val context: Context) {
    private var recorder: android.media.MediaRecorder? = null
    private var outputFile: java.io.File? = null

    fun start(): Result<Unit> = runCatching {
        val file = java.io.File(context.cacheDir, "vivi_whisper_${System.currentTimeMillis()}.m4a")
        val mr = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            android.media.MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            android.media.MediaRecorder()
        }
        mr.apply {
            setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(16_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
    }

    fun stop(): java.io.File? {
        val mr = recorder
        recorder = null
        val file = outputFile
        outputFile = null
        runCatching {
            mr?.stop()
        }
        runCatching {
            mr?.release()
        }
        return file?.takeIf { it.exists() && it.length() > 0L }
    }

    fun amplitudeNormalized(): Float {
        val mr = recorder ?: return 0f
        return runCatching { (mr.maxAmplitude.toFloat() / 32_767f).coerceIn(0f, 1f) }.getOrDefault(0f)
    }

    fun release() {
        val file = stop()
        runCatching { file?.delete() }
    }
}

@Composable
internal fun rememberGroqAudioRecorder(context: Context): GroqAudioRecorder {
    val recorder = remember(context) { GroqAudioRecorder(context.applicationContext) }
    DisposableEffect(recorder) {
        onDispose { recorder.release() }
    }
    return recorder
}

