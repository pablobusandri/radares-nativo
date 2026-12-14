package com.pablobusandri.radares

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = TextToSpeech(this, this)

        // Pedir permisos nativos de ubicación y Bluetooth al abrir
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

        // Conectamos el puente nativo hacia JavaScript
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

        // Carga tu misma web de GitHub Pages
        webView.loadUrl("https://github.io/pablobusandri/radares-nativo")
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

    // Abre canal de llamada HFP para cortar la radio FM del auto
    private fun abrirCanalLlamada() {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.startBluetoothSco()
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Cuelga el canal y devuelve la radio FM del auto
    private fun cerrarCanalLlamada() {
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                audioManager.mode = AudioManager.MODE_NORMAL
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, 500)
    }

    inner class AudioBridge {
        @JavascriptInterface
        fun alertarRadar(mensaje: String) {
            runOnUiThread {
                abrirCanalLlamada()
                // Esperamos 900ms para que el estéreo del auto corte la FM y abra el parlante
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
                }, 900)
            }
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        cerrarCanalLlamada()
        super.onDestroy()
    }
}
