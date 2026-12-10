package com.michael.blindkeys

import android.inputmethodservice.InputMethodService
import android.speech.tts.TextToSpeech
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo

/**
 * Gestures:
 *   tap            -> add a letter tap (just a click, no speech)
 *   swipe right    -> decode the taps, type the best word + space, speak it
 *   swipe left     -> remove last tap, or delete the previous word if no taps
 *   swipe down/up  -> next / previous suggestion for the word just typed
 *   bottom strip   -> next keyboard | space | enter
 */
class BlindKeysService : InputMethodService(), TypingView.Listener, TextToSpeech.OnInitListener {

    private lateinit var words: List<String>
    private var decoder: Decoder? = null
    private var tts: TextToSpeech? = null
    private var view: TypingView? = null

    private val taps = mutableListOf<Tap>()
    private var suggestions = listOf<String>()
    private var sugIndex = 0
    private var lastInserted: String? = null
    private var lastCapitalized = false

    override fun onCreate() {
        super.onCreate()
        words = assets.open("words.txt").bufferedReader().readLines()
            .mapNotNull { line ->
                line.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.takeIf { it.isNotEmpty() }
            }
            .distinct()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) tts = null
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onCreateInputView(): View = TypingView(this, this).also { view = it }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        taps.clear()
        suggestions = emptyList()
        lastInserted = null
    }

    // ---- gestures ----

    override fun onTap(tap: Tap) {
        taps.add(tap)
        lastInserted = null // a new word has started; stop offering old suggestions
        view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun onSwipe(dir: TypingView.Dir) {
        when (dir) {
            TypingView.Dir.RIGHT -> commitWordOrSpace()
            TypingView.Dir.LEFT -> deleteBack()
            TypingView.Dir.DOWN -> cycleSuggestion(+1)
            TypingView.Dir.UP -> cycleSuggestion(-1)
        }
    }

    override fun onZone(zone: TypingView.Zone) {
        when (zone) {
            TypingView.Zone.NEXT_KEYBOARD -> {
                speak("next keyboard")
                switchToNextInputMethod(false)
            }
            TypingView.Zone.SPACE -> commitWordOrSpace()
            TypingView.Zone.ENTER -> {
                if (taps.isNotEmpty()) commitWordOrSpace()
                sendEnter()
                speak("enter")
            }
        }
    }

    // ---- actions ----

    private fun decoder(): Decoder {
        val aspect = view?.rowAspect ?: 1.4f
        val d = decoder
        if (d != null && d.rowAspect == aspect) return d
        return Decoder(words, aspect).also { decoder = it }
    }

    private fun commitWordOrSpace() {
        val ic = currentInputConnection ?: return
        if (taps.isEmpty()) {
            ic.commitText(" ", 1)
            speak("space")
            return
        }
        suggestions = decoder().decode(taps)
        taps.clear()
        if (suggestions.isEmpty()) {
            speak("no match")
            return
        }
        sugIndex = 0
        lastCapitalized = shouldCapitalize()
        val word = applyCase(suggestions[0])
        ic.commitText("$word ", 1)
        lastInserted = word
        speak(word)
    }

    private fun deleteBack() {
        val ic = currentInputConnection ?: return
        if (taps.isNotEmpty()) {
            taps.removeAt(taps.lastIndex)
            speak("delete")
            return
        }
        lastInserted = null
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
        if (before.isEmpty()) return
        val trimmed = before.trimEnd()
        val wordStart = trimmed.lastIndexOf(' ') + 1
        val deleted = trimmed.substring(wordStart)
        ic.deleteSurroundingText(before.length - wordStart, 0)
        speak(if (deleted.isEmpty()) "delete" else "deleted $deleted")
    }

    private fun cycleSuggestion(step: Int) {
        val ic = currentInputConnection ?: return
        val prev = lastInserted
        if (prev == null || suggestions.size < 2) {
            speak("no suggestions")
            return
        }
        sugIndex = (sugIndex + step).mod(suggestions.size)
        val word = applyCase(suggestions[sugIndex])
        ic.deleteSurroundingText(prev.length + 1, 0)
        ic.commitText("$word ", 1)
        lastInserted = word
        speak(word)
    }

    private fun sendEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    // ---- helpers ----

    private fun shouldCapitalize(): Boolean {
        val before = currentInputConnection?.getTextBeforeCursor(3, 0)?.toString() ?: return false
        val t = before.trimEnd()
        return t.isEmpty() || t.endsWith(".") || t.endsWith("!") || t.endsWith("?")
    }

    private fun applyCase(w: String): String = when {
        w == "i" || w.startsWith("i'") -> "I" + w.substring(1)
        lastCapitalized -> w.replaceFirstChar { it.uppercase() }
        else -> w
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "blindkeys")
    }
}
