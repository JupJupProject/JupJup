# Design

## Source of truth
- Status: Draft
- Last refreshed: 2026-11-29
- Primary product surfaces: 지도 홈, 로그인/회원가입, 개인정보, 그룹, 앨범
- Evidence reviewed: `app/src/main/res/layout/activity_main.xml`, `activity_login.xml`, `activity_signup.xml`, `activity_group.xml`; `MainActivity.kt`, `LoginActivity.kt`, `SignupActivity.kt`; 줍줍 프로젝트 기획서; [Kakao account setup guide](https://talktips.kakao.com/easyread/content/48), [Baemin account/withdrawal walkthrough](https://deletion.tistory.com/entry/%EB%B0%B0%EB%8B%AC%EC%9D%98%EB%AF%BC%EC%A1%B1-%EB%A1%9C%EA%B7%B8%EC%95%84%EC%9B%83-%EB%B0%8F-%ED%9A%8C%EC%9B%90%ED%83%88%ED%87%B4-%EB%B0%A9%EB%B2%95), [Android SplashScreen guidance](https://developer.android.com/develop/ui/views/launch/splash-screen)

## Brand
- Personality: 따뜻하고 믿을 수 있는, 일상을 엽서로 모으는 서비스
- Trust signals: 이메일 인증, 개인정보 수집 목적과 보유 기간의 명확한 안내, 탈퇴 전 데이터 영향 고지
- Avoid: 장식이 입력보다 앞서는 화면, 숨겨진 탈퇴 경로, 강제된 위치 권한 요청

## Product goals
- Goals: 장소 방문을 기록하고 그룹과 엽서를 나누기 쉽게 한다.
- Non-goals: 로그인 단계에서 불필요한 입력이나 동의를 요구하지 않는다.
- Success signals: 가입·인증·탈퇴 흐름을 사용자가 이해하고, 주요 CTA를 찾기 쉽다.

## Personas and jobs
- Primary personas: 장소를 방문하며 친구·연인과 소소한 경험을 공유하는 사용자
- User jobs: 이메일로 가입/로그인, 엽서를 수집, 그룹 참여, 계정 정보와 개인정보 관리
- Key contexts of use: 이동 중 한 손 사용, 위치 권한이 거부되거나 네트워크가 느린 상황

## Information architecture
- Primary navigation: 지도, 앨범, 그룹. 계정/개인정보는 홈 상단 프로필 버튼에서 접근
- Core routes/screens: Credits → 로그인/회원가입 → 지도 홈; 지도 홈 → 개인정보; 그룹 목록 → 그룹 상세
- Content hierarchy: 화면 목적과 주요 동작을 먼저, 보조 설정은 아래에 배치

## Design principles
- Clear before decorative: Kakao 가입 안내처럼 단계와 필수 약관을 분리하고, 핵심 입력과 다음 동작을 명확히 둔다.
- Trust is visible: 필수 동의와 위치 이용 목적을 별도로 설명하며, 거부 결과를 동의 전에 알려준다. Baemin 계정 관리 참고처럼 탈퇴 전 데이터 영향과 확인 단계를 분명히 둔다.
- Keep collection delightful: 작은 우표/엽서 모티프만 쓰고 지도와 입력 가독성을 해치지 않는다.
- Tradeoffs: 기존 보라색 브랜드 강조를 유지하면서 로그인/가입 표면에는 따뜻한 중립 배경을 더한다.

## Visual language
- Color: 종이색 배경 `#FFF9F0`, 잉크색 `#272331`, 기존 강조 보라 `#8963C7`, 보조 라일락 `#EEE8F7`, 성공 녹색 `#286A50`, 오류 적갈색 `#A33A32`
- Typography: 기본 Android sans; 화면 제목 24–28sp, 본문/동의 14–16sp, 보조 설명 12–14sp
- Spacing/layout rhythm: 8dp 단위, 화면 좌우 24dp, 입력 및 버튼 최소 48dp 높이
- Shape/radius/elevation: 입력과 표면은 적당한 둥근 모서리, 카드/버튼에 과한 그림자 금지
- Motion: 짧은 페이드/전환만 사용; credits는 1.5초 안팎 후 다음 화면으로 이동
- Imagery/iconography: 재사용 가능한 벡터/Material 아이콘과 작은 엽서 우표 장식, 실제 이미지에 의존하지 않음

## Components
- Existing components to reuse: Material 3 theme, XML EditText/Button/CheckBox, 기존 하단 탐색
- New/changed components: 상단 프로필 진입, 개인정보 카드, 동의 항목과 정책 링크, 명확한 탈퇴 확인 단계, credits screen
- Variants and states: 로딩, 비활성, 인증 대기, 인증 완료, 조회 오류, 오프라인
- Token/component ownership: 색상과 간격은 `values/colors.xml` 및 관련 dimens에 한곳에서 정의

## Accessibility
- Target standard: Android 접근성 권장사항을 따르고 출시 전 수동 검토
- Keyboard/focus behavior: 키보드 입력 순서가 화면 순서와 같고, 오류 시 해당 입력으로 포커스 이동
- Contrast/readability: 본문 14sp 이상, 체크박스 라벨 전체를 터치 가능하게 유지
- Screen-reader semantics: 모든 아이콘 버튼에 설명, 체크박스에 목적/필수 상태 표시
- Reduced motion and sensory considerations: 필수 정보 전달을 애니메이션에 의존하지 않음

## Responsive behavior
- Supported breakpoints/devices: Android, 작은 화면 포함, minSdk 24
- Layout adaptations: 로그인/가입/정책은 스크롤 가능, 홈 지도는 남은 공간 전체를 사용
- Touch/hover differences: 최소 48dp 터치 영역, hover 전용 동작 없음

## Interaction states
- Loading: 버튼 비활성화 및 상태 문구로 중복 요청 방지
- Empty: 그룹 없음/프로필 로드 실패 상태에 명확한 안내
- Error: 입력 필드와 근접한 한국어 오류, 재시도 방법 포함
- Success: 이메일 인증/저장 완료 후 다음 화면을 분명히 안내
- Disabled: 네트워크 요청 중에는 중복 탭을 막고, 필수 동의/검증 오류는 해당 입력과 안내 문구로 표시
- Offline/slow network: 재시도 안내, 저장 완료를 추측해 표시하지 않음

## Content voice
- Tone: 친절하고 짧은 한국어
- Terminology: 닉네임, 인증 메일, 개인정보 처리방침, 그룹, 엽서
- Microcopy rules: 오류 원인과 다음 행동을 함께 말하고 법률 용어를 풀어서 설명

## Implementation constraints
- Framework/styling system: Android Kotlin + XML, existing Material 3 theme, Firebase Auth/Firestore, Naver Maps SDK
- Design-token constraints: 기존 `#8963C7` 강조색을 유지하고 임의의 새 색상 반복을 피함
- Performance constraints: 지도 로딩과 인증 네트워크 요청을 UI thread에서 막지 않음
- Compatibility constraints: minSdk 24; credits route should coexist with Android 12+ system splash
- Test/screenshot expectations: assembleDebug plus emulator review for login/signup/profile/deletion/credits

## Open questions
- [ ] 운영자 문의 이메일: 사용자 미정; 출시 전 입력 필요
- [x] 가입 연령: 만 14세 이상으로 제한
- [x] 탈퇴 시 그룹에서 제거, 방장 승계, 혼자 남은 그룹 삭제; 다른 회원의 공유 기록은 유지하고 발신자 표시 익명화 기준
- [ ] 현재 위치를 Firebase에 저장하지 않는다는 코드 상태는 확인됨; NAVER SDK 및 법정 위치정보 사업자 의무는 출시 전 검토 필요
- [ ] 엽서 전송 데이터 모델이 추가되면 탈퇴 시 발신자 익명화 로직도 함께 구현
