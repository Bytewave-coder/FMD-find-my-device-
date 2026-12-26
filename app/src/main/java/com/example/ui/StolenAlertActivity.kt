package com.example.ui

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SettingsRepository
import com.example.stolen.DualAudioLoopPlayer
import com.example.stolen.StolenModeManager
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AlertCrimsonDark
import com.example.ui.theme.FmdTheme
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Full-screen emergency anti-theft alert screen.
 * - Splashes owner phone number with one-tap Call Owner button
 * - Enforces maximum alarm/music volume in a loop while locked
 * - Announces "This phone is stolen" via TextToSpeech + continuous siren + vibration
 * - Streams live GPS coordinates to the connected FMD Server site
 * - Blocks back navigation and requires the owner recovery password to disarm
 */
class StolenAlertActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var ringtone: Ringtone? = null
    private var dualAudioPlayer: DualAudioLoopPlayer? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val activeAudioLabel = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val settings = SettingsRepository.getInstance(this)
        if (!settings.isStolenModeActive()) {
            finish()
            return
        }

        tts = TextToSpeech(this, this)
        startSirenAndVibration()

        setContent {
            BackHandler(enabled = true) { /* Disallow back button while in Stolen Mode */ }
            val state by settings.snapshot.collectAsStateWithLifecycle()
            val nowPlaying by activeAudioLabel
            var passwordInput by remember { mutableStateOf("") }
            var errorMsg by remember { mutableStateOf<String?>(null) }
            val bm = remember { getSystemService(BatteryManager::class.java) }
            val batteryPct = remember { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1 }

            // Volume lock enforcement loop
            LaunchedEffect(state.stolenModeActive, state.stolenVolumeLockEnabled) {
                while (state.stolenModeActive) {
                    if (state.stolenVolumeLockEnabled) {
                        enforceMaxVolume()
                    }
                    delay(750L)
                }
            }

            // Voice announcement loop ("This phone is stolen")
            LaunchedEffect(state.stolenModeActive, state.stolenVoiceEnabled) {
                delay(1_200L)
                while (state.stolenModeActive) {
                    if (state.stolenVoiceEnabled && ttsReady) {
                        speakStolenAlert()
                    }
                    delay(6_500L)
                }
            }

            // Live GPS tracking & FMD Server sync loop
            LaunchedEffect(state.stolenModeActive, state.stolenTrackingIntervalSec) {
                while (state.stolenModeActive) {
                    StolenModeManager.captureAndSyncLocation(this@StolenAlertActivity)
                    delay(state.stolenTrackingIntervalSec * 1_000L)
                }
            }

            val pulse by rememberInfiniteTransition(label = "alertPulse").animateFloat(
                initialValue = 1f,
                targetValue = 1.18f,
                animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                label = "pulseScale"
            )

            FmdTheme(themeMode = state.themeMode, dynamicColors = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(AlertCrimson, AlertCrimsonDark, Color(0xFF1F0706))))
                        .safeDrawingPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .scale(pulse)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Stolen phone alert",
                                tint = Color.White,
                                modifier = Modifier.size(52.dp)
                            )
                        }

                        Text(
                            text = "THIS PHONE IS STOLEN",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.ExtraBold
                        )

                        val splashMessage = state.stolenAlertMessage.ifBlank { state.lockScreenMessage }
                        if (splashMessage.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stolen_splash_message_card")
                            ) {
                                Text(
                                    text = splashMessage,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                                )
                            }
                        }

                        // Owner Contact Splash Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "RETURN THIS PHONE TO OWNER",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AlertCrimson
                                )
                                Text(
                                    text = state.ownerPhoneNumber.ifBlank { "No owner number configured" },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color(0xFF1A1A1A),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                if (state.ownerPhoneNumber.isNotBlank()) {
                                    Button(
                                        onClick = {
                                            startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${state.ownerPhoneNumber}"))
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF006C0F),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("stolen_call_owner_button")
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Call Owner Now", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Live anti-theft telemetry status badges
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadge(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Filled.VolumeUp,
                                label = if (state.stolenVolumeLockEnabled) "MAX VOL LOCK" else "ALARM ON"
                            )
                            StatusBadge(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Filled.GpsFixed,
                                label = "GPS TRACKING"
                            )
                        }

                        // Now-playing audio indicator pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.testTag("stolen_now_playing_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (nowPlaying != null) "NOW PLAYING: $nowPlaying" else "ALARM SIREN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "LIVE TELEMETRY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFB4AB)
                                )
                                Text(
                                    text = "Sync: ${state.stolenLastUploadStatus}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                                state.lastLocation?.let { loc ->
                                    Text(
                                        text = "Last Fix: %.5f, %.5f (±%.0fm)".format(loc.lat, loc.lon, loc.accuracy),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                                if (batteryPct >= 0) {
                                    Text(
                                        text = "Battery: $batteryPct%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }

                        // Password Unlock Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (state.hasStolenPassword) {
                                            "Enter Owner Password to Stop Alarm"
                                        } else {
                                            "No recovery password set (tap Unlock to exit)"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                }
                                if (state.hasStolenPassword) {
                                    OutlinedTextField(
                                        value = passwordInput,
                                        onValueChange = {
                                            passwordInput = it
                                            errorMsg = null
                                        },
                                        label = { Text("Recovery password") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        isError = errorMsg != null,
                                        supportingText = errorMsg?.let { msg ->
                                            { Text(msg, color = Color(0xFFFFB4AB)) }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color.White,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
                                            focusedLabelColor = Color.White,
                                            unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                                            cursorColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("stolen_unlock_password_input")
                                    )
                                }
                                Button(
                                    onClick = {
                                        val unlocked = StolenModeManager.deactivateWithPassword(
                                            this@StolenAlertActivity,
                                            passwordInput
                                        )
                                        if (unlocked) {
                                            stopAllAlertsAndFinish()
                                        } else {
                                            errorMsg = "Wrong password! Alarm remains locked."
                                            enforceMaxVolume()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = AlertCrimsonDark
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("stolen_unlock_button")
                                ) {
                                    Icon(Icons.Filled.LockOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Unlock & Stop Alarm", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            ttsReady = true
            if (SettingsRepository.getInstance(this).isStolenVoiceEnabled()) {
                speakStolenAlert()
            }
        }
    }

    private fun speakStolenAlert() {
        val owner = SettingsRepository.getInstance(this).getOwnerPhoneNumber()
        val speech = if (owner.isNotBlank()) {
            "Attention! This phone is stolen. Please return this phone to the owner at $owner."
        } else {
            "Attention! This phone is stolen. Please return this phone to the owner immediately."
        }
        runCatching {
            tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "stolen_alert")
        }
    }

    private fun enforceMaxVolume() {
        runCatching {
            val am = getSystemService(AudioManager::class.java) ?: return
            am.setStreamVolume(
                AudioManager.STREAM_ALARM,
                am.getStreamMaxVolume(AudioManager.STREAM_ALARM),
                0
            )
            am.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                0
            )
        }
    }

    private fun startSirenAndVibration() {
        enforceMaxVolume()
        val settings = SettingsRepository.getInstance(this)
        val hasSlot1 = settings.getStolenAudio1Path().isNotBlank()
        val hasSlot2 = settings.getStolenAudio2Path().isNotBlank()
        val totalSlots = (if (hasSlot1) 1 else 0) + (if (hasSlot2) 1 else 0)

        dualAudioPlayer = DualAudioLoopPlayer(
            context = this,
            onTrackChanged = { slot, name ->
                val countLabel = if (totalSlots >= 2) "$slot/2" else "$slot/1"
                activeAudioLabel.value = "Audio $countLabel • $name"
            },
            onFallbackRequired = {
                activeAudioLabel.value = null
                startDefaultRingtone()
            }
        )
        val startedCustom = dualAudioPlayer?.startFromSettings() == true
        if (!startedCustom) {
            activeAudioLabel.value = null
            startDefaultRingtone()
        }
        startVibration()
    }

    private fun startDefaultRingtone() {
        val uriStr = SettingsRepository.getInstance(this).getRingtoneUri()
        val uri = if (uriStr.isNotBlank()) Uri.parse(uriStr)
        else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        runCatching {
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.let {
            val pattern = longArrayOf(0, 700, 300, 700, 300)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(pattern, 0)
            }
        }
    }

    private fun stopAllAlertsAndFinish() {
        runCatching { dualAudioPlayer?.stop() }
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        runCatching { tts?.stop(); tts?.shutdown() }
        finish()
    }

    override fun onDestroy() {
        runCatching { dualAudioPlayer?.stop() }
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        runCatching { tts?.stop(); tts?.shutdown() }
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun StatusBadge(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
        }
    }
}
