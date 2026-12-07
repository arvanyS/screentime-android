package com.mctech.screentime.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mctech.screentime.AppControl
import com.mctech.screentime.R
import com.mctech.screentime.graph
import com.mctech.screentime.ui.MainActivity

/** Opens the app from Quick Settings – the main entry point when the launcher icon is hidden. */
class QuickTileService : TileService() {

    override fun onTileAdded() {
        applicationContext.graph.state.tileAdded = true
    }

    override fun onTileRemoved() {
        val g = applicationContext.graph
        g.state.tileAdded = false
        // Never leave the user without a way into the app.
        if (g.settings.current.hideIcon) {
            g.settings.update { it.copy(hideIcon = false) }
            AppControl.setLauncherIconVisible(this, true)
        }
    }

    override fun onStartListening() {
        val g = applicationContext.graph
        g.state.tileAdded = true
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = getString(R.string.app_name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = getString(R.string.tile_subtitle, g.state.activeRuleCount)
            }
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { openApp() } else openApp()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
