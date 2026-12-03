# Design

## Source of truth
- Status: Draft
- Last refreshed: 2026-12-03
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
- Tradeoffs: ~~기존 보라색 브랜드 강조를 유지하면서 로그인/가입 표면에는 따뜻한 중립 배경을 더한다.~~ (2026-12-03 변경: 엽서 3종의 종이 톤과 맞추려고 강조색을 우편 레드로 교체) ~~따뜻한 종이색 배경과 잉크색은 유지하고, 강조색은 엽서·우체통·소인을 연상시키는 우편 레드를 쓴다.~~ (2026-12-03 A 스타일 확정: 레드 버튼이 화면을 무겁게 만들어 주 버튼은 잉크색으로, 레드는 소인 장식으로만 축소) 주 버튼은 잉크색 캡슐, 선택 상태는 복숭아색, 우편 레드는 소인·우표 장식에만 쓴다. 자세한 값은 아래 "디자인 기준 (A 스타일)".

## Visual language
- Color: ~~종이색 배경 `#FFF9F0`, 잉크색 `#272331`, 기존 강조 보라 `#8963C7`, 보조 라일락 `#EEE8F7`, 성공 녹색 `#286A50`, 오류 적갈색 `#A33A32`~~ (2026-12-03 강조색 교체)
- ~~Color: 종이색 배경 `#FFF9F0`, 잉크색 `#272331`, 강조 우편 레드 `#B5442F`(종이 대비 5.2:1), 진한 레드 `#8E2F22`, 보조 레드 틴트 `#FBE9E3`, 성공 녹색 `#286A50`, 오류 적갈색 `#A33A32`. 엽서 3종 색은 `colors.xml`의 `postcard_*` 토큰으로 관리~~ (2026-12-03 A 스타일 색으로 교체. "디자인 기준 (A 스타일) > 4. 색". 엽서 3종 `postcard_*` 토큰은 그대로)
- ~~Typography: 기본 Android sans; 화면 제목 24–28sp, 본문/동의 14–16sp, 보조 설명 12–14sp~~ (2026-12-03 글자 토큰 8단계로 고정. "1. 글자")
- ~~Spacing/layout rhythm: 8dp 단위, 화면 좌우 24dp, 입력 및 버튼 최소 48dp 높이~~ (2026-12-03 4dp 단위, 화면 좌우 20dp로 변경. "2. 간격")
- ~~Shape/radius/elevation: 입력과 표면은 적당한 둥근 모서리, 카드/버튼에 과한 그림자 금지~~ (2026-12-03 크기별 반지름 표로 구체화. "3. 모서리")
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
- ~~Contrast/readability: 본문 14sp 이상, 체크박스 라벨 전체를 터치 가능하게 유지~~ (2026-12-03 본문 16sp로 상향, 글자 대비 4.5:1 명시)
- Contrast/readability: 본문 16sp, 12sp 미만 금지, 글자 대비 4.5:1 이상. 체크박스 라벨 전체를 터치 가능하게 유지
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
- Design-token constraints: ~~기존 `#8963C7` 강조색을 유지하고 임의의 새 색상 반복을 피함~~ (2026-12-03 강조색 교체) ~~강조색은 `brand_primary`(`#B5442F`) 토큰으로만 참조하고 레이아웃에 hex를 직접 쓰지 않음~~ (2026-12-03 A 스타일 토큰으로 교체)
- Design-token constraints: 레이아웃에 hex·dp·sp 숫자를 직접 쓰지 않는다. 색은 `colors.xml`, 간격·반지름은 `dimens.xml`, 글자는 `TextAppearance.JupJup.*`, 모양은 `ShapeAppearance.JupJup.*`로만 참조한다.
- Performance constraints: 지도 로딩과 인증 네트워크 요청을 UI thread에서 막지 않음
- Compatibility constraints: minSdk 24; credits route should coexist with Android 12+ system splash
- Test/screenshot expectations: assembleDebug plus emulator review for login/signup/profile/deletion/credits

## 디자인 기준 (A 스타일)

2026-12-03 확정. 시안은 디자인 캔버스 2행(로그인·홈·앨범·그룹·채팅·내 정보)에 있다. 값은 `values/colors.xml`, `values/dimens.xml`, `values/type.xml`, `values/shapes.xml`에 토큰으로 들어 있고, 여기에는 **왜 그렇게 정했는지**와 **어디에 무엇을 쓰는지**를 적는다. 글자·간격·모서리·버튼 규칙은 페이체크 `DESIGN.md`에서 Android에 맞는 부분만 가져왔다.

