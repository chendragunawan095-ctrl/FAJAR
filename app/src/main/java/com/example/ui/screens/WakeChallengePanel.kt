package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.WakeChallenge
import com.example.ui.theme.AlertRose
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.ElevatedDusk
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.SerenityBlue
import com.example.ui.theme.WarmGold
import kotlin.math.sqrt
import kotlin.random.Random

private data class MathQuestion(val a: Int, val b: Int, val isPlus: Boolean) {
    val answer: Int get() = if (isPlus) a + b else a - b
    fun prompt(): String = if (isPlus) "$a + $b = ?" else "$a - $b = ?"
}

private val WAKE_AFFIRMATIONS = listOf(
    "Saya siap memulai pagi ini",
    "Hari ini saya bangun penuh semangat",
    "Fokus dan tenang sepanjang hari",
    "Bangun sekarang demi mimpi saya"
)

@Composable
fun WakeChallengePanel(
    challenge: WakeChallenge,
    alarmId: String,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ElevatedDusk.copy(alpha = 0.85f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (challenge) {
                WakeChallenge.NONE -> Unit
                WakeChallenge.MATH -> MathChallengeContent(alarmId = alarmId, onCompleted = onCompleted)
                WakeChallenge.SHAKE -> ShakeChallengeContent(alarmId = alarmId, onCompleted = onCompleted)
                WakeChallenge.QUOTE -> QuoteChallengeContent(alarmId = alarmId, onCompleted = onCompleted)
            }
        }
    }
}

@Composable
private fun MathChallengeContent(
    alarmId: String,
    onCompleted: () -> Unit
) {
    val questions = remember(alarmId) {
        List(2) { idx ->
            val a = Random.nextInt(12, 48)
            val b = Random.nextInt(5, 19)
            MathQuestion(a = a, b = b, isPlus = idx == 0 || Random.nextBoolean())
        }
    }
    var step by remember(alarmId) { mutableIntStateOf(0) }
    var input by remember(alarmId) { mutableStateOf("") }
    var errorMsg by remember(alarmId) { mutableStateOf<String?>(null) }

    val current = questions[step.coerceIn(0, questions.lastIndex)]

    fun verify() {
        val parsed = input.trim().toIntOrNull()
        if (parsed == current.answer) {
            errorMsg = null
            input = ""
            if (step >= questions.lastIndex) {
                onCompleted()
            } else {
                step += 1
            }
        } else {
            errorMsg = "Belum tepat, coba hitung lagi."
        }
    }

    Text(
        text = "Misi Matematika (${step + 1}/${questions.size})",
        style = MaterialTheme.typography.labelLarge,
        color = WarmGold
    )
    Text(
        text = current.prompt(),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface
    )
    OutlinedTextField(
        value = input,
        onValueChange = {
            if (it.length <= 5) {
                input = it.filter { ch -> ch.isDigit() || ch == '-' }
                errorMsg = null
            }
        },
        label = { Text("Jawaban") },
        singleLine = true,
        isError = errorMsg != null,
        supportingText = { if (errorMsg != null) Text(errorMsg!!, color = AlertRose) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { verify() }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_math_input")
    )
    Button(
        onClick = { verify() },
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = DawnAmber, contentColor = InkMidnight),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("challenge_math_submit")
    ) {
        Text("Periksa Jawaban", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ShakeChallengeContent(
    alarmId: String,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val targetShakes = 12
    var shakeCount by remember(alarmId) { mutableIntStateOf(0) }
    var lastShakeMillis by remember(alarmId) { mutableLongStateOf(0L) }

    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val accelerometer = remember(sensorManager) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    DisposableEffect(sensorManager, accelerometer, alarmId) {
        if (sensorManager == null || accelerometer == null) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null || shakeCount >= targetShakes) return
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val magnitude = sqrt(x * x + y * y + z * z)
                    val delta = kotlin.math.abs(magnitude - SensorManager.GRAVITY_EARTH)
                    val now = System.currentTimeMillis()
                    if (delta > 6.5f && now - lastShakeMillis > 260L) {
                        lastShakeMillis = now
                        val next = shakeCount + 1
                        shakeCount = next
                        if (next >= targetShakes) {
                            onCompleted()
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    val progress = (shakeCount.toFloat() / targetShakes.toFloat()).coerceIn(0f, 1f)
    Text(
        text = "Misi Goyang HP",
        style = MaterialTheme.typography.labelLarge,
        color = SerenityBlue
    )
    Text(
        text = "$shakeCount / $targetShakes goyangan",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    LinearProgressIndicator(
        progress = { progress },
        color = if (progress >= 1f) CalmSage else SerenityBlue,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    )
    Text(
        text = if (accelerometer != null) {
            "Goyangkan ponsel dengan kuat untuk mematikan alarm."
        } else {
            "Sensor gerak tidak terdeteksi di perangkat ini. Ketuk tombol di bawah untuk menyelesaikan misi."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    if (accelerometer == null) {
        OutlinedButton(
            onClick = {
                val next = shakeCount + 1
                shakeCount = next
                if (next >= targetShakes) onCompleted()
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("challenge_shake_fallback_button")
        ) {
            Text("Ketuk ($shakeCount/$targetShakes)")
        }
    }
}

@Composable
private fun QuoteChallengeContent(
    alarmId: String,
    onCompleted: () -> Unit
) {
    val targetQuote = remember(alarmId) {
        WAKE_AFFIRMATIONS[Random.nextInt(WAKE_AFFIRMATIONS.size)]
    }
    var input by remember(alarmId) { mutableStateOf("") }
    var errorMsg by remember(alarmId) { mutableStateOf<String?>(null) }

    fun verify() {
        val cleanedInput = input.trim().replace(Regex("\\s+"), " ")
        if (cleanedInput.equals(targetQuote, ignoreCase = true)) {
            errorMsg = null
            onCompleted()
        } else {
            errorMsg = "Kalimat belum persis sama. Periksa kembali ejaan Anda."
        }
    }

    Text(
        text = "Misi Ketik Afirmasi Pagi",
        style = MaterialTheme.typography.labelLarge,
        color = WarmGold
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "\"$targetQuote\"",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = CalmSage,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(12.dp)
        )
    }
    OutlinedTextField(
        value = input,
        onValueChange = {
            if (it.length <= 120) {
                input = it
                errorMsg = null
            }
        },
        label = { Text("Ketik ulang kalimat di atas") },
        singleLine = true,
        isError = errorMsg != null,
        supportingText = { if (errorMsg != null) Text(errorMsg!!, color = AlertRose) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { verify() }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_quote_input")
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
            onClick = { verify() },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DawnAmber, contentColor = InkMidnight),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("challenge_quote_submit")
        ) {
            Text("Konfirmasi & Matikan", fontWeight = FontWeight.Bold)
        }
    }
    Spacer(modifier = Modifier.height(2.dp))
    Spacer(modifier = Modifier.width(2.dp))
}
