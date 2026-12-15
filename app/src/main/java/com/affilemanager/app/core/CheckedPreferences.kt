package com.affilemanager.app.core

import android.content.SharedPreferences

/** Keep commit's Boolean result. The KTX edit(commit = true) helper discards it. */
internal inline fun SharedPreferences.commitChanges(
    update: SharedPreferences.Editor.() -> Unit,
): Boolean {
    val transaction = edit()
    transaction.update()
    return transaction.commit()
}
