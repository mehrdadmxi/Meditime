package com.example.reminder

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class AlarmAudioController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: PendingSpeech? = null
    private val autoStopRunnable = Runnable { stopAlarm() }

    private data class PendingSpeech(
        val medicineName: String,
        val dosageText: String,
        val isPersian: Boolean,
        val volume: Float,
        val speechRate: Float,
    )

    private val _ttsSupported = MutableStateFlow(true)
    val ttsSupported: StateFlow<Boolean> = _ttsSupported.asStateFlow()

    private val _isAlarmPlaying = MutableStateFlow(false)
    val isAlarmPlaying: StateFlow<Boolean> = _isAlarmPlaying.asStateFlow()

    private val _lastAnnouncementText = MutableStateFlow<String?>(null)
    val lastAnnouncementText: StateFlow<String?> = _lastAnnouncementText.asStateFlow()

    init {
        initTtsIfNeeded()
    }

    private fun initTtsIfNeeded() {
        if (tts != null) return
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (!ttsReady) {
                    _ttsSupported.value = false
                    pendingSpeech = null
                } else {
                    pendingSpeech?.let { req ->
                        pendingSpeech = null
                        speakOnReadyEngine(req)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech unavailable", e)
            _ttsSupported.value = false
        }
    }

    fun startAlarm(
        soundType: String,
        volume: Float,
        vibrate: Boolean,
        autoStopMs: Long = DEFAULT_ALARM_TIMEOUT_MS,
        loopingAllowed: Boolean = true,
    ) {
        stopAlarm()
        initTtsIfNeeded()
        val safeVol = volume.coerceIn(0f, 1f)
        if (safeVol > 0.02f) {
            try {
                val uri = resolveRingtoneUri(soundType)
                if (uri != null) {
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(appContext, uri)
                        isLooping = loopingAllowed
                        setOnCompletionListener {
                            if (!isLooping) {
                                _isAlarmPlaying.value = false
                            }
                        }
                        setVolume(safeVol.coerceAtLeast(0.08f), safeVol.coerceAtLeast(0.08f))
                        prepare()
                        start()
                    }
                    _isAlarmPlaying.value = true
                } else {
                    playFallbackTone(safeVol)
                }
            } catch (e: Exception) {
                Log.w(TAG, "MediaPlayer alarm failed, using ToneGenerator fallback", e)
                playFallbackTone(safeVol)
            }
        }

        if (vibrate) {
            triggerVibration(appContext, urgent = soundType == "urgent_pulse")
        }

        if (_isAlarmPlaying.value && autoStopMs > 0L) {
            mainHandler.postDelayed(autoStopRunnable, autoStopMs)
        }
    }

    fun previewSound(
        soundType: String,
        volume: Float,
        vibrate: Boolean,
    ) {
        startAlarm(
            soundType = soundType,
            volume = volume,
            vibrate = vibrate,
            autoStopMs = PREVIEW_TIMEOUT_MS,
            loopingAllowed = false,
        )
    }

    private fun playFallbackTone(volume: Float) {
        try {
            val volInt = (volume.coerceIn(0f, 1f) * 100).toInt().coerceAtLeast(25)
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, volInt).apply {
                startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2000)
            }
            _isAlarmPlaying.value = true
        } catch (e: Exception) {
            Log.w(TAG, "ToneGenerator fallback failed", e)
        }
    }

    fun speakAnnouncement(
        medicineName: String,
        dosageText: String,
        isPersian: Boolean,
        volume: Float,
        speechRate: Float = 1.0f,
    ): String {
        val message = buildAnnouncementText(medicineName, dosageText, isPersian)
        _lastAnnouncementText.value = message
        val req = PendingSpeech(medicineName, dosageText, isPersian, volume, speechRate)

        initTtsIfNeeded()
        val engine = tts
        if (engine != null && ttsReady) {
            speakOnReadyEngine(req)
        } else {
            // Queue speech until TTS finishes async initialization
            pendingSpeech = req
        }
        return message
    }

    private fun speakOnReadyEngine(req: PendingSpeech) {
        val engine = tts ?: return
        val message = buildAnnouncementText(req.medicineName, req.dosageText, req.isPersian)
        val targetLocale = if (req.isPersian) Locale.forLanguageTag("fa-IR") else Locale.US
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (!req.isPersian) {
                _ttsSupported.value = false
                return
            }
            val genericFa = engine.setLanguage(Locale.forLanguageTag("fa"))
            if (genericFa == TextToSpeech.LANG_MISSING_DATA || genericFa == TextToSpeech.LANG_NOT_SUPPORTED) {
                _ttsSupported.value = false
                return
            }
        }
        _ttsSupported.value = true
        engine.setSpeechRate(req.speechRate.coerceIn(0.7f, 1.3f))
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, req.volume.coerceIn(0f, 1f))
        }
        engine.speak(message, TextToSpeech.QUEUE_FLUSH, params, "meditime_${System.currentTimeMillis()}")
    }

    private fun buildAnnouncementText(
        medicineName: String,
        dosageText: String,
        isPersian: Boolean,
    ): String = if (isPersian) {
        "سلام. زمان مصرف داروی $medicineName رسیده است. لطفاً $dosageText مصرف کنید و وضعیت مصرف را ثبت کنید."
    } else {
        "Hello. It is time to take $medicineName. Please take $dosageText and confirm your dose."
    }

    fun stopAlarm() {
        mainHandler.removeCallbacks(autoStopRunnable)
        pendingSpeech = null
        _isAlarmPlaying.value = false
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        } finally {
            toneGenerator = null
        }
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        stopAlarm()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            tts = null
            ttsReady = false
        }
    }

    companion object {
        private const val TAG = "AlarmAudioController"
        private const val DEFAULT_ALARM_TIMEOUT_MS = 45_000L
        private const val PREVIEW_TIMEOUT_MS = 2_200L

        @Volatile
        private var sharedInstance: AlarmAudioController? = null

        fun getInstance(context: Context): AlarmAudioController {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: AlarmAudioController(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        fun resolveRingtoneUri(soundType: String): Uri? {
            return runCatching {
                when (soundType) {
                    "urgent_pulse" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    "classic_bell" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
            }.getOrNull()
                ?: runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) }.getOrNull()
                ?: runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) }.getOrNull()
                ?: runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
        }

        fun getDeviceAlarmVolumeInfo(context: Context): Pair<Int, Int> {
            return runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 1 to 1
                val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
                cur to max
            }.getOrDefault(1 to 1)
        }

        fun triggerVibration(context: Context, urgent: Boolean = false) {
            try {
                val pattern = if (urgent) {
                    longArrayOf(0, 350, 150, 350, 150, 450)
                } else {
                    longArrayOf(0, 350, 220, 350)
                }
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val attrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_ALARM)
                            .build()
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(pattern, -1)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Vibration failed", e)
            }
        }
    }
}
