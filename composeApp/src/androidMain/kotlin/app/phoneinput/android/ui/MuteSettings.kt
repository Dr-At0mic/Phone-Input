package app.phoneinput.android.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.RoomMeter
import app.phoneinput.audio.AudioLevels
import app.phoneinput.audio.RoomMeasurement
import app.phoneinput.audio.SpeechThreshold
import app.phoneinput.ui.components.NavRow
import app.phoneinput.ui.components.RowDivider
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmRadius
import java.util.Collections
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Choices for "Mute after" and "Unmute after", in seconds. */
private val AutoDelayChoices = listOf(15, 30, 60, 120, 300, 600)

@Composable
fun unmuteDelayLabel(seconds: Int): String = when {
    seconds < 60 -> stringResource(Res.string.input_seconds, seconds)
    seconds == 60 -> stringResource(Res.string.input_one_minute)
    seconds % 60 == 0 -> stringResource(Res.string.input_minutes, seconds / 60)
    else -> stringResource(Res.string.input_minutes_seconds, seconds / 60, seconds % 60)
}

@Composable
private fun dbLabel(db: Float): String = stringResource(Res.string.mute_db_label, (-db).roundToInt())

private enum class Picker { Mute, Unmute }

/** Rows of the "Muting" settings group: auto-mute, auto-unmute, the talking reminder, and the talking level they share. */
@Composable
fun MuteSettingsRows(settings: AppSettings) {
    val alert by settings.mutedTalkAlert.state.collectAsState()
    val threshold by settings.speechThresholdDb.state.collectAsState()
    val autoMute by settings.autoMute.state.collectAsState()
    val muteAfter by settings.autoMuteSeconds.state.collectAsState()
    val autoUnmute by settings.autoUnmute.state.collectAsState()
    val unmuteAfter by settings.autoUnmuteSeconds.state.collectAsState()
    var measuring by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val context = LocalContext.current
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) measuring = true }

    SwitchRow(
        stringResource(Res.string.input_mute_automatically),
        autoMute,
        settings.autoMute::set,
        subtitle = stringResource(Res.string.input_auto_mute_subtitle),
    )
    if (autoMute) {
        RowDivider()
        NavRow(stringResource(Res.string.input_mute_after), subtitle = stringResource(Res.string.input_quiet_duration, unmuteDelayLabel(muteAfter.roundToInt())), onClick = { picker = Picker.Mute })
    }
    RowDivider()
    SwitchRow(
        stringResource(Res.string.input_unmute_automatically),
        autoUnmute,
        settings.autoUnmute::set,
        subtitle = stringResource(Res.string.input_auto_unmute_subtitle),
    )
    if (autoUnmute) {
        RowDivider()
        NavRow(stringResource(Res.string.input_unmute_after), subtitle = unmuteDelayLabel(unmuteAfter.roundToInt()), onClick = { picker = Picker.Unmute })
    }
    RowDivider()
    SwitchRow(
        stringResource(Res.string.input_talk_muted_alert),
        alert,
        settings.mutedTalkAlert::set,
        subtitle = stringResource(Res.string.input_talk_muted_subtitle),
    )
    if (alert || autoMute) {
        RowDivider()
        NavRow(
            stringResource(Res.string.input_measure_room),
            subtitle = stringResource(Res.string.input_measure_subtitle, dbLabel(threshold)),
            onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) measuring = true else askMic.launch(Manifest.permission.RECORD_AUDIO)
            },
        )
        RowDivider()
        ThresholdSlider(threshold, settings)
    }

    if (measuring) RoomMeasureDialog(settings, onDone = { measuring = false })
    picker?.let { which ->
        val mute = which == Picker.Mute
        ChoiceDialog(
title = stringResource(if (mute) Res.string.input_mute_after else Res.string.input_unmute_after),
            options = AutoDelayChoices,
            current = (if (mute) muteAfter else unmuteAfter).roundToInt(),
            label = { unmuteDelayLabel(it) },
            description = { stringResource(if (mute) Res.string.input_mute_after_desc else Res.string.input_unmute_after_desc) },
            onPick = {
                (if (mute) settings.autoMuteSeconds else settings.autoUnmuteSeconds).set(it.toFloat())
                picker = null
            },
            onDismiss = { picker = null },
        )
    }
}

@Composable
private fun ThresholdSlider(threshold: Float, settings: AppSettings) {
    val talkingLevelLabel = stringResource(Res.string.input_talking_level)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row {
            Text(talkingLevelLabel, color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(dbLabel(threshold), color = PmColors.TextMuted, fontSize = 14.sp, fontFamily = PmMono)
        }
        Text(stringResource(Res.string.input_threshold_hint), color = PmColors.TextMuted, fontSize = 13.sp)
        androidx.compose.material3.Slider(
            value = threshold,
            onValueChange = withEdgeFeel(threshold, settings.speechThresholdDb.range) { settings.speechThresholdDb.set(it.roundToInt().toFloat()) },
            valueRange = settings.speechThresholdDb.range,
            colors = pmSliderColors(),
            modifier = Modifier.semantics { contentDescription = talkingLevelLabel },
        )
    }
}

private enum class Step { Intro, Quiet, Talk, Result, Failed }

private const val STEP_MS = 5_000

/**
 * Measures the room: 5 s of quiet, then 5 s of normal talking, and suggests a talking level
 * between the two. A live meter shows what the mic hears, with the current level marked.
 */
