package com.jupjup.app

import android.text.InputFilter
import android.widget.EditText

/**
 * 이메일·비밀번호 칸용.
 * 한글이 들어오면 걸러 내고 안내 문구(GUIDE)를 보여 준다 (showGuide(true)).
 * 영문을 다시 치거나 칸을 벗어나면 숨긴다 (showGuide(false)).
 *
 * 참고: 에뮬레이터에 Mac 키보드로 한글을 치면 애초에 글자가 안 들어온다(에뮬레이터 한계).
 * 화면 키보드(실제 폰과 같음)로 쳐야 이 동작을 확인할 수 있다.
 */
object EnglishOnlyInput {

    const val GUIDE = "한글은 입력할 수 없어요. 영문으로 입력해 주세요."

    // 한글 자모(옛한글 포함), 호환 자모, 완성형 음절
    private val HANGUL = Regex("[\\u1100-\\u11FF\\u3130-\\u318F\\uA960-\\uA97F\\uAC00-\\uD7A3\\uD7B0-\\uD7FF]")

    fun containsHangul(text: CharSequence): Boolean = HANGUL.containsMatchIn(text)

    fun attach(input: EditText, showGuide: (Boolean) -> Unit) {
        input.filters = input.filters + InputFilter { source, start, end, _, _, _ ->
            val typed = source.subSequence(start, end)
            when {
                containsHangul(typed) -> {
                    input.post { showGuide(true) }
                    HANGUL.replace(typed, "")
                }
                typed.isNotEmpty() -> {
                    input.post { showGuide(false) }
                    null
                }
                else -> null // 지우기
            }
        }

        val previous = input.onFocusChangeListener
        input.setOnFocusChangeListener { view, hasFocus ->
            previous?.onFocusChange(view, hasFocus)
            if (!hasFocus) showGuide(false)
        }
    }
}
