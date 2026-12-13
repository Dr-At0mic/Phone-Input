package app.phoneinput.android.ui

import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.ui.components.rise
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.InputChannel
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Typed text reaches the computer through a hidden "zero-width space" at the start of the field:
 * Android keyboards only send Backspace when there is something to delete, so it keeps Backspace
 * working on an empty-looking field. Each change is diffed against the previous text and sent as
 * Backspaces plus new text, which also follows autocorrect replacing a word.
 */
private const val SENTINEL = "​"

/** Text typed before this many characters is forgotten locally (the computer already has it). */
private const val MAX_FIELD = 200

private fun sentinelValue() = TextFieldValue(SENTINEL, TextRange(1))

@Composable
fun KeyboardScreen(stream: StreamUiState, settings: AppSettings, wide: Boolean, onBack: (() -> Unit)?) {
    val live by settings.liveTyping.state.collectAsState()
    val haptics by settings.keyHaptics.state.collectAsState()
    val view = LocalView.current
    var mods by remember { mutableIntStateOf(0) }
    var fn by remember { mutableStateOf(false) }
    var field by remember(live) { mutableStateOf(if (live) sentinelValue() else TextFieldValue("")) }
    val focus = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        ime?.show()
    }

    /** A PC key from the bar: applies and clears the one-shot modifiers. */
    fun key(code: Int) {
        InputChannel.tap(code, mods)
        mods = 0
        view.tick(haptics)
    }

    fun toggleMod(bit: Int) {
        mods = mods xor bit
        view.tick(haptics)
    }

    fun sendText(s: String) {
        val parts = s.split('\n')
        parts.forEachIndexed { i, part ->
            if (part.isNotEmpty()) {
                val single = part.singleOrNull()?.let(Keys::forChar)
                if (mods != 0 && single != null) {
                    InputChannel.tap(single.first, mods or if (single.second) Mods.SHIFT else 0)
                    mods = 0
                } else {
                    InputChannel.text(part)
                }
            }
            if (i < parts.lastIndex) InputChannel.tap(Keys.ENTER)
        }
    }

    fun onChange(nv: TextFieldValue) {
        if (!live) {
            field = nv
            return
        }
        val old = field.text
        val new = nv.text
        if (new == old) {
            field = nv
            return
        }
        var prefix = 0
        val max = minOf(old.length, new.length)
        while (prefix < max && old[prefix] == new[prefix]) prefix++
        // Deleting only the hidden character is a Backspace on an empty-looking field.
        val deleted = old.substring(prefix)
        val backspaces = deleted.count { it != SENTINEL[0] }.let { if (it == 0 && deleted.isNotEmpty()) 1 else it }
        repeat(backspaces) { InputChannel.tap(Keys.BACKSPACE) }
        val inserted = new.substring(prefix).replace(SENTINEL, "")
        if (inserted.isNotEmpty()) sendText(inserted)
        field = when {
            !new.startsWith(SENTINEL) -> TextFieldValue(SENTINEL + new.replace(SENTINEL, ""), TextRange(new.length + 1))
            new.length > MAX_FIELD && nv.composition == null -> sentinelValue()
            else -> nv.copy(selection = TextRange(nv.text.length), composition = nv.composition)
        }
    }

    fun enter() {
        if (live) {
            InputChannel.tap(Keys.ENTER, mods)
            field = sentinelValue()
        } else {
            if (field.text.isNotEmpty()) sendText(field.text)
            InputChannel.tap(Keys.ENTER, mods)
            field = TextFieldValue("")
        }
        mods = 0
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // Landscape phone with the system keyboard up: only the field and one row of PC keys fit.
    val tight = maxHeight < 300.dp
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = if (tight) 2.dp else 4.dp, bottom = if (tight) 2.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 8.dp)) {
        if (!tight) ScreenHeader(stringResource(Res.string.common_keyboard), onBack = onBack) {
            KeyChip(
                if (live) stringResource(Res.string.input_live) else stringResource(Res.string.input_on_enter),
                onClick = { settings.liveTyping.set(!live) },
                active = live,
                height = 36.dp,
                description = stringResource(if (live) Res.string.input_typing_live else Res.string.input_typing_enter),
            )
        }
        ControlGate(stream, Modifier.weight(1f).fillMaxWidth().rise(0)) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (tight) 44.dp else 52.dp)
                        .clip(RoundedCornerShape(PmRadius.Control))
                        .background(PmColors.Surface)
                        .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Control))
                        .padding(horizontal = 14.dp, vertical = if (tight) 8.dp else 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val shown = field.text.removePrefix(SENTINEL)
                    if (shown.isEmpty()) {
                        Text(stringResource(if (live) Res.string.input_type_live_hint else Res.string.input_type_enter_hint), color = PmColors.TextFaint, fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = field,
                        onValueChange = ::onChange,
                        textStyle = TextStyle(color = PmColors.Text, fontSize = 16.sp),
                        cursorBrush = SolidColor(PmColors.Iris),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = !live,
                            imeAction = ImeAction.Send,
                        ),
                        keyboardActions = KeyboardActions(onSend = { enter() }, onDone = { enter() }, onGo = { enter() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (!tight) ShortcutRow()
                if (!tight) BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    if (maxHeight >= 96.dp) {
                        TouchpadSurface(settings, Modifier.fillMaxSize(), hint = if (maxHeight >= 160.dp) stringResource(Res.string.input_touchpad) else null)
                    }
                }
                if (fn && (!wide || tight)) {
                    KeyRow { (1..12).forEach { n -> KeyChip("F$n", { key(Keys.function(n)) }, height = 40.dp) } }
                }
                val modKeys: @Composable RowScope.() -> Unit = {
                    KeyChip("Ctrl", { toggleMod(Mods.CTRL) }, active = mods and Mods.CTRL != 0)
                    KeyChip("Alt", { toggleMod(Mods.ALT) }, active = mods and Mods.ALT != 0)
                    KeyChip("Win", { toggleMod(Mods.META) }, active = mods and Mods.META != 0)
                    KeyChip("Shift", { toggleMod(Mods.SHIFT) }, active = mods and Mods.SHIFT != 0)
                }
                val arrows: @Composable RowScope.() -> Unit = {
                    KeyChip("", { key(Keys.LEFT) }, icon = PmIcons.ChevronLeft, description = stringResource(Res.string.kmf_left))
                    KeyChip("", { key(Keys.UP) }, icon = PmIcons.ChevronUp, description = stringResource(Res.string.common_up))
                    KeyChip("", { key(Keys.DOWN) }, icon = PmIcons.ChevronDown, description = stringResource(Res.string.common_down))
                    KeyChip("", { key(Keys.RIGHT) }, icon = PmIcons.Chevron, description = stringResource(Res.string.kmf_right))
                }
                val nav: @Composable RowScope.() -> Unit = {
                    KeyChip("Home", { key(Keys.HOME) }, description = stringResource(Res.string.key_home))
                    KeyChip("End", { key(Keys.END) }, description = stringResource(Res.string.key_end))
                    KeyChip("PgUp", { key(Keys.PAGE_UP) }, description = stringResource(Res.string.key_page_up))
                    KeyChip("PgDn", { key(Keys.PAGE_DOWN) }, description = stringResource(Res.string.key_page_down))
                }
                if (wide && !tight) {
                    KeyRow {
                        KeyChip("Esc", { key(Keys.ESCAPE) })
                        KeyChip("Tab", { key(Keys.TAB) })
                        (1..12).forEach { n -> KeyChip("F$n", { key(Keys.function(n)) }) }
                        KeyChip("Del", { key(Keys.DELETE) }, description = stringResource(Res.string.key_delete))
                        KeyChip("Bksp", { key(Keys.BACKSPACE) }, description = stringResource(Res.string.common_backspace))
                    }
                    KeyRow {
                        modKeys()
                        arrows()
                        nav()
                        KeyChip("Enter", ::enter)
                    }
                } else {
                    KeyRow {
                        KeyChip("Esc", { key(Keys.ESCAPE) })
                        KeyChip("Tab", { key(Keys.TAB) })
                        modKeys()
                        KeyChip("Fn", { fn = !fn }, active = fn, description = stringResource(if (fn) Res.string.input_hide_fn else Res.string.input_show_fn))
                        arrows()
                        nav()
                        KeyChip("Del", { key(Keys.DELETE) }, description = stringResource(Res.string.key_delete))
                        KeyChip("Bksp", { key(Keys.BACKSPACE) }, description = stringResource(Res.string.common_backspace))
                        KeyChip("Enter", ::enter)
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