스타일 이름은 "M3 Expressive + 촉각 엽서"다. 화면 틀은 Material 3의 캡슐 버튼·알약 내비를 쓰고, 엽서만 흰 테두리·기울기·그림자로 손에 잡히는 종이처럼 보이게 한다. 화면마다 강도는 달라도(채팅은 차분하게, 앨범은 엽서를 크게) 아래 토큰은 모든 화면이 같이 쓴다.

### 1. 글자

| 토큰 | 크기 | 행간 | 서체·굵기 | 쓰는 곳 |
|---|---|---|---|---|
| `Display` | 30sp | 36sp | 잘난체 고딕 | 탭 화면 제목(앨범, 그룹) |
| `Title1` | 24sp | 30sp | 잘난체 고딕 | 하위 화면 제목(내 정보), 큰 숫자(3 / 10, 통계) |
| `Title2` | 18sp | 26sp | 본문 서체 600 | 상단바 제목, 그룹 카드 이름, 프로필 이름 |
| `Headline` | 16sp | 22sp | 본문 서체 600 | 버튼, 엽서 카드 제목, 장소 이름 |
| `Body` | 16sp | 24sp | 본문 서체 400 | 말풍선, 설정 목록, 입력 칸 |
| `BodySmall` | 14sp | 21sp | 본문 서체 400 | 보조 설명, 그룹 메타, 보낸 사람 이름 |
| `Label` | 14sp | 18sp | 본문 서체 600 | 탭, 배지, 작은 버튼 |
| `Caption` | 12sp | 17sp | 본문 서체 400 | 시각, 내비 라벨, 날짜 칩 |

- 레이아웃에서 `textSize`를 직접 쓰지 않는다. `android:textAppearance="@style/TextAppearance.JupJup.Body"`처럼 토큰만 쓴다.
- 12sp 미만은 쓰지 않는다. 예외는 엽서 소인 안의 장소명·날짜(9–10sp)뿐이고, 소인은 장식이라 `importantForAccessibility="no"`로 숨긴다. 같은 정보는 엽서 아래 글자로 따로 보여 준다.
- 굵기는 400 / 600 두 단계만 쓴다. 잘난체 고딕은 굵기가 하나라 따로 센다.
- 잘난체 고딕은 `Display`·`Title1`에만 쓴다. 작은 크기에서 쓰면 로고처럼 보여서 화면이 시끄러워진다.
- 잘난체 제목에만 `title_shadow`(`#FFC4B5`) 2dp 그림자를 준다. 그림자를 빨강으로 했을 때 경고처럼 보여서 살구색으로 바꿨다.
- 높이를 고정하지 않고 `minHeight`를 쓴다. 기기 글자 크기를 키워도 잘리지 않아야 한다.
- 본문 서체는 IBM Plex Sans KR. `res/font`에 넣기 전까지는 시스템 sans(`sans-serif`, 600은 `sans-serif-medium`)로 대신한다(Open questions).

### 2. 간격

4dp 단위에서 아래 값만 쓴다. `dimens.xml`의 `space_*`.

| 토큰 | 값 | 쓰는 곳 |
|---|---|---|
| `space_1` | 4dp | 라벨-값, 숫자-라벨, 탭 바탕 안쪽 |
| `space_2` | 8dp | 제목-본문, 아이콘-글자, 엽서 흰 테두리 |
| `space_3` | 12dp | 카드 안 묶음, 버튼 사이, 말풍선 사이 |
| `space_4` | 16dp | 카드 안쪽, 카드 사이 |
| `space_5` | 20dp | 화면 좌우 여백만 |
| `space_6` | 24dp | 화면 제목 위, 하단 버튼 위 |
| `space_8` | 32dp | 구역 사이 |
| `space_12` | 48dp | 큰 구역 |

- 안쪽 여백은 바깥 간격보다 크지 않게 한다.
- 계층이 올라갈수록 간격이 커진다: 라벨-값 < 제목-본문 < 카드 안 요소 < 카드 사이 < 구역 사이.
- 예외: 말풍선 안쪽은 세로 10dp·가로 14dp. 8/12로 하면 한 줄 말풍선이 너무 납작하거나 커진다.

### 3. 모서리

