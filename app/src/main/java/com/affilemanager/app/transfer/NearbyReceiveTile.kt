package com.affilemanager.app.transfer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat

enum class NearbyEntry { SEND, DISCOVER, RECEIVE }

internal object NearbyShortcuts {
    const val RECEIVE = "com.affilemanager.app.NearbyReceiveShortcut"
    const val DISCOVER = "com.affilemanager.app.NearbyDevicesShare"
    const val OPEN = "com.affilemanager.app.NearbyOpenShare"
    private const val RECEIVE_ACTION = "com.affilemanager.app.action.QUICK_RECEIVE"

    fun receive(context: Context): Intent = Intent(RECEIVE_ACTION)
        .setClassName(context, RECEIVE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun fromTile(context: Context, intent: Intent): Boolean =
        intent.component == android.content.ComponentName(context, RECEIVE) &&
            intent.action == RECEIVE_ACTION && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
}

class NearbyReceiveTile : TileService() {
    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { openReceive() } else openReceive()
    }

    private fun openReceive() {
        val receive = PendingIntentActivityWrapper(this, 0, NearbyShortcuts.receive(this),
            PendingIntent.FLAG_UPDATE_CURRENT, /* isMutable = */ false)
        TileServiceCompat.startActivityAndCollapse(this, receive)
    }
}
