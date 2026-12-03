package com.jupjup.app

import com.google.firebase.auth.OAuthProvider

/** Firebase Console에서 OIDC 제공자 ID를 oidc.kakao로 설정해야 합니다. */
object KakaoAuthConfig {
    const val PROVIDER_ID = "oidc.kakao"

    fun buildProvider(): OAuthProvider = OAuthProvider.newBuilder(PROVIDER_ID).apply {
        scopes = listOf("openid", "account_email", "profile_nickname")
    }.build()
}
