package com.jupjup.app

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.animation.PathInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

/**
 * 앱 첫 화면. 도장이 쾅 찍히고 자국이 남는 2.9초(테스트용, 원래 2.0초) 동안 로그인 상태를 확인하고
 * 자동 로그인이 되면 홈(MainActivity), 아니면 시작 화면(LoginActivity)으로 간다.
 * 움직임 값은 DESIGN.md "7. 움직임"과 캔버스 SplashA 시안을 따른다.
 */
class SplashActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var animator: ValueAnimator? = null
    private var destination: Class<*>? = null
    private var animationDone = false
    private var navigated = false

    private lateinit var root: View
    private lateinit var stamp: View
    private lateinit var shadow: View
    private lateinit var print: View
    private var density = 1f
    private var stampBaseY = 0f

    private val authTimeout = Runnable { onDestinationReady(LoginActivity::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        root = findViewById(R.id.splashRoot)
        stamp = findViewById(R.id.splashStamp)
        shadow = findViewById(R.id.splashShadow)
        print = findViewById(R.id.splashPrint)
        density = resources.displayMetrics.density
        stampBaseY = stamp.translationY

        // 찌그러짐(squash)은 고무면 중심(가로 50%, 세로 75.5%)을 기준으로
        stamp.pivotX = stamp.layoutParams.width * 0.5f
        stamp.pivotY = stamp.layoutParams.height * STAMP_FACE_Y_RATIO

        resolveDestination()
        handler.postDelayed(authTimeout, AUTH_TIMEOUT_MS)

        if (animationsDisabled()) {
            showFinalFrame()
            handler.postDelayed({ onAnimationDone() }, REDUCED_MOTION_HOLD_MS)
        } else {
            playStamp()
        }
    }

    override fun onDestroy() {
        animator?.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---------- 로그인 상태 ----------

    private fun resolveDestination() {
        val auth = FirebaseAuth.getInstance()
        // 카카오 로그인 도중 앱이 다시 시작된 경우: LoginActivity가 이어서 처리한다
        if (auth.pendingAuthResult != null) return onDestinationReady(LoginActivity::class.java)

        val user = auth.currentUser ?: return onDestinationReady(LoginActivity::class.java)
        val autoLogin = getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
            .getBoolean(LoginActivity.AUTO_LOGIN_KEY, false)
        // 자동 로그인을 끈 경우 로그아웃 처리는 LoginActivity가 한다
        if (!autoLogin) return onDestinationReady(LoginActivity::class.java)

        user.reload().addOnCompleteListener { task ->
            val allowed = task.isSuccessful && (
                user.isEmailVerified ||
                    user.providerData.any { it.providerId == KakaoAuthConfig.PROVIDER_ID }
                )
            // 실패하면 LoginActivity가 다시 확인하고 안내 문구를 띄운다
            onDestinationReady(if (allowed) MainActivity::class.java else LoginActivity::class.java)
        }
    }

    private fun onDestinationReady(target: Class<*>) {
        if (destination != null) return
        handler.removeCallbacks(authTimeout)
        destination = target
        maybeNavigate()
    }

    private fun onAnimationDone() {
        animationDone = true
        maybeNavigate()
    }

    private fun maybeNavigate() {
        val target = destination ?: return
        if (!animationDone || navigated || isFinishing) return
        navigated = true
        startActivity(Intent(this, target))
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    // ---------- 도장 애니메이션 ----------

    private fun animationsDisabled(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun showFinalFrame() {
        stamp.alpha = 0f
        shadow.alpha = 0f
        print.alpha = 1f
        print.scaleX = PRINT_SETTLED_SCALE
        print.scaleY = PRINT_SETTLED_SCALE
    }

    private fun playStamp() {
        // 도장 모션 뒤 대기 구간까지 한 시계로 돌린다(그동안 자국이 천천히 커진다)
        animator = ValueAnimator.ofFloat(0f, TOTAL_MS.toFloat()).apply {
            duration = TOTAL_MS
            interpolator = null // 시간은 그대로 흘리고, 구간별 가속은 Track이 맡는다
            addUpdateListener { render(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onAnimationDone()
                }
            })
            start()
        }
    }

    private fun render(t: Float) {
        val dp = density
        // 도장: 위에서 떨어짐 → 쾅(찌그러짐) → 잠깐 머묾 → 들려 나감
        stamp.translationY = stampBaseY + STAMP_Y.at(t) * dp
        stamp.scaleX = STAMP_SX.at(t)
        stamp.scaleY = STAMP_SY.at(t)
        stamp.alpha = STAMP_ALPHA.at(t)

        shadow.scaleX = SHADOW_SCALE.at(t)
        shadow.scaleY = SHADOW_SCALE.at(t)
        shadow.alpha = SHADOW_ALPHA.at(t)

        print.alpha = PRINT_ALPHA.at(t)
        print.scaleX = PRINT_SCALE.at(t)
        print.scaleY = PRINT_SCALE.at(t)

        // 쾅 직후 화면이 살짝 흔들림
        root.translationX = SHAKE_X.at(t) * dp
        root.translationY = SHAKE_Y.at(t) * dp
    }

    /** 키프레임 구간 보간. eases[i]는 i번째 → i+1번째 구간에 적용된다(CSS와 같은 규칙). */
    private class Track(
        private val times: FloatArray,
        private val values: FloatArray,
        private val eases: Array<TimeInterpolator>,
    ) {
        fun at(t: Float): Float {
            if (t <= times.first()) return values.first()
            if (t >= times.last()) return values.last()
            var i = 0
            while (t > times[i + 1]) i++
            val f = (t - times[i]) / (times[i + 1] - times[i])
            return values[i] + (values[i + 1] - values[i]) * eases[i].getInterpolation(f)
        }
    }

    private companion object {
        // 12/06: 도장 모션 전체를 1.4배 느리게(손잡이가 보이는 시간 0.88 → 1.24초).
        // 찍힌 채 멈추는 시간만 늘렸더니 자국이 보이는데 손잡이가 서 있어서 어색했다. 모션 속도로 조절한다
        const val MOTION_SCALE = 1.4f
        const val DURATION_MS = 1_540L // 1_100L × MOTION_SCALE
        // 모션 1.54초 뒤 자국을 보여 주는 시간. 합쳐서 스플래시 2.9초
        // TODO(테스트): 자국 확인하려고 늘려 둠. 확정되면 원래 길이(1.6초 = 500L)로 되돌릴 것
        const val HOLD_AFTER_MS = 1_400L
        const val TOTAL_MS = DURATION_MS + HOLD_AFTER_MS
        const val REDUCED_MOTION_HOLD_MS = 400L
        const val AUTH_TIMEOUT_MS = 4_000L
        const val PRINT_SETTLED_SCALE = 1.15f
        const val STAMP_FACE_Y_RATIO = 0.755f

        // CSS 기본 곡선
        val EASE: TimeInterpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        val EASE_IN: TimeInterpolator = PathInterpolator(0.42f, 0f, 1f, 1f)
        val EASE_OUT: TimeInterpolator = PathInterpolator(0f, 0f, 0.58f, 1f)
        val LINEAR = TimeInterpolator { it }

        fun track(times: FloatArray, values: FloatArray, vararg eases: TimeInterpolator) =
            Track(times, values, arrayOf(*eases))

        /** 시안 기준 시간(ms)에 MOTION_SCALE을 곱한다 */
        fun ms(vararg times: Float) = FloatArray(times.size) { times[it] * MOTION_SCALE }

        // 시간(ms): 시안 2.6초 반복 중 앞 1.1초. 15% = 390ms, 17% = 442ms …
        val STAMP_TIMES = ms(0f, 390f, 442f, 546f, 624f, 884f)
        val STAMP_Y = track(STAMP_TIMES, floatArrayOf(-340f, 0f, 0f, 0f, 0f, -380f), EASE_IN, EASE_OUT, EASE, EASE, EASE_IN)
        val STAMP_SX = track(STAMP_TIMES, floatArrayOf(1.15f, 1f, 1.03f, 1f, 1f, 1.1f), EASE_IN, EASE_OUT, EASE, EASE, EASE_IN)
        val STAMP_SY = track(STAMP_TIMES, floatArrayOf(1.15f, 1f, 0.93f, 1f, 1f, 1.1f), EASE_IN, EASE_OUT, EASE, EASE, EASE_IN)
        val STAMP_ALPHA = track(ms(0f, 130f, 624f, 884f), floatArrayOf(0f, 1f, 1f, 0f), EASE_IN, LINEAR, EASE_IN)

        val SHADOW_TIMES = ms(0f, 390f, 624f, 832f)
        val SHADOW_SCALE = track(SHADOW_TIMES, floatArrayOf(0.4f, 1f, 1f, 0.5f), EASE, EASE, EASE)
        val SHADOW_ALPHA = track(SHADOW_TIMES, floatArrayOf(0f, 0.55f, 0.55f, 0f), EASE, EASE, EASE)

        // 자국: 도장이 들리기 시작할 때(624ms) 나타나서 스플래시 끝까지 천천히 커지다가 멎는다.
        // 12/06: 원래는 572ms(도장이 아직 눌려 있을 때)부터 보였다
        val PRINT_TIMES = floatArrayOf(624f * MOTION_SCALE, 728f * MOTION_SCALE, TOTAL_MS.toFloat())
        val PRINT_ALPHA = track(PRINT_TIMES, floatArrayOf(0f, 1f, 1f), EASE, EASE)
        val PRINT_SCALE = track(PRINT_TIMES, floatArrayOf(0.98f, 1f, PRINT_SETTLED_SCALE), EASE, EASE_OUT)

        val SHAKE_TIMES = ms(390f, 429f, 468f, 507f, 546f)
        val SHAKE_X = track(SHAKE_TIMES, floatArrayOf(0f, 2f, -2f, 1f, 0f), EASE, EASE, EASE, EASE)
        val SHAKE_Y = track(SHAKE_TIMES, floatArrayOf(0f, 3f, -1f, 1f, 0f), EASE, EASE, EASE, EASE)
    }
}
