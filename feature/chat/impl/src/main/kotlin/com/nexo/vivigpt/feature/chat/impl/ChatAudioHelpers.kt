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
                override fun onRmsChanged(rmsdB: Float) = Unit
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
): ViviVoiceBridge {
    val transcriptRef = rememberUpdatedState(onTranscript)
    val activeRef = rememberUpdatedState(onActiveChange)
    val unavailableRef = rememberUpdatedState(onUnavailable)

    val bridge = remember(context) {
        ViviVoiceBridge(
            context = context,
            onTranscript = { transcriptRef.value(it) },
            onActiveChange = { activeRef.value(it) },
            onUnavailable = { unavailableRef.value() },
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
