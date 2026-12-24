package com.tvpanel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import com.tvpanel.adb.AdbClient
import com.tvpanel.remote.Control
import com.tvpanel.ui.AppsScreen
import com.tvpanel.ui.ConnectScreen
import com.tvpanel.ui.PackagesScreen
import com.tvpanel.ui.RemoteScreen
import com.tvpanel.ui.ToolsScreen
import java.util.concurrent.Executors

class MainActivity : Activity() {
    lateinit var adb: AdbClient
        private set
    lateinit var control: Control
        private set

    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var connectScreen: View
    private lateinit var remoteScreen: RemoteScreen
    private lateinit var packagesScreen: View
    private lateinit var toolsScreen: View
    private lateinit var appsScreen: AppsScreen
    private var onApkPicked: ((Uri) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adb = AdbClient(filesDir)
        control = Control(adb, getSharedPreferences("tvpanel", Context.MODE_PRIVATE))
        connectScreen = ConnectScreen(this)
        remoteScreen = RemoteScreen(this)
        control.remote.onStatus = { runOnUiThread { remoteScreen.refreshStatus() } }
        packagesScreen = PackagesScreen(this)
        toolsScreen = ToolsScreen(this)
        appsScreen = AppsScreen(this)

        val tabs = LinearLayout(this)
        listOf("Bağlantı" to ::showConnect, "Kumanda" to ::showRemote, "Uygulama" to ::showApps, "Paketler" to ::showPackages, "Araçlar" to ::showTools).forEach { (label, action) ->
            val tab = Button(this).apply { text = label; isAllCaps = false; textSize = 12f; setPadding(0, 0, 0, 0); setOnClickListener { action() } }
            tabs.addView(tab, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        val content = FrameLayout(this).apply {
            addView(connectScreen)
            addView(remoteScreen)
            addView(packagesScreen)
            addView(toolsScreen)
            addView(appsScreen)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(tabs)
            addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        showConnect()
        // Ekran yeniden kurulunca veya son uygulamalardan açılınca link tekrar gönderilmesin.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openSharedLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openSharedLink(intent)
    }

    /** Uygulamaya geri dönünce bağlantıyı tazele. */
    override fun onRestart() {
        super.onRestart()
        if (adb.ip.isNotEmpty()) runTask({ adb.reconnect() }, {}, { toast("TV'ye ulaşılamadı: $it") })
    }

    private fun openSharedLink(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val savedIp = getSharedPreferences("tvpanel", Context.MODE_PRIVATE).getString("lastIp", null)
        runTask({
            if (!control.isConnected) control.connect(savedIp ?: throw IllegalStateException("Önce bir TV'ye bağlanın."))
            control.openLink(text)
        }, { toast("TV'de açıldı.") }, { toast(it) })
    }

    fun showConnect() = show(connectScreen)

    fun showRemote() {
        remoteScreen.refreshFavorites()
        remoteScreen.refreshStatus()
        show(remoteScreen)
    }

    private fun showPackages() = show(packagesScreen)

    private fun showTools() = show(toolsScreen)

    private fun showApps() {
        show(appsScreen)
        appsScreen.open()
    }

    fun pickApk(onPicked: (Uri) -> Unit) {
        onApkPicked = onPicked
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "application/vnd.android.package-archive" }
        startActivityForResult(intent, REQUEST_APK)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_APK && resultCode == RESULT_OK && uri != null) onApkPicked?.invoke(uri)
    }

    /** Telefonun ses tuşları TV'nin sesini değiştirir. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val tvKey = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 24
            KeyEvent.KEYCODE_VOLUME_DOWN -> 25
            else -> null
        }
        if (tvKey == null || !control.isConnected) return super.onKeyDown(keyCode, event)
        // Basılı tutmadaki tekrarlar kuyrukta birikmesin.
        if (event.repeatCount == 0) {
            runTask({ control.key(tvKey) }, {}, { toast(it) })
            remoteScreen.refreshStatus()
        }
        return true
    }

    fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    /** Ağ işini arka planda çalıştırır, sonucu arayüz iş parçacığına döner. */
    fun <T> runTask(task: () -> T, onDone: (T) -> Unit, onError: (String) -> Unit) {
        worker.execute {
            try {
                val result = task()
                runOnUiThread { onDone(result) }
            } catch (e: Exception) {
                runOnUiThread { onError(e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    override fun onDestroy() {
        worker.execute {
            adb.disconnect()
            control.remote.close()
        }
        worker.shutdown()
        super.onDestroy()
    }

    private fun show(screen: View) {
        connectScreen.visibility = if (screen === connectScreen) View.VISIBLE else View.GONE
        remoteScreen.visibility = if (screen === remoteScreen) View.VISIBLE else View.GONE
        packagesScreen.visibility = if (screen === packagesScreen) View.VISIBLE else View.GONE
        toolsScreen.visibility = if (screen === toolsScreen) View.VISIBLE else View.GONE
        appsScreen.visibility = if (screen === appsScreen) View.VISIBLE else View.GONE
    }

    private companion object {
        const val REQUEST_APK = 1
    }
}
