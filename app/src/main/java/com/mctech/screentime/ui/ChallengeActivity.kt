package com.mctech.screentime.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.mctech.screentime.R
import com.mctech.screentime.data.BlockReason
import com.mctech.screentime.data.db.EventType
import com.mctech.screentime.domain.ProtectionPass
import com.mctech.screentime.graph
import com.mctech.screentime.ui.challenge.ChallengeFlow
import com.mctech.screentime.ui.challenge.ChallengeStep
import com.mctech.screentime.ui.challenge.buildSteps
import com.mctech.screentime.ui.theme.ScreenTimeTheme
import kotlinx.coroutines.launch

/** Hosts overlay challenges */
class ChallengeActivity : AppCompatActivity() {

    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val g = graph
        val purpose = intent.getStringExtra(EXTRA_PURPOSE) ?: PURPOSE_PROTECTION
        val pkg = intent.getStringExtra(EXTRA_PKG)
        val reason = BlockReason.entries.getOrElse(intent.getIntExtra(EXTRA_REASON, 0)) { BlockReason.DAILY_TIME }
        val settings = g.settings.current

        setContent {
            ScreenTimeTheme(settings.theme) {
                val steps by produceState<List<ChallengeStep>?>(null) {
                    val hasBarcodes = g.guard.barcodeCount() > 0
                    value = if (purpose == PURPOSE_UNLOCK && pkg != null) {
                        val rule = g.rules.get(pkg)
                        val grants = g.guard.overrideState(pkg).grantsToday
                        if (extraUsedUp(grants)) {
                            noExtraLeft()
                            return@produceState
                        }
                        val mult = if (settings.extraTimeEnabled && settings.extraTimeEscalate) 1 + grants else 1
                        buildSteps(rule?.challenge ?: settings.protectionChallenge, mult, hasBarcodes)
                    } else buildSteps(settings.protectionChallenge, 1, hasBarcodes)
                }
                val title = if (purpose == PURPOSE_UNLOCK) {
                    stringResource(R.string.challenge_title_unlock, pkg?.let { g.appInfo.label(it) } ?: "")
                } else stringResource(R.string.challenge_title_protection)
                steps?.let { list ->
                    ChallengeFlow(
                        title = title,
                        steps = list,
                        onSolved = { onSolved(purpose, pkg, reason) },
                        onCancel = {
                            lifecycleScope.launch { g.guard.log(EventType.CHALLENGE_CANCELLED, pkg) }
                            finish()
                        },
                        onStepsWalked = { n -> lifecycleScope.launch { g.guard.log(EventType.STEPS, pkg, n.toLong()) } },
                    )
                }
            }
        }
    }

    private fun onSolved(purpose: String, pkg: String?, reason: BlockReason) {
        if (done) return
        done = true
        val g = graph
        lifecycleScope.launch {
            g.guard.log(EventType.CHALLENGE_SOLVED, pkg)
            if (purpose == PURPOSE_UNLOCK && pkg != null) {
                val s = g.settings.current
                // Enforce daily extra-time max
                if (s.extraTimeEnabled && extraUsedUp(g.guard.overrideState(pkg).grantsToday)) {
                    noExtraLeft()
                    return@launch
                }
                if (s.extraTimeEnabled) g.guard.grantExtra(pkg, reason, s.extraTimeMinutes) else g.guard.unlockToday(pkg)
                packageManager.getLaunchIntentForPackage(pkg)?.let {
                    runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            } else {
                ProtectionPass.grant()
                Toast.makeText(this@ChallengeActivity, getString(R.string.protection_pass_granted), Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }

    private fun extraUsedUp(grantsToday: Int): Boolean {
        val s = graph.settings.current
        return s.extraTimeEnabled && grantsToday >= s.extraTimeDailyMax
    }

    private fun noExtraLeft() {
        Toast.makeText(this, getString(R.string.block_extra_none), Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onStop() {
        super.onStop()
        // Leaving cancels the challenge
        if (!isChangingConfigurations && !done) finish()
    }

    companion object {
        private const val EXTRA_PURPOSE = "purpose"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_REASON = "reason"
        private const val PURPOSE_UNLOCK = "unlock"
        private const val PURPOSE_PROTECTION = "protection"

        fun unlockIntent(context: Context, pkg: String, reason: BlockReason) =
            Intent(context, ChallengeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EXTRA_PURPOSE, PURPOSE_UNLOCK)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_REASON, reason.ordinal)

        fun protectionIntent(context: Context) =
            Intent(context, ChallengeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EXTRA_PURPOSE, PURPOSE_PROTECTION)
    }
}
