package com.pablobusandri.radares

import android.Manifest
import android.app.Activity
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var webView: WebView
    private lateinit var audioManager: AudioManager
    private var tts: TextToSpeech? = null
    private var volumenPrevio: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = TextToSpeech(this, this)

        val permisos = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permisos.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        requestPermissions(permisos.toTypedArray(), 101)

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.setGeolocationEnabled(true)
        webView.settings.mediaPlaybackRequiresUserGesture = false

        webView.addJavascriptInterface(AudioBridge(), "AndroidNativo")

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                callback.invoke(origin, true, false)
            }
        }

        val urlApp = "https://" + "pablobusandri.github.io" + "/copiloto-radares/"
        webView.loadUrl(urlApp)
        setContentView(webView)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("es", "AR")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    cerrarCanalLlamada()
                }
                override fun onError(utteranceId: String?) {
                    cerrarCanalLlamada()
                }
            })
        }
    }

    private fun abrirCanalLlamada() {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            // Sube el volumen de llamada al 100% automáticamente
            volumenPrevio = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, maxVol, 0)

            // Conecta al Bluetooth del auto usando la API moderna de Android 12+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val btDevice = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                if (btDevice != null) {
                    audioManager.setCommunicationDevice(btDevice)
                } else {
                    // Si no hay auto conectado, usa el altavoz grande del teléfono (no el auricular)
                    val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) audioManager.setCommunicationDevice(speaker)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.startBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cerrarCanalLlamada() {
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isBluetoothScoOn = false
                    @Suppress("DEPRECATION")
                    audioManager.stopBluetoothSco()
                }
                audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, volumenPrevio, 0)
                audioManager.mode = AudioManager.MODE_NORMAL
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, 600)
    }

    inner class AudioBridge {
        @JavascriptInterface
        fun alertarRadar(mensaje: String) {
            runOnUiThread {
                abrirCanalLlamada()
                // Esperamos 1.3 segundos para que el estéreo del auto corte la FM y abra el canal HFP
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val toneGen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 100)
                        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
                    } catch (e: Exception) {}

                    Handler(Looper.getMainLooper()).postDelayed({
                        val params = Bundle()
                        params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_VOICE_CALL)
                        tts?.speak(mensaje, TextToSpeech.QUEUE_FLUSH, params, "RADAR_ALERT")
                    }, 700)
                }, 1300)
            }
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        cerrarCanalLlamada()
        super.onDestroy()
    }
}
