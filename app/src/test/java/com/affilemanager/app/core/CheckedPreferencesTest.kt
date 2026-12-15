package com.affilemanager.app.core

import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class CheckedPreferencesTest {
    @Test fun failedCommitsAreNotReportedAsSavedAndUpdatesAreAtomic() {
        for (result in listOf(false, true)) {
            val calls = mutableListOf<String>()
            val editor = fake<SharedPreferences.Editor> { proxy, method ->
                calls += method
                when (method) {
                    "putString", "remove" -> proxy
                    "commit" -> result
                    else -> error("Unexpected call: $method")
                }
            }
            val prefs = fake<SharedPreferences> { _, method ->
                check(method == "edit")
                calls += method
                editor
            }
            assertEquals(result, prefs.commitChanges { putString("item", "test"); remove("old") })
            assertEquals(listOf("edit", "putString", "remove", "commit"), calls)
            calls.clear()
            assertThrows(IllegalStateException::class.java) {
                prefs.commitChanges { putString("item", "pending"); error("cancelled") }
            }
            assertEquals(listOf("edit", "putString"), calls)
        }
    }

    private inline fun <reified T> fake(crossinline handler: (Any, String) -> Any): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, _ ->
            handler(proxy, method.name)
        } as T
}
