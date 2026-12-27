package com.example.netlogger

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Continuous listening using the phone's own speech recognizer. Android's recognizer handles one
 * phrase at a time, so this restarts it after each phrase. It prefers offline recognition so it
 * still works at a site with no cell signal. Called from the main thread.
 */
class AndroidSpeech(
    private val context: Context,
    private val requestMic: ((Boolean) -> Unit) -> Unit,
) : SpeechBackend {

    // The phone's microphone is used; there's nothing to choose.
    override val inputDevices: List<String> = emptyList()
    override var inputDevice: String = ""
    override val setupNote: String? = null

    private var recognizer: SpeechRecognizer? = null

    /** Non-null while continuous listening is wanted; replaced or cleared by start/cancel. */
    private var listener: SpeechListener? = null
    private val main = Handler(Looper.getMainLooper())

    override fun start(listener: SpeechListener) {
        cancel()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener.onError("Speech recognition isn't available on this device.")
            return
        }
        this.listener = listener
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            begin(listener)
        } else {
            requestMic { ok ->
                if (this.listener === listener) {
                    if (ok) begin(listener) else fail(listener, "Microphone permission was denied.")
                }
            }
        }
    }

    override fun cancel() {
        listener = null
        release()
    }

    private fun fail(l: SpeechListener, message: String) {
        if (listener === l) {
            listener = null
            release()
            l.onError(message)
        }
    }

    private fun begin(l: SpeechListener) {
        if (listener !== l) return
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                if (listener !== l) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.let { l.onPartial(it) }
            }

            override fun onResults(results: Bundle?) {
                if (listener !== l) return
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (list.isNotEmpty()) l.onResult(list) else l.onPartial("")
                restart(l, 150)
            }

            override fun onError(code: Int) {
                if (listener !== l) return
                when (code) {
                    // Silence or unrecognized noise is normal on a quiet net: just listen again.
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> {
                        l.onPartial("")
                        restart(l, 300)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restart(l, 1000)
                    else -> fail(l, describe(code))
                }
            }
        })
        recognizer = r

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        r.startListening(intent)
    }

    /** Start a fresh recognizer after a short pause. Not done inside the old one's own callback. */
    private fun restart(l: SpeechListener, delayMs: Long) {
        main.postDelayed({
            if (listener === l) {
                release()
                begin(l)
            }
        }, delayMs)
    }

    private fun release() {
        recognizer?.let {
            it.cancel()
            it.destroy()
        }
        recognizer = null
    }

    private fun describe(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed."
        SpeechRecognizer.ERROR_AUDIO -> "Audio problem with the microphone."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER,
        12, 13, // language not supported / unavailable (API 31+)
        -> "Offline speech isn't available. Install the English offline speech pack in your device's speech settings."
        else -> "Speech recognition error ($code)."
    }
}