요소가 클수록 반지름을 키우고, 겹치면 안쪽은 `바깥 반지름 − 안쪽 여백`, 화면 끝에 닿으면 각지게 둔다. 스쿼클은 Android XML(`MaterialShapeDrawable`)이 둥근 모서리·잘린 모서리만 그려서 쓰지 않는다.

| 대상 | 반지름 | 토큰 |
|---|---|---|
| 주 버튼, 보조 버튼, 입력 칸, 배지, 탭, 내비 활성 알약 | 캡슐 | `ShapeAppearance.JupJup.Pill` |
| 카드(그룹, 통계, 설정 묶음, 진행 카드) | 24dp | `ShapeAppearance.JupJup.Large`, `radius_large` |
| 엽서 바깥(흰 테두리), 빈 칸 점선 상자, 말풍선 | 16dp | `ShapeAppearance.JupJup.Medium`, `radius_medium` |
| 엽서 사진(바깥 16 − 테두리 8), 썸네일 | 8dp | `ShapeAppearance.JupJup.Small`, `radius_small` |
| 작은 썸네일 사진(바깥 8 − 테두리 4) | 4dp | `radius_xsmall` |
| 지도 마커(바깥 12 / 테두리 4 / 사진 8) | 12dp | `radius_marker` |
| 상단바, 하단 내비, 채팅 입력바 | 0 | 없음 |

- 말풍선은 보낸 사람 쪽 위 모서리 하나만 4dp로 줄여 누가 보냈는지 방향을 보여 준다.
- 엽서 바깥과 사진 반지름이 같으면 모서리 쪽 흰 테두리만 두꺼워 보인다. 바깥 16 / 테두리 8 / 사진 8로 맞춘다.

### 4. 색

색 하나에 뜻 하나. 대비는 `paper` 배경 기준.

| 토큰 | 값 | 뜻 | 쓰는 곳 |
|---|---|---|---|
| `paper` | `#FFF8F5` | 화면 바탕 | 모든 화면 배경 |
| `paper_dim` | `#F7F3F0` | 대화 바탕 | 채팅 배경(흰 말풍선이 떠 보이게) |
| `surface` | `#FFFFFF` | 올라온 면 | 카드, 받은 말풍선, 하단 내비, 엽서 테두리 |
| `surface_sunken` | `#F3E7E2` | 들어간 면 | 탭 바탕, 보조 버튼, 날짜 칩 |
| `ink` | `#2B1714` | 글자, 주된 행동 | 본문, 주 버튼 바탕 (16:1) |
| `ink_secondary` | `#5C4A46` | 보조 글자 | 메타, 보조 설명 (7.9:1) |
| `ink_muted` | `#7A6A65` | 가장 연한 글자 | 시각, 빈 칸 안내, 입력 힌트 (4.9:1). 이보다 연한 색은 글자에 쓰지 않는다. `surface_sunken` 위에서는 4.2:1이라 쓰지 않는다 |
| `line` / `divider` / `line_dashed` | `#EAD9D3` / `#EFE4DF` / `#D9C5BE` | 경계 | 입력 테두리 / 상단바·내비 경계, 목록 구분선 / 빈 칸·점선 버튼 |
| `peach` + `on_peach` | `#FFDAD3` + `#8C1D10` | 선택됨, 내 것 | 내비 활성 알약, 보낸 말풍선, 채팅 "엽서" 버튼 (7.0:1) |
| `title_shadow` | `#FFC4B5` | 장식 | 잘난체 제목 그림자만 |
| `stamp_red` | `#B5442F` | 장식 | 엽서 소인·우표만. 버튼·글자·상태에 쓰지 않는다 |
| `success` | `#286A50` | 오늘 주운 것, 완료 | "오늘" 배지, 수집 가능 표시 |
| `error` | `#A33A32` | 오류 | 입력 오류, 탈퇴 확인 대화상자. 항상 아이콘·문구와 같이 |
| `avatar_*` | 민트·하늘·버터·모래 4톤 | 장식 | 그룹 멤버 이니셜 아바타. 복숭아는 "내 것"과 겹쳐서 뺐다 |

- 색만으로 뜻을 전하지 않는다. 새 소식은 "새 엽서 2"처럼 글자로, 진행은 "3 / 10" 숫자와 같이 쓴다.
- 새 엽서·새 메시지 배지는 `ink` 바탕에 `paper` 글자. 복숭아는 "선택됨" 뜻이라 배지에 쓰지 않는다.
- 지금은 라이트 모드만 지원한다(Open questions).

### 5. 버튼과 누르는 영역

