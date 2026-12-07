package com.affilemanager.app.network

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.MainActivity
import com.affilemanager.app.operations.OperationStatus
import com.affilemanager.app.ui.AppSection
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.uiAuditDirectory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Uses the real application and two isolated, explicitly supplied loopback SFTP servers. */
class SftpBrowserTabsAndroidTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()

    @Test fun tabsKeepTheSameServerAndDifferentServersIndependent() {
        check(Build.MODEL.contains("sdk", ignoreCase = true)) { "Owned emulator only" }
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("afTabsFixture") == "1")
        val portA = requireNotNull(args.getString("afTabsPortA")).toInt().also { require(it in 1024..65535) }
        val portB = requireNotNull(args.getString("afTabsPortB")).toInt().also { require(it in 1024..65535 && it != portA) }
        val password = requireNotNull(args.getString("afTabsPassword"))
        val profiles = runBlocking {
            fun fixture(name: String, port: Int, key: String? = null) = NetworkProfile("", name, NetworkProtocol.SFTP,
                "127.0.0.1", port, "audit", "/", expectedHostKeySha256 = key, allowFirstUseTrust = key == null)
            listOf(fixture("01 Alpha", portA), fixture("02 Beta", portB),
                fixture("03 Wrong key", portB, "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))
                .map { app.graph.networkProfiles.save(it, password.toCharArray()).getOrThrow() }
        }
        val (alpha, beta, wrongKey) = profiles
        val gate = CompletableDeferred<Unit>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var vm: MainViewModel
                scenario.onActivity { activity ->
                    vm = ViewModelProvider(activity)[MainViewModel::class.java]
                    vm.setSection(AppSection.CONNECTIONS)
                }
                waitFor("Alpha profile") { vm.networkState.value.profiles.any { it.id == alpha.id } }
                compose.onNodeWithTag("network_profiles").performScrollToNode(hasTestTag("profile_connect_${alpha.id}"))
                compose.onNodeWithTag("profile_connect_${alpha.id}").performClick()
                ready(vm, alpha.id, "/", "shared")
                val first = requireNotNull(vm.networkState.value.browserTabId)
                open("/shared")
                ready(vm, alpha.id, "/shared", "same.txt")
                val originalHistory = vm.networkState.value.backHistory
                compose.onNodeWithTag("remote_entry_/shared/same.txt").performTouchInput { longClick() }
                waitFor("Alpha selection") { "/shared/same.txt" in vm.networkState.value.selectedPaths }

                compose.onNodeWithTag("sftp_new_tab").performClick()
                waitFor("second Alpha tab") { vm.networkState.value.sftpTabs.size == 2 }
                val second = requireNotNull(vm.networkState.value.browserTabId)
                assertNotEquals(first, second)
                ready(vm, alpha.id, "/shared", "deeper")
                assertTrue(vm.networkState.value.selectedPaths.isEmpty())
                assertTrue(vm.networkState.value.backHistory.isEmpty())
                open("/shared/deeper")
                ready(vm, alpha.id, "/shared/deeper", "alpha-inner.txt")
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                ready(vm, alpha.id, "/shared", "same.txt")
                assertEquals(listOf("/shared/deeper"), vm.networkState.value.forwardHistory)

                chooseServer(beta.id)
                ready(vm, beta.id, "/", "shared")
                val third = requireNotNull(vm.networkState.value.browserTabId)
                open("/shared")
                ready(vm, beta.id, "/shared", "beta-only.txt")
                compose.onNodeWithTag("remote_entry_/shared/alpha-only.txt").assertDoesNotExist()
                assertEquals(3, vm.networkState.value.sftpTabs.size)
                capture("tabs-two-servers")
                chooseServer(wrongKey.id)
                waitFor("rejected host key") { vm.networkState.value.connectionError != null && !vm.networkState.value.connecting }
                assertEquals(third, vm.networkState.value.browserTabId)
                assertEquals(3, vm.networkState.value.sftpTabs.size)
                compose.onNodeWithTag("sftp_tab_connection_error").assertExists()
                compose.onNodeWithTag("sftp_tab_picker_close").performClick()
                ready(vm, beta.id, "/shared", "beta-only.txt")

                activate(vm, first)
                ready(vm, alpha.id, "/shared", "alpha-only.txt")
                assertEquals(originalHistory, vm.networkState.value.backHistory)
                assertEquals(setOf("/shared/same.txt"), vm.networkState.value.selectedPaths)
                activate(vm, second)
                ready(vm, alpha.id, "/shared", "queue-delete.txt")
                assertEquals(listOf("/shared/deeper"), vm.networkState.value.forwardHistory)
                assertTrue(vm.networkState.value.selectedPaths.isEmpty())

                // Keep AF's operation worker busy until the other server's identical folder is active.
                val blocker = app.graph.operationManager.submit("Owned SFTP test queue gate") { gate.await() }.getOrThrow()
                compose.onNodeWithTag("remote_entry_/shared/queue-delete.txt").performTouchInput { longClick() }
                waitFor("owned delete selection") { "/shared/queue-delete.txt" in vm.networkState.value.selectedPaths }
                compose.onNode(hasContentDescription("Delete") and hasClickAction()).performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("confirm_delete").fetchSemanticsNodes().singleOrNull()?.config
                        ?.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) == false
                }
                compose.onNodeWithTag("confirm_delete").performClick()
                waitFor("queued remote delete") { vm.operations.value.any { it.id != blocker && it.status == OperationStatus.QUEUED } }
                val deleteId = vm.operations.value.single { it.id != blocker && it.status == OperationStatus.QUEUED }.id
                activate(vm, third)
                ready(vm, beta.id, "/shared", "queue-delete.txt")
                gate.complete(Unit)
                waitFor("remote delete completes") { vm.operations.value.any { it.id == deleteId && it.status == OperationStatus.SUCCEEDED } }
                assertEquals(third, vm.networkState.value.browserTabId)
                assertTrue(vm.networkState.value.entries.any { it.name == "queue-delete.txt" })
                activate(vm, second)
                ready(vm, alpha.id, "/shared", "alpha-only.txt")
                assertFalse(vm.networkState.value.entries.any { it.name == "queue-delete.txt" })

                closeActiveTab()
                waitFor("one Alpha tab closed") { vm.networkState.value.sftpTabs.size == 2 }
                activate(vm, first)
                ready(vm, alpha.id, "/shared", "same.txt")
                assertEquals(setOf("/shared/same.txt"), vm.networkState.value.selectedPaths)
                activate(vm, third)
                ready(vm, beta.id, "/shared", "beta-only.txt")
                closeActiveTab()
                ready(vm, alpha.id, "/shared", "alpha-only.txt")
                assertEquals(listOf(first), vm.networkState.value.sftpTabs.map { it.id })
                closeActiveTab()
                waitFor("all tabs closed") { vm.networkState.value.connectedProfile == null && vm.networkState.value.sftpTabs.isEmpty() }
                compose.onNodeWithTag("network_profiles").assertIsDisplayed()
            }
        } finally {
            gate.complete(Unit)
            runBlocking { profiles.forEach { app.graph.networkProfiles.remove(it.id).getOrThrow() } }
        }
    }

    private fun chooseServer(id: String) {
        compose.onNodeWithTag("sftp_tab_actions").performClick()
        compose.onNodeWithTag("sftp_tab_connect").performClick()
        compose.onNodeWithTag("sftp_tab_server_picker").performScrollToNode(hasTestTag("sftp_tab_server_$id"))
        compose.onNodeWithTag("sftp_tab_server_$id").performClick()
    }

    private fun closeActiveTab() {
        compose.onNodeWithTag("sftp_tab_actions").performClick()
        compose.onNodeWithTag("sftp_tab_close").performClick()
    }

    private fun activate(vm: MainViewModel, id: String) {
        val index = vm.networkState.value.sftpTabs.indexOfFirst { it.id == id }
        assertTrue("Tab to activate is missing", index >= 0)
        compose.onNodeWithTag("sftp_tab_list").performScrollToIndex(index)
        compose.onNodeWithTag("sftp_tab_$id").performClick()
        waitFor("selected tab after scrolling and touching") { vm.networkState.value.browserTabId == id }
    }

    private fun open(path: String) = compose.onNodeWithTag("remote_entry_$path").performClick()

    private fun ready(vm: MainViewModel, profile: String, path: String, entry: String) =
        waitFor("connected and listed $path ($entry)") {
            vm.networkState.value.let { !it.connecting && !it.loading && it.connectedProfile?.id == profile &&
                it.path == path && it.entries.any { row -> row.name == entry } }
        }

    private fun waitFor(label: String, condition: () -> Boolean) {
        try { compose.waitUntil(15_000, condition = condition) }
        catch (failure: Throwable) { throw AssertionError(label, failure) }
    }

    private fun capture(name: String) {
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(250, 4_000)
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try { File(uiAuditDirectory(app), "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
}
