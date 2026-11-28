package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

class CreditsActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val continueToLogin = Runnable {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_credits)
        handler.postDelayed(continueToLogin, CREDITS_DURATION_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacks(continueToLogin)
        super.onDestroy()
    }

    private companion object {
        const val CREDITS_DURATION_MS = 1_700L
    }
}
