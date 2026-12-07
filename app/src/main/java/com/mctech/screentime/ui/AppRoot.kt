package com.mctech.screentime.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mctech.screentime.R
import com.mctech.screentime.data.AppSettings
import com.mctech.screentime.data.ChallengeConfig
import com.mctech.screentime.domain.ProtectionPass
import com.mctech.screentime.graph
import com.mctech.screentime.ui.challenge.ChallengeFlow
import com.mctech.screentime.ui.challenge.buildSteps
import com.mctech.screentime.ui.home.AppPickerScreen
import com.mctech.screentime.ui.rule.RuleEditorScreen
import com.mctech.screentime.ui.settings.BarcodesScreen
import com.mctech.screentime.ui.settings.ProtectionChallengeScreen
import com.mctech.screentime.ui.setup.PermissionsScreen
import com.mctech.screentime.ui.stats.AppStatsScreen

class ChallengeRequest(
    val title: String?,
    val config: ChallengeConfig,
    val onSolved: () -> Unit,
    val onCancel: () -> Unit,
)

/**
 * Gatekeeper for changes that loosen restrictions. Loosening is never free:
 * - app rules ask for that app's own challenge ([challenge]),
 * - app-wide settings ask for the protection challenge ([run]) once any limit is active or strict
 *   mode is on; solving it opens a short [ProtectionPass].
 */
class GuardController(
    private val settings: () -> AppSettings,
    private val hasActiveRules: () -> Boolean,
    private val request: (ChallengeRequest) -> Unit,
) {
    fun run(loosens: Boolean, onCancel: () -> Unit = {}, action: () -> Unit) {
        val s = settings()
        if (!loosens || ProtectionPass.isActive() || (!s.strictMode && !hasActiveRules())) action()
        else request(ChallengeRequest(null, s.protectionChallenge, { ProtectionPass.grant(); action() }, onCancel))
    }

    fun challenge(title: String, config: ChallengeConfig, onSolved: () -> Unit, onCancel: () -> Unit) =
        request(ChallengeRequest(title, config, onSolved, onCancel))
}

val LocalGuard = staticCompositionLocalOf<GuardController> { error("no guard") }

object Routes {
    const val MAIN = "main"
    const val PICKER = "picker"
    const val RULE = "rule/{pkg}"
    const val APP_STATS = "appstats/{pkg}"
    const val BARCODES = "barcodes"
    const val PERMISSIONS = "permissions"
    const val PROTECTION_CHALLENGE = "protection_challenge"
    fun rule(pkg: String) = "rule/$pkg"
    fun appStats(pkg: String) = "appstats/$pkg"
}

@Composable
fun AppRoot(settings: AppSettings) {
    val ctx = LocalContext.current
    val g = ctx.graph
    var pending by remember { mutableStateOf<ChallengeRequest?>(null) }
    val guard = remember { GuardController({ g.settings.current }, { g.state.activeRuleCount > 0 }) { pending = it } }
    val barcodes by g.guard.barcodes.collectAsStateWithLifecycle(emptyList())

    CompositionLocalProvider(LocalGuard provides guard) {
        if (!settings.onboardingDone) {
            PermissionsScreen(onboarding = true, onBack = {})
        } else {
            val nav = rememberNavController()
            NavHost(
                nav, startDestination = Routes.MAIN,
                enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
            ) {
                composable(Routes.MAIN) { MainScaffold(nav) }
                composable(Routes.PICKER) { AppPickerScreen(nav) }
                composable(Routes.RULE, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) {
                    RuleEditorScreen(it.arguments?.getString("pkg").orEmpty(), nav)
                }
                composable(Routes.APP_STATS, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) {
                    AppStatsScreen(it.arguments?.getString("pkg").orEmpty(), nav)
                }
                composable(Routes.BARCODES) { BarcodesScreen(nav) }
                composable(Routes.PERMISSIONS) { PermissionsScreen(onboarding = false, onBack = { nav.popBackStack() }) }
                composable(Routes.PROTECTION_CHALLENGE) { ProtectionChallengeScreen(nav) }
            }
        }
    }

    pending?.let { req ->
        val cancel = { pending = null; req.onCancel() }
        Dialog(
            onDismissRequest = cancel,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ChallengeFlow(
                title = req.title ?: stringResource(R.string.challenge_title_protection),
                steps = remember(req) { buildSteps(req.config, 1, barcodes.isNotEmpty()) },
                onSolved = {
                    pending = null
                    req.onSolved()
                },
                onCancel = cancel,
            )
        }
    }
}
