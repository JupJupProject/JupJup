package com.jupjup.app

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat

/**
 * 개인정보 처리방침 / 이용약관.
 * 문안은 조항(제목 + 항목) 단위로 나눠 두고, 화면에서는 조항 제목 · 점 목록 · 끝 안내 상자로 그린다.
 * 문장은 바꾸지 않고 줄바꿈 위치만 정리했다(한 문장이 중간에서 끊기지 않게, 관련 문장끼리 한 항목).
 */
class LegalDocumentActivity : AppCompatActivity() {

    /** label이 있으면 "label: text"로 쓰고 label만 굵게 */
    private data class Item(val text: String, val label: String? = null)
    private data class Section(val title: String, val items: List<Item>)
    private data class LegalDocument(
        val title: String,
        val meta: List<Pair<String, String>>,
        val sections: List<Section>,
        val note: String,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_legal_document)

        val type = intent.getStringExtra(EXTRA_DOCUMENT_TYPE) ?: TYPE_PRIVACY
        val document = if (type == TYPE_TERMS) terms() else privacy()
        findViewById<TextView>(R.id.legalTitleTextView).text = document.title
        render(findViewById(R.id.legalContent), document)
        findViewById<android.view.View>(R.id.legalBackButton).setOnClickListener { finish() }
    }

    // ---------- 그리기 ----------

    private fun render(container: LinearLayout, document: LegalDocument) {
        // 운영자 · 문의 · 시행일
        val metaBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_box_sunken)
            val pad = dimen(R.dimen.space_4)
            setPadding(pad, dimen(R.dimen.space_3), pad, dimen(R.dimen.space_3))
        }
        document.meta.forEachIndexed { index, (label, value) ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                text(label, R.style.TextAppearance_JupJup_BodySmall),
                LinearLayout.LayoutParams(dimen(R.dimen.legal_meta_label_width), ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            row.addView(
                text(value, R.style.TextAppearance_JupJup_BodySmall, R.color.ink),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            metaBox.addView(row, params(top = if (index == 0) 0 else dimen(R.dimen.space_1)))
        }
        container.addView(metaBox, params())

        // 조항
        for (section in document.sections) {
            val title = text(section.title, R.style.TextAppearance_JupJup_Headline, R.color.ink).apply {
                isFocusable = false
                setAccessibilityHeadingCompat()
            }
            container.addView(title, params(top = dimen(R.dimen.space_6)))
            section.items.forEachIndexed { index, item ->
                container.addView(bullet(item), params(top = dimen(if (index == 0) R.dimen.space_2 else R.dimen.space_1)))
            }
        }

        // 끝 안내
        val note = text(document.note, R.style.TextAppearance_JupJup_BodySmall).apply {
            setBackgroundResource(R.drawable.bg_box_sunken)
            val pad = dimen(R.dimen.space_4)
            setPadding(pad, dimen(R.dimen.space_3), pad, dimen(R.dimen.space_3))
        }
        container.addView(note, params(top = dimen(R.dimen.space_8)))
    }

    /** "·" 열 + 본문 열. 본문이 두 줄로 넘어가도 점 아래로 파고들지 않는다. */
    private fun bullet(item: Item): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            text("·", R.style.TextAppearance_JupJup_Body, R.color.ink_muted).apply {
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dimen(R.dimen.space_4), ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        val body = SpannableStringBuilder()
        if (item.label != null) {
            body.append(item.label)
            body.setSpan(StyleSpan(Typeface.BOLD), 0, item.label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            body.append(": ")
        }
        body.append(item.text)
        row.addView(
            text(body, R.style.TextAppearance_JupJup_Body, R.color.ink),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        return row
    }

    private fun text(value: CharSequence, style: Int, color: Int? = null) = TextView(this).apply {
        TextViewCompat.setTextAppearance(this, style)
        if (color != null) setTextColor(ContextCompat.getColor(context, color))
        text = keepWords(value)
    }

    /**
     * 한글은 기본적으로 글자 사이 어디서든 줄이 바뀐다("지/도", "확인합니/다").
     * 띄어쓰기가 아닌 글자 사이에 WORD JOINER(U+2060)를 넣어 어절 단위로만 줄을 바꾸게 한다.
     * (Android 13의 lineBreakWordStyle=phrase는 한국어에 적용되지 않았다)
     */
    private fun keepWords(value: CharSequence): CharSequence {
        val out = SpannableStringBuilder(value)
        var i = out.length - 1
        while (i > 0) {
            if (!out[i].isWhitespace() && !out[i - 1].isWhitespace()) out.insert(i, WORD_JOINER)
            i--
        }
        return out
    }

    private fun TextView.setAccessibilityHeadingCompat() {
        androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
    }

    private fun params(top: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = top }

    private fun dimen(id: Int) = resources.getDimensionPixelSize(id)

    // ---------- 문안 ----------

    private fun privacy() = LegalDocument(
        title = "개인정보 처리방침",
        meta = listOf(
            "운영자" to "줍줍 프로젝트팀",
            "문의" to "출시 전에 실제 문의 이메일을 입력해야 합니다.",
            "시행일" to "2026년 11월 29일 (프로젝트 초안)",
        ),
        sections = listOf(
            Section(
                "1. 처리 목적",
                listOf(
                    Item("이메일 가입과 로그인, 닉네임·계정 관리, 그룹과 엽서 기능 제공, 동의 기록 보관에 사용합니다."),
                    Item("사용자가 위치정보 이용을 허용한 경우 현재 위치를 지도에 표시하고 주변 장소의 이용 가능 여부를 확인합니다."),
                ),
            ),
            Section(
                "2. 처리 항목",
                listOf(
                    Item("이메일, 닉네임, Firebase 사용자 식별자(UID), 가입일, 약관·개인정보 동의 여부와 버전/시각", label = "필수"),
                    Item("현재 위치 좌표(위치정보 이용에 동의하고 기기 권한을 허용한 동안)", label = "선택"),
                    Item("그룹 이름, 초대 코드, 구성원 UID", label = "그룹 사용 시"),
                ),
            ),
            Section(
                "3. 보유 기간",
                listOf(
                    Item("프로필과 닉네임 예약은 회원 탈퇴 시 삭제합니다."),
                    Item("탈퇴 시 그룹 구성원 목록에서 UID를 제거하고, 방장이라면 남은 첫 구성원에게 방장 권한을 넘깁니다. 혼자 남은 그룹은 삭제합니다."),
                    Item("엽서 공유 기록은 다른 구성원의 기록을 위해 유지하고 탈퇴자의 표시 정보는 익명화하는 것을 기준으로 합니다."),
                    Item("현재 앱 소스에는 엽서 기록을 저장하는 기능이 아직 연결되어 있지 않습니다."),
                ),
            ),
            Section(
                "4. 위치정보",
                listOf(
                    Item("위치정보 이용은 선택 동의입니다. 동의하지 않으면 현재 위치 표시와 주변 엽서 장소 기능을 사용할 수 없습니다."),
                    Item("현재 앱은 위치 좌표를 Firestore에 저장하지 않습니다. 위치 기능은 기기에서 동의를 확인한 뒤 활성화합니다."),
                    Item("지도 표시에는 NAVER Maps SDK를 사용합니다. 출시 전 SDK의 처리 범위, 위치정보 관련 사업자 의무와 보유 기간을 확인해 고지해야 합니다."),
                ),
            ),
            Section(
                "5. 이용자의 권리와 행사",
                listOf(
                    Item("이용자는 개인정보 조회, 정정, 삭제, 처리 정지를 요청할 수 있습니다."),
                    Item("앱의 내 정보 화면에서 위치정보 동의를 변경하거나 회원 탈퇴할 수 있습니다."),
                ),
            ),
            Section(
                "6. 제3자 서비스",
                listOf(
                    Item("Firebase Authentication과 Firestore는 계정 인증과 데이터 저장에 사용합니다."),
                    Item("NAVER Maps SDK는 지도 표시 기능에 사용합니다."),
                    Item("현재 앱은 위치 좌표를 Firestore에 저장하지 않습니다. 앱은 위치 좌표를 지도 SDK의 위치 오버레이에 전달합니다."),
                    Item("위탁 및 국외 이전 여부·항목·국가·시점·방법은 출시 전 실제 Firebase 프로젝트 설정과 운영 조건에 맞춰 확인해야 합니다."),
                ),
            ),
            Section(
                "7. 개인정보 문의",
                listOf(
                    Item("줍줍 프로젝트팀"),
                    Item("출시 전 실제 주소 입력 필요", label = "연락 이메일"),
                ),
            ),
        ),
        note = "이 문안은 현재 구현 기준의 출시 준비 초안입니다. 실제 운영자 연락처, 보유 기간, SDK 처리 및 법령상 의무를 확인한 뒤 공개해야 합니다.",
    )

    private fun terms() = LegalDocument(
        title = "이용약관",
        meta = listOf(
            "운영자" to "줍줍 프로젝트팀",
            "문의처" to "출시 전 실제 문의 이메일 입력 필요",
            "시행일" to "2026년 11월 29일 (프로젝트 초안)",
        ),
        sections = listOf(
            Section(
                "1. 가입과 계정",
                listOf(
                    Item("만 14세 이상만 가입할 수 있습니다."),
                    Item("가입자는 본인 이메일과 닉네임을 사용하고 계정 정보를 안전하게 관리해야 합니다."),
                    Item("이메일 인증을 마쳐야 앱에 로그인할 수 있습니다."),
                ),
            ),
            Section(
                "2. 서비스 이용",
                listOf(
                    Item("줍줍은 지도 기반 장소 탐색, 디지털 엽서 수집, 그룹 연결과 엽서 공유를 위한 서비스입니다."),
                    Item("위치정보 이용 동의와 기기 위치 권한을 허용하지 않으면 위치 기반 기능을 사용할 수 없습니다."),
                ),
            ),
            Section(
                "3. 그룹과 공유 기록",
                listOf(
                    Item("그룹은 최대 4명이며 초대 코드로 참여할 수 있습니다."),
                    Item("탈퇴자는 그룹에서 제거됩니다. 방장이 탈퇴하면 남은 첫 구성원에게 권한을 넘기고, 혼자 남은 그룹은 삭제합니다."),
                    Item("다른 이용자의 기록을 위해 기존 공유 엽서는 보존하고 탈퇴자 표시 정보를 익명화하는 것을 기준으로 합니다."),
                ),
            ),
            Section(
                "4. 회원 탈퇴",
                listOf(
                    Item("내 정보 화면에서 비밀번호 재확인 후 회원 탈퇴를 할 수 있습니다."),
                    Item("탈퇴하면 프로필과 닉네임 예약이 삭제되고 그룹에서 제거됩니다."),
                ),
            ),
        ),
        note = "출시 전에 실제 운영자 연락처와 공유 엽서 기록 처리 정책을 확인한 뒤 이 약관을 확정해야 합니다.",
    )

    companion object {
        const val EXTRA_DOCUMENT_TYPE = "document_type"
        const val TYPE_PRIVACY = "privacy"
        const val TYPE_TERMS = "terms"
        private const val WORD_JOINER = "⁠"
    }
}
