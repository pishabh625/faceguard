package com.faceguard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

data class HistoryItem(val expr: String, val result: String)

/** Holds the calculator across rotation. History lives only as long as the process; nothing is written to disk. */
class CalcViewModel : ViewModel() {
    var state by mutableStateOf(CalcState())
        private set
    val history = mutableStateListOf<HistoryItem>()

    fun press(key: String) {
        val before = state
        state = if (key == "=") Calc.equals(before) else Calc.press(before, key)
        if (key == "=" && state.fresh && !Calc.isPlain(before.expr)) {
            history.add(0, HistoryItem(before.expr, state.expr))
            if (history.size > 50) history.removeAt(history.lastIndex)
        }
    }

    fun backspace() { state = Calc.backspace(state) }
    fun clear() { state = CalcState() }
    fun load(value: String) { state = CalcState(value, fresh = true) }
    fun clearHistory() = history.clear()
}
