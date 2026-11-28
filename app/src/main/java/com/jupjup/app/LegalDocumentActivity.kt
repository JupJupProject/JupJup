package com.jupjup.app

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LegalDocumentActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_legal_document)

        val type = intent.getStringExtra(EXTRA_DOCUMENT_TYPE) ?: TYPE_PRIVACY
        findViewById<TextView>(R.id.legalTitleTextView).text = when (type) {
            TYPE_TERMS -> "이용약관"
            else -> "개인정보 처리방침"
        }
        findViewById<TextView>(R.id.legalBodyTextView).text = when (type) {
            TYPE_TERMS -> termsText()
            else -> privacyText()
        }
        findViewById<Button>(R.id.legalBackButton).setOnClickListener { finish() }
    }

    private fun privacyText(): String = """
        개인정보 처리방침
        운영자: 줍줍 프로젝트팀
        개인정보 문의: 출시 전에 실제 문의 이메일을 입력해야 합니다.
        시행일: 2026년 11월 29일 (프로젝트 초안)

        1. 처리 목적
        이메일 가입과 로그인, 닉네임·계정 관리, 그룹과 엽서 기능 제공, 동의 기록 보관에 사용합니다.
        사용자가 위치정보 이용을 허용한 경우 현재 위치를 지도에 표시하고 주변 장소의 이용 가능 여부를 확인합니다.

        2. 처리 항목
        필수: 이메일, 닉네임, Firebase 사용자 식별자(UID), 가입일, 약관·개인정보 동의 여부와 버전/시각
        선택: 현재 위치 좌표(위치정보 이용에 동의하고 기기 권한을 허용한 동안)
        그룹 사용 시: 그룹 이름, 초대 코드, 구성원 UID

        3. 보유 기간
        프로필과 닉네임 예약은 회원 탈퇴 시 삭제합니다. 탈퇴 시 그룹 구성원 목록에서 UID를 제거하고,
        방장이라면 남은 첫 구성원에게 방장 권한을 넘깁니다. 혼자 남은 그룹은 삭제합니다.
        엽서 공유 기록은 다른 구성원의 기록을 위해 유지하고 탈퇴자의 표시 정보는 익명화하는 것을 기준으로 합니다.
        현재 앱 소스에는 엽서 기록을 저장하는 기능이 아직 연결되어 있지 않습니다.

        4. 위치정보
        위치정보 이용은 선택 동의입니다. 동의하지 않으면 현재 위치 표시와 주변 엽서 장소 기능을 사용할 수 없습니다.
        현재 앱은 위치 좌표를 Firestore에 저장하지 않습니다. 위치 기능은 기기에서 동의를 확인한 뒤 활성화합니다.
        지도 표시에는 NAVER Maps SDK를 사용합니다. 출시 전 SDK의 처리 범위, 위치정보 관련 사업자 의무와 보유 기간을 확인해 고지해야 합니다.

        5. 이용자의 권리와 행사
        이용자는 개인정보 조회, 정정, 삭제, 처리 정지를 요청할 수 있습니다. 앱의 내 정보 화면에서 위치정보 동의를 변경하거나 회원 탈퇴할 수 있습니다.

        6. 제3자 서비스
        Firebase Authentication과 Firestore는 계정 인증과 데이터 저장에 사용합니다. NAVER Maps SDK는 지도 표시 기능에 사용합니다.
        현재 앱은 위치 좌표를 Firestore에 저장하지 않습니다. 앱은 위치 좌표를 지도 SDK의 위치 오버레이에 전달합니다.
        위탁 및 국외 이전 여부·항목·국가·시점·방법은 출시 전 실제 Firebase 프로젝트 설정과 운영 조건에 맞춰 확인해야 합니다.

        7. 개인정보 문의
        줍줍 프로젝트팀 / 연락 이메일: 출시 전 실제 주소 입력 필요

        이 문안은 현재 구현 기준의 출시 준비 초안입니다. 실제 운영자 연락처, 보유 기간, SDK 처리 및 법령상 의무를 확인한 뒤 공개해야 합니다.
    """.trimIndent()

    private fun termsText(): String = """
        줍줍 이용약관
        운영자: 줍줍 프로젝트팀
        문의처: 출시 전 실제 문의 이메일 입력 필요
        시행일: 2026년 11월 29일 (프로젝트 초안)

        1. 가입과 계정
        만 14세 이상만 가입할 수 있습니다. 가입자는 본인 이메일과 닉네임을 사용하고 계정 정보를 안전하게 관리해야 합니다.
        이메일 인증을 마쳐야 앱에 로그인할 수 있습니다.

        2. 서비스 이용
        줍줍은 지도 기반 장소 탐색, 디지털 엽서 수집, 그룹 연결과 엽서 공유를 위한 서비스입니다.
        위치정보 이용 동의와 기기 위치 권한을 허용하지 않으면 위치 기반 기능을 사용할 수 없습니다.

        3. 그룹과 공유 기록
        그룹은 최대 4명이며 초대 코드로 참여할 수 있습니다. 탈퇴자는 그룹에서 제거됩니다.
        방장이 탈퇴하면 남은 첫 구성원에게 권한을 넘기고, 혼자 남은 그룹은 삭제합니다.
        다른 이용자의 기록을 위해 기존 공유 엽서는 보존하고 탈퇴자 표시 정보를 익명화하는 것을 기준으로 합니다.

        4. 회원 탈퇴
        내 정보 화면에서 비밀번호 재확인 후 회원 탈퇴를 할 수 있습니다. 탈퇴하면 프로필과 닉네임 예약이 삭제되고 그룹에서 제거됩니다.

        출시 전에 실제 운영자 연락처와 공유 엽서 기록 처리 정책을 확인한 뒤 이 약관을 확정해야 합니다.
    """.trimIndent()

    companion object {
        const val EXTRA_DOCUMENT_TYPE = "document_type"
        const val TYPE_PRIVACY = "privacy"
        const val TYPE_TERMS = "terms"
    }
}
