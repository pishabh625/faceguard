package com.faceguard.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faceguard.Calc
import com.faceguard.CalcState
import com.faceguard.CalcViewModel
import com.faceguard.HistoryItem
import com.faceguard.R
import java.util.Locale

private enum class Kind { Number, Function, Operator, Equals, Clear }
private data class Key(val label: String, val kind: Kind, val desc: String? = null)

private val ROWS = listOf(
    listOf(Key("AC", Kind.Clear, "All clear"), Key("()", Kind.Function, "Parentheses"), Key("%", Kind.Function, "Percent"), Key("÷", Kind.Operator, "Divide")),
    listOf(Key("7", Kind.Number), Key("8", Kind.Number), Key("9", Kind.Number), Key("×", Kind.Operator, "Multiply")),
    listOf(Key("4", Kind.Number), Key("5", Kind.Number), Key("6", Kind.Number), Key("−", Kind.Operator, "Minus")),
    listOf(Key("1", Kind.Number), Key("2", Kind.Number), Key("3", Kind.Number), Key("+", Kind.Operator, "Plus")),
    listOf(Key("±", Kind.Number, "Plus or minus"), Key("0", Kind.Number), Key(".", Kind.Number, "Decimal point"), Key("=", Kind.Equals, "Equals")),
)

/** The launcher screen. Typing the secret code and pressing = calls [onSecret] instead of calculating. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(vm: CalcViewModel, secret: String, onSecret: () -> Unit) {
    val view = LocalView.current
    val indian = remember { Locale.getDefault().country == "IN" }
    var showHistory by remember { mutableStateOf(false) }
    val state = vm.state
    val preview = remember(state) { if (state.fresh || state.error) null else Calc.preview(state.expr) }

    fun onKey(k: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when {
            k == "AC" -> vm.clear()
            k == "=" && state.expr == secret -> { vm.clear(); onSecret() }
            else -> vm.press(k)
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    Display(state, preview, indian, { showHistory = true }, vm::backspace, vm::clear, Modifier.weight(1f).fillMaxHeight())
                    Keypad(::onKey, Modifier.weight(1.2f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Display(state, preview, indian, { showHistory = true }, vm::backspace, vm::clear, Modifier.weight(0.8f).fillMaxWidth())
                    Keypad(::onKey, Modifier.weight(1.5f).fillMaxWidth())
                }
            }
        }
    }

    if (showHistory) {
        HistorySheet(
            items = vm.history,
            indian = indian,
            onPick = { vm.load(it); showHistory = false },
            onClear = vm::clearHistory,
            onDismiss = { showHistory = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Display(
    state: CalcState,
    preview: String?,
    indian: Boolean,
    onHistory: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier,
) {
    val shown = Calc.pretty(state.expr.ifEmpty { "0" }, indian)
    val size = when {
        shown.length <= 9 -> 64.sp
        shown.length <= 14 -> 48.sp
        shown.length <= 22 -> 36.sp
        else -> 28.sp
    }
    val scroll = rememberScrollState()
    LaunchedEffect(shown) { scroll.scrollTo(scroll.maxValue) } // long expressions keep the newest digits in view

    Column(modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
        Row(Modifier.fillMaxWidth()) { TextButton(onClick = onHistory) { Text(stringResource(R.string.calc_history)) } }
        Spacer(Modifier.weight(1f))
        Text(
            shown,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.horizontalScroll(scroll),
        )
        val sub = if (state.error) stringResource(R.string.calc_error) else preview?.let { Calc.pretty(it, indian) }.orEmpty()
        Text(
            sub.ifEmpty { " " },
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            val delete = stringResource(R.string.calc_delete)
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .combinedClickable(onClick = onBackspace, onLongClick = onClear) // hold to clear everything
                    .semantics { contentDescription = delete },
                contentAlignment = Alignment.Center,
            ) { Text("⌫", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit, modifier: Modifier) {
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ROWS.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { CalcKey(it, onKey, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** Keys are rounded squares that morph to a tighter corner while pressed (expressive spatial spring); = stays rounder. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcKey(key: Key, onKey: (String) -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (key.kind) {
        Kind.Number -> cs.surfaceContainerHigh to cs.onSurface
        Kind.Function -> cs.secondaryContainer to cs.onSecondaryContainer
        Kind.Operator -> cs.primaryContainer to cs.onPrimaryContainer
        Kind.Equals -> cs.primary to cs.onPrimary
        Kind.Clear -> cs.errorContainer to cs.onErrorContainer
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 14.dp
            key.kind == Kind.Equals -> 44.dp
            else -> 28.dp
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>(),
        label = "keyCorner",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(bg)
            .clickable(interactionSource = source, indication = ripple(), role = Role.Button) { onKey(key.label) }
            .semantics { contentDescription = key.desc ?: key.label },
        contentAlignment = Alignment.Center,
    ) {
        Text(key.label, color = fg, fontSize = if (key.label.length > 1) 24.sp else 32.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(
    items: List<HistoryItem>,
    indian: Boolean,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.calc_history), style = MaterialTheme.typography.titleLarge)
            if (items.isNotEmpty()) TextButton(onClick = onClear) { Text(stringResource(R.string.calc_clear_all)) }
        }
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.calc_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(Modifier.padding(bottom = 24.dp)) {
                items(items) { h ->
                    Column(
                        Modifier.fillMaxWidth().clickable { onPick(h.result) }.padding(horizontal = 24.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(Calc.pretty(h.expr, indian) + " =", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        Text(Calc.pretty(h.result, indian), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
