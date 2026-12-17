package com.thousandlabs.sunnydeck.keyboard

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo

/** Clavier Sunny Deck : AZERTY complet, thèmes One Piece, aucun accès à Internet. */
class SunnyKeyboardService : InputMethodService() {
    private var keyboard: KeyboardView? = null

    override fun onCreateInputView(): View {
        val v = KeyboardView(this, this)
        keyboard = v
        return v
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboard?.start(info)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        keyboard?.updateAutoShift()
    }
}