| 컴포넌트 | 높이 | 모양·색 | 쓰는 곳 |
|---|---|---|---|
| 주 버튼 | 56dp | 캡슐, `ink` 바탕 `paper` 글자, `Headline` | 화면의 주된 행동 하나(로그인, 엽서 줍기, 엽서 보내기 확정) |
| 작은 주 버튼 | 48dp | 캡슐, `ink`, `Label` + 아이콘 | 화면 제목 옆 "새 그룹" |
| 보조 버튼 | 48dp | 캡슐, `surface_sunken` 바탕 `ink` 글자 | 로그아웃, 취소 |
| 선택 버튼 | 48dp | 캡슐, `peach` 바탕 `on_peach` 글자 | 채팅 입력바 "엽서" |
| 점선 버튼 | 56dp | 캡슐, `line_dashed` 1.5dp 점선 | 초대 코드로 참여하기 |
| 아이콘 버튼 | 48×48dp | 아이콘 22–24dp, 누르는 영역만 넓힘 | 뒤로, 메뉴, 보내기 |
| 글자 링크 | 48dp | 바탕 없음, `ink_secondary` 밑줄 | 회원 탈퇴 |

- 누르는 곳은 48×48dp 이상(Material 기준). 페이체크는 44px(Apple 기준)이지만 줍줍은 Android 앱이라 48dp로 둔다.
- 한 화면에 `ink` 주 버튼은 하나만.
- 탭은 바탕 48dp(안쪽 4dp) 안에 40dp 흰 캡슐로 선택을 표시한다. 누르는 영역은 48dp 전체.
- 하단 내비는 80dp, 활성 항목은 64×32dp `peach` 알약.
- 높이는 `layout_height`로 고정하지 않고 `minHeight`로 둔다.

### 6. 엽서 카드 (촉각)

- 흰 테두리 8dp + 사진 + 반지름 16/8(3장).
- 기울기는 −1.5° ~ +1.5° 안에서 카드마다 다르게. 더 기울이면 목록이 어지러워 보인다.
- 그림자는 `elevation` 2–4dp. 웹 시안의 두 겹 그림자는 Android에서 `elevation` 하나로 대신한다.
- 아직 못 주운 장소는 사진 대신 `line_dashed` 2dp 점선 상자 + 위치 아이콘 + "가서 주워보세요".

### 7. 움직임

0.6초 이하. 기기의 애니메이션 배율이 0이면(`Settings.Global.ANIMATOR_DURATION_SCALE`) 끈다.

| 효과 | 쓰는 곳 |
|---|---|
| 리플 | 누를 수 있는 모든 것(Material 기본) |
| 소인 찍힘: 커졌다 제자리로 + 살짝 회전(0.4초) | 엽서를 주운 순간 한 번 |
| 화면 전환 | Material 기본 전환 |
| 스플래시 도장 쾅(1.1초): 나무 도장이 떨어져 찍히고 들려 나가면 자국이 남음 | 앱을 켤 때 한 번. 시스템 스플래시 바로 뒤 같은 종이색 화면에서 재생하고, 그동안 로그인 상태를 확인 |

- 새 효과를 늘리지 않는다. 엽서를 줍는 순간 하나만 눈에 띄게 둔다.

### 8. 아이콘과 문구

- Material Symbols 선 아이콘(2dp 선). 이모지를 아이콘이나 이름 꾸밈으로 쓰지 않는다.
- 숫자나 아이콘을 작은 네모 상자 안에 넣어 꾸미지 않는다.
- 제목 위에 작은 라벨을 달지 않는다. 라벨에 영어를 섞지 않는다. 설정 화면의 묶음 제목("계정", "설정")은 목록 구분이라 예외.
- 문구는 구체적으로: "가서 주워보세요", "엽서가 도착했어요", "새 엽서 2".

위 세 가지는 AI가 만든 화면에서 흔히 보이는 장식이라 뺀다(페이체크 2단계와 같은 이유).

### 9. 카카오 로그인 버튼 (예외)

카카오 로그인 디자인 가이드를 따르고 우리 토큰을 적용하지 않는다.

- 배경 `#FEE500`, 심볼 `#000000`, 레이블 `#000000` 85%, 모서리 12dp. 캡슐로 만들지 않는다.
- 레이블 높이는 버튼 높이의 1/3 이하. 56dp 버튼에 16sp.
- 심볼 모양·비율·색을 바꾸지 않는다.

### 10. 레이아웃