@Composable
private fun RoomMeasureDialog(settings: AppSettings, onDone: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(Step.Intro) }
    var level by remember { mutableFloatStateOf(AudioLevels.FLOOR_DB) }
    var secondsLeft by remember { mutableIntStateOf(5) }
    var result by remember { mutableStateOf<RoomMeasurement?>(null) }
    val quiet = remember { Collections.synchronizedList(mutableListOf<Float>()) }
    val talk = remember { Collections.synchronizedList(mutableListOf<Float>()) }
    val current by settings.speechThresholdDb.state.collectAsState()

    // The meter runs for as long as the dialog is open; frames go to the list of the current step.
    val sink = remember { arrayOfNulls<MutableList<Float>>(1) }
    var heard by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        var smoothed = AudioLevels.FLOOR_DB
        val meter = RoomMeter(context) { db ->
            sink[0]?.add(db)
            smoothed = if (db > smoothed) db else smoothed * 0.9f + db * 0.1f
            level = smoothed
            heard++
        }
        meter.start()
        onDispose { meter.stop() }
    }

    LaunchedEffect(step) {
        when (step) {
            Step.Quiet, Step.Talk -> {
                val list = if (step == Step.Quiet) quiet else talk
                list.clear()
                sink[0] = list
                val before = heard
                for (s in 5 downTo 1) {
                    secondsLeft = s
                    delay(STEP_MS / 5L)
                    if (s == 4 && heard == before) { // nothing in 1 s: the mic didn't open
                        sink[0] = null
                        step = Step.Failed
                        return@LaunchedEffect
                    }
                }
                sink[0] = null
                if (step == Step.Quiet) {
                    step = Step.Talk
                } else {
                    result = SpeechThreshold.measure(quiet.toList(), talk.toList())
                    step = Step.Result
                }
            }
            else -> Unit
        }
    }

    AlertDialog(
        onDismissRequest = onDone,
        containerColor = PmColors.Surface2,
        shape = RoundedCornerShape(PmRadius.Hero),
        title = { Text(stringResource(Res.string.input_measure_room), color = PmColors.Text, fontFamily = PmDisplay, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val r = result
                Text(
                    when (step) {
                        Step.Intro -> stringResource(Res.string.input_measure_intro)
                        Step.Quiet -> stringResource(Res.string.input_stay_quiet, secondsLeft)
                        Step.Talk -> stringResource(Res.string.input_talk_normally, secondsLeft)
                        Step.Result -> if (r == null) "" else {
                            val room = dbLabel(r.noiseDb)
                            val threshold = dbLabel(r.thresholdDb)
                            val levels = r.speechDb?.let {
                                stringResource(Res.string.input_measure_voice_result, room, dbLabel(it), threshold)
                            } ?: stringResource(Res.string.input_measure_result, room, threshold)
                            if (r.weak) stringResource(Res.string.input_measure_weak, levels) else levels
                        }
                        Step.Failed -> stringResource(Res.string.input_measure_failed)
                    },
                    color = if (step == Step.Quiet || step == Step.Talk) PmColors.Text else PmColors.TextBody,
                    fontSize = if (step == Step.Quiet || step == Step.Talk) 18.sp else 15.sp,
                    fontWeight = if (step == Step.Quiet || step == Step.Talk) FontWeight.SemiBold else FontWeight.Normal,
                )
                LiveLevel(level, if (step == Step.Result && r != null) r.thresholdDb else current)
                Text(
                    stringResource(Res.string.input_now_level, if (level <= AudioLevels.FLOOR_DB) stringResource(Res.string.input_silent) else dbLabel(level)),
                    color = PmColors.TextMuted, fontSize = 12.sp, fontFamily = PmMono,
                )
            }
        },
        confirmButton = {
            when (step) {
                Step.Intro -> TextButton(onClick = { step = Step.Quiet }) { Text(stringResource(Res.string.input_start), color = PmColors.Accent, fontWeight = FontWeight.Bold) }
                Step.Result -> TextButton(onClick = {
                    result?.let { settings.speechThresholdDb.set(it.thresholdDb) }
                    onDone()
                }) { Text(stringResource(Res.string.input_use_level), color = PmColors.Accent, fontWeight = FontWeight.Bold) }
                Step.Failed -> TextButton(onClick = onDone) { Text(stringResource(Res.string.common_close), color = PmColors.Accent, fontWeight = FontWeight.Bold) }
                else -> Unit
            }
        },
        dismissButton = {
            when (step) {
                Step.Result -> TextButton(onClick = { result = null; step = Step.Quiet }) { Text(stringResource(Res.string.input_again), color = PmColors.TextBody) }
                else -> TextButton(onClick = onDone) { Text(stringResource(Res.string.common_cancel), color = PmColors.TextBody) }
            }
        },
    )
}

/** A bar from −60 to 0 dBFS filled to [levelDb], with a mark at [thresholdDb]. */
@Composable
private fun LiveLevel(levelDb: Float, thresholdDb: Float) {
    val over = levelDb >= thresholdDb
    val micLevelLabel = stringResource(Res.string.input_mic_level)
    Canvas(Modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = micLevelLabel }) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(PmColors.Surface3, cornerRadius = r)
        val f = AudioLevels.toMeter(levelDb)
        if (f > 0f) drawRoundRect(if (over) PmColors.Warn else PmColors.Accent, size = Size(size.width * f, size.height), cornerRadius = r)
        val x = size.width * AudioLevels.toMeter(thresholdDb)
        drawRect(PmColors.Text, topLeft = Offset(x - 1.5f, -4f), size = Size(3f, size.height + 8f))
    }
}