- 화면 좌우 여백 20dp. 360dp 폭(글 폭 320dp)에서도 가로로 넘치지 않아야 한다.
- edge-to-edge: 상단바는 상태 표시줄 인셋, 하단 내비·채팅 입력바는 내비게이션 바 인셋과 키보드(IME) 인셋을 지킨다.

### 11. 고친 뒤 확인할 것

- 360dp·412dp 에뮬레이터에서 가로로 넘치지 않는지
- 기기 글자 크기 최대에서 글자가 잘리지 않는지
- 누르는 곳 48dp, 글자 대비 4.5:1 (Accessibility Scanner)
- TalkBack으로 아이콘 버튼 설명과 소인 숨김이 맞는지
- 애니메이션 배율 0에서 소인 효과가 꺼지는지

### 12. 지금까지 바뀐 과정

git에는 무엇을 바꿨는지만 남아서 이유를 적어 둔다.

- **1단계. 보라 → 우편 레드 (12/03).** 보라 `#8963C7`이 엽서 3종의 종이 톤과 맞지 않아 강조색을 우편 레드 `#B5442F`로 바꿨다. 에뮬레이터에서 인트로~로그인을 보니 레드 버튼이 무겁고 촌스러워서 스타일 방향부터 다시 정하기로 했다.
- **2단계. 스타일 방향 (12/03).** 기획 레퍼런스는 썸원·셋로그지만 베끼지 않고, 캐릭터를 만들 시간이 없어 귀여움/감성 대신 트렌드 조합 3개(A M3 Expressive + 촉각 엽서, B 에디토리얼, C 벤토 + 리소그래프)를 비교했다. A를 골랐다.
- **3단계. 로고 서체 (12/03).** Bagel Fat One은 너무 귀엽고, Gasoek·구글 폰트 후보·대구북성로·을지로오래오래·빙그레따옴은 맞지 않았다. 여기어때 잘난체 고딕으로 정했다. 분홍·빨강 그림자는 경고처럼 보여 살구 `#FFC4B5`로 바꿨다.
- **4단계. 실무 기준 맞추기 (12/03).** 페이체크 기준을 가져와 글자 13종을 8단계로 줄이고, 말풍선·목록 15px을 16sp로 키웠다. 대비 3.9:1이던 `#8A7A75`를 `ink_muted`(4.9:1)로 올렸다. 복숭아색에 붙어 있던 뜻 6개를 "선택됨/내 것" 하나로 줄였다. 레드는 소인 장식으로만 남기고 회원 탈퇴는 보조 글자색 링크로 바꿨다. 카카오 버튼을 캡슐에서 가이드의 12dp로 바꿨다. "수정"·탭 버튼 누르는 영역을 48dp로 넓혔다.
- **5단계. 앱 아이콘과 스플래시 (12/03).** 첫 후보 5개(잘난 줍, 우표, 소인, 엽서+핀, 쿠키)는 모두 탈락. "도장 자국" 하나로 묶은 두 번째 후보 중 **원형 인장 + 띠**(두 겹 원, 띠에 "줍줍", −14° 회전, `stamp_red`)로 정했다. 앱 아이콘·스플래시 자국·엽서 줍기 효과가 같은 자국을 쓴다. 스플래시는 참고 영상(도장 찍는 쇼츠)처럼 나무 도장이 내려와 찍히고 들려 나가는 1.1초 동작. 도장은 처음에 위에서 본 원형 손잡이로 그렸다가 어색해서, 옆에서 본 둥근 손잡이 + 목 + 원형 받침 나무 도장으로 바꿨다. 받침은 자국이 원형이라 사각 대신 원형.
- **6단계. 시안을 코드로 (12/03).** 토큰 PR(#15) 머지 후 `feat/design-screens`에서 옮겼다.
  - **첫 화면 흐름:** 시스템 스플래시(종이색, 아이콘 숨김) → `SplashActivity` 도장 1.1초(그동안 자동 로그인 확인, 최대 4초) → 홈 또는 시작 화면. 애니메이션 끔 설정이면 자국만 보여 준다. 만든 사람(`CreditsActivity`)은 첫 화면에서 빼서 내 정보 > 만든 사람으로 옮겼다.
  - **시작·로그인:** `LoginActivity` 한 화면에서 시작(카카오로 시작하기 / 이메일로 로그인)과 이메일 로그인을 전환한다. 카카오 OIDC 흐름(`pendingAuthResult` 포함)이 한 곳에 있어야 해서 화면을 나누지 않았다. 이메일 로그인에 "비밀번호를 잊었어요"(재설정 메일)를 붙였다.
  - **홈:** 지도는 화면 끝까지, 떠 있는 알약 바(로고·모은 곳 N/10·내 정보), 아래 장소 시트. 마커는 엽서 썸네일: 모은 곳 컬러+초록 체크, 아직 흑백 60%, 선택 72dp+잉크 테두리. 지도 로고가 가리지 않게 `setContentPadding`.
  - **앨범·그룹·채팅·내 정보:** 공용 하단 내비(`view_bottom_nav`, `BottomNav.select`). 앨범은 분할 탭 + 진행도 칸 10개, 엽서 액자 ±1.5°. 채팅 말풍선은 꼬리 4dp, 시각은 말풍선 옆. 내 정보는 숫자 3칸(모은 엽서·방문한 장소·보낸 엽서)과 설정 목록.
  - **시안 없는 화면**(회원가입·장소 상세·그룹 방/상세·엽서 상세): 하드코딩 색을 토큰으로 바꾸고, 레거시 `brand_*`를 뜻에 맞는 토큰(주된 행동=잉크 등)에 연결해 톤만 맞췄다. 배치는 그대로.
  - **자산:** 3D 나무 도장은 직접 만든 레이마칭 렌더(720×830 WebP, 17KB, `drawable-nodpi/splash_stamp.webp`). 자국·런처 아이콘은 잘난체 고딕 "줍줍" 윤곽을 벡터 경로로 바꿔 넣었다(폰트 파일 없이). 단색 테마 아이콘 포함, API 24–25용 webp도 같이 만들었다.
  - **targetSdk 37:** Android 15+는 화면이 시스템 바 아래까지 그려져서, 여백 처리가 없던 화면(회원가입·약관·엽서 보내기/상세)에 `fitsSystemWindows`를 넣었다. 채팅·로그인은 키보드 높이도 반영.
  - **제목 서체 (12/03):** `res/font/jalnan_gothic.ttf`(KS X 1001 한글 2,350자 + 영문·숫자 서브셋, 474KB)를 넣고 Display·Title1·로고에 연결했다. 서체 자체가 굵어 bold는 뺐다. 서브셋에 없는 글자는 시스템 글꼴로 대신 그려진다.

## Open questions
- [ ] 운영자 문의 이메일: 사용자 미정; 출시 전 입력 필요
- [x] 가입 연령: 만 14세 이상으로 제한
- [x] 탈퇴 시 그룹에서 제거, 방장 승계, 혼자 남은 그룹 삭제; 다른 회원의 공유 기록은 유지하고 발신자 표시 익명화 기준
- [ ] 현재 위치를 Firebase에 저장하지 않는다는 코드 상태는 확인됨; NAVER SDK 및 법정 위치정보 사업자 의무는 출시 전 검토 필요
- [ ] 엽서 전송 데이터 모델이 추가되면 탈퇴 시 발신자 익명화 로직도 함께 구현
- [x] 오류 적갈색 `#A33A32`가 강조 레드와 비슷함: 오류 표시는 색만이 아니라 아이콘·문구로 구분할지 결정 필요 → (2026-12-03) 우편 레드를 소인 장식으로만 줄여 겹치는 뜻이 없어짐. 오류는 항상 아이콘·문구를 같이 쓴다. 회원 탈퇴 링크는 오류색 대신 보조 글자색, 오류색은 탈퇴 확인 대화상자 안에서만.
- [ ] 다크 모드: 나중에 지원. 지금은 라이트 테마 고정 + `forceDarkAllowed=false`로 기기의 강제 다크 변환을 막는다.
- [ ] 본문 서체 IBM Plex Sans KR(OFL)·로고 서체 여기어때 잘난체 고딕을 `res/font`에 넣기 전에 잘난체 고딕 앱 임베딩 허용 범위를 확인한다. 확인 전까지 코드는 시스템 sans를 쓴다. → (2026-12-03) 잘난체 고딕 폰트 파일의 라이선스 문구(name ID 13): 개인·기업 모두 무료, 수정·재배포 허용. 로고·자국은 윤곽 벡터로 이미 넣었다. 제목(Display·Title1)에 쓰려면 `app/src/main/res/font/` 폴더가 필요하다(KS X 1001 한글 2,350자 서브셋 474KB 준비됨). IBM Plex Sans KR은 아직.
