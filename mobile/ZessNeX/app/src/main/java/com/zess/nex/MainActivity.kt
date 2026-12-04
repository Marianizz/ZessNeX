package com.zess.nex

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.zess.nex.widget.ZessNeXWidgetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Zess NeX: Blynk sign-in followed by a single protected power switch. */
class MainActivity : FragmentActivity() {
    private enum class Screen { LOGIN, CONTROL }

    private var screen = Screen.LOGIN
    private var refreshInFlight = false
    private var renderingSwitch = false
    private var latestSnapshot: BlynkApiClient.Snapshot? = null

    private lateinit var serverInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var loginStatus: TextView
    private lateinit var connectButton: Button

    private lateinit var networkView: TextView
    private lateinit var stateView: TextView
    private lateinit var detailView: TextView
    private lateinit var powerSwitch: Switch
    private lateinit var refreshButton: Button

    private val pageColor = Color.rgb(244, 237, 229)
    private val inkColor = Color.rgb(43, 34, 37)
    private val burgundy = Color.rgb(111, 49, 43)
    private val copper = Color.rgb(156, 72, 53)
    private val muted = Color.rgb(111, 99, 92)
    private val darkCard = Color.rgb(39, 32, 37)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = darkCard
        window.navigationBarColor = darkCard
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
        )

        if (BlynkTokenVault.read(this) != null) {
            buildControlUi()
        } else {
            buildLoginUi()
        }
    }

    override fun onResume() {
        super.onResume()
        updateNetworkLabel()
        // Refresh on first entry and again when returning from the biometric action activity.
        if (screen == Screen.CONTROL && BlynkTokenVault.read(this) != null) {
            refreshPowerState(showProgress = false)
        }
    }

    private fun buildLoginUi(message: String? = null) {
        screen = Screen.LOGIN
        val scroll = ScrollView(this).apply { setBackgroundColor(pageColor) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(34), dp(24), dp(30))
        }
        scroll.addView(root)

        val mark = TextView(this).apply {
            text = "N"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 231, 210))
            setTypeface(typeface, Typeface.BOLD)
            background = rounded(copper, 18)
        }
        root.addView(mark, LinearLayout.LayoutParams(dp(58), dp(58)))
        root.addView(space(18))
        root.addView(text("Zess NeX", 32f, burgundy, true))
        root.addView(text("Control sigur pentru alimentarea casei", 15f, muted))
        root.addView(space(28))
        root.addView(text("Conectare la Blynk", 21f, inkColor, true))
        root.addView(space(6))
        root.addView(text(
            "Introdu serverul regional și Device Auth Token al ESP32. După conectare, vei avea un singur switch pentru alimentarea casei.",
            14f,
            muted,
        ))
        root.addView(space(20))

        root.addView(label("Server Blynk"))
        serverInput = EditText(this).apply {
            hint = "https://fra1.blynk.cloud"
            setText(BlynkPrefs.load(this@MainActivity).baseUrl)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setTextColor(inkColor)
            setHintTextColor(Color.rgb(145, 130, 120))
            background = rounded(Color.WHITE, 12, Color.rgb(220, 207, 195))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(serverInput, matchWrap())
        root.addView(space(14))

        root.addView(label("Device Auth Token"))
        tokenInput = EditText(this).apply {
            hint = if (BlynkTokenVault.read(this@MainActivity) == null)
                "Tokenul dispozitivului din Blynk Console"
            else "Token salvat criptat · introdu altul doar pentru schimbare"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(inkColor)
            setHintTextColor(Color.rgb(145, 130, 120))
            background = rounded(Color.WHITE, 12, Color.rgb(220, 207, 195))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(tokenInput, matchWrap())
        root.addView(space(18))

        connectButton = button("Conectează-te") { connectToBlynk() }
        root.addView(connectButton, matchWrap())
        if (BlynkTokenVault.read(this) != null) {
            root.addView(space(8))
            root.addView(button("Șterge tokenul și deconectează") { clearConfiguration() }, matchWrap())
        }

        root.addView(space(16))
        networkView = text(networkDescription(), 13f, burgundy, true)
        root.addView(networkView)
        root.addView(space(12))
        loginStatus = text(
            message ?: "Tokenul este verificat cu Blynk Cloud și salvat criptat în Android Keystore.",
            14f,
            if (message == null) muted else burgundy,
            message != null,
        )
        loginStatus.setPadding(dp(14), dp(14), dp(14), dp(14))
        loginStatus.background = rounded(Color.rgb(232, 218, 204), 12)
        root.addView(loginStatus, matchWrap())

        root.addView(space(20))
        root.addView(text("Datastream-uri necesare în Blynk", 16f, burgundy, true))
        root.addView(text(
            "V0 = comandă ON/OFF · V1 = ieșire releu · V2 = feedback contactor · V3 = heartbeat Unix. Acestea sunt pinii standard folosiți de Zess NeX.",
            13f,
            muted,
        ))
        root.addView(space(12))
        root.addView(text(
            "Telefonul poate folosi Wi‑Fi sau date mobile. ESP32 rămâne conectat la Blynk prin internetul routerului casei; ambele comunică prin Blynk Cloud, fără port forwarding.",
            13f,
            muted,
        ))
        root.addView(space(12))
        root.addView(text(
            "Folosește Device Auth Token, nu parola contului Blynk. Nu trimite tokenul nimănui și nu îl publica.",
            12f,
            muted,
        ))

        setContentView(scroll)
        updateNetworkLabel()
    }

    private fun connectToBlynk() {
        val tokenEntered = tokenInput.text.toString().trim()
        val token = tokenEntered.ifBlank { BlynkTokenVault.read(this).orEmpty() }
        if (token.isBlank()) {
            show("Introdu Device Auth Token din Blynk Console.")
            return
        }

        val config = try {
            BlynkApiClient.validateConfig(BlynkPrefs.load(this).copy(baseUrl = serverInput.text.toString()))
        } catch (error: Exception) {
            show(error.message ?: "Serverul Blynk nu este valid.")
            return
        }

        connectButton.isEnabled = false
        loginStatus.text = "Se verifică legătura securizată cu Blynk Cloud…"
        loginStatus.setTextColor(burgundy)

        lifecycleScope.launch {
            try {
                // A successful API response authenticates the Device Auth Token. The ESP32
                // may be offline; in that case the home screen still opens in read-only state.
                val snapshot = withContext(Dispatchers.IO) {
                    BlynkApiClient.readSnapshot(config, token)
                }
                withContext(Dispatchers.IO) {
                    BlynkPrefs.save(this@MainActivity, config)
                    if (tokenEntered.isNotBlank()) BlynkTokenVault.save(this@MainActivity, tokenEntered)
                    else if (BlynkTokenVault.read(this@MainActivity) == null) {
                        BlynkTokenVault.save(this@MainActivity, token)
                    }
                }
                tokenInput.text.clear()
                latestSnapshot = snapshot
                buildControlUi()
                renderSnapshot(snapshot)
            } catch (error: Exception) {
                loginStatus.text = "Conectarea a eșuat: ${error.message ?: "eroare necunoscută"}"
                loginStatus.setTextColor(Color.rgb(160, 54, 45))
            } finally {
                if (::connectButton.isInitialized) connectButton.isEnabled = true
            }
        }
    }

    private fun buildControlUi() {
        screen = Screen.CONTROL
        val scroll = ScrollView(this).apply { setBackgroundColor(pageColor) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(26))
        }
        scroll.addView(root)

        root.addView(text("Zess NeX", 30f, burgundy, true))
        root.addView(text("Alimentare generală a locuinței", 15f, muted))
        root.addView(space(16))

        networkView = text(networkDescription(), 13f, burgundy, true)
        root.addView(networkView)
        root.addView(space(20))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = rounded(darkCard, 22)
        }
        card.addView(text("POWER CONTROL", 12f, Color.rgb(224, 168, 119), true))
        card.addView(space(14))
        stateView = text("Se verifică starea instalației…", 22f, Color.rgb(255, 238, 224), true)
        card.addView(stateView)
        card.addView(space(8))
        detailView = text(
            "Starea este citită din Blynk și confirmată de contactul auxiliar al contactorului.",
            13f,
            Color.rgb(210, 195, 183),
        )
        card.addView(detailView)
        card.addView(space(22))

        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val switchLabel = text("Alimentare casă", 17f, Color.rgb(255, 238, 224), true)
        switchRow.addView(switchLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        powerSwitch = Switch(this).apply {
            textOn = "ON"
            textOff = "OFF"
            isEnabled = false
            setOnCheckedChangeListener { _, _ ->
                if (!renderingSwitch) {
                    // Do not trust the visual toggle. PowerActionActivity re-reads the
                    // physical state, requests strong biometrics, then sends an explicit target.
                    setSwitchVisual(latestSnapshot?.actualState(), latestSnapshot?.feedbackReady() == true)
                    if (latestSnapshot?.feedbackReady() == true) {
                        startActivity(Intent(this@MainActivity, PowerActionActivity::class.java))
                    } else {
                        show("Starea nu este confirmată. Comutarea este blocată.")
                    }
                }
            }
        }
        powerSwitch.thumbTintList = android.content.res.ColorStateList.valueOf(Color.rgb(255, 235, 215))
        powerSwitch.trackTintList = android.content.res.ColorStateList.valueOf(Color.rgb(178, 101, 75))
        switchRow.addView(powerSwitch)
        card.addView(switchRow)
        root.addView(card, matchWrap())
        root.addView(space(16))

        refreshButton = button("Reîmprospătează starea") { refreshPowerState(showProgress = true) }
        root.addView(refreshButton, matchWrap())
        root.addView(space(8))
        root.addView(button("Schimbă conexiunea Blynk") { buildLoginUi() }, matchWrap())
        root.addView(space(8))
        root.addView(button("Deconectare") { clearConfiguration() }, matchWrap())
        root.addView(space(18))
        root.addView(text(
            "Fiecare comandă cere amprentă sau biometrie puternică. Dacă ESP32 este offline, heartbeat-ul este expirat ori feedback-ul releului nu corespunde contactorului, switch-ul rămâne blocat.",
            13f,
            muted,
        ))
        root.addView(space(10))
        root.addView(text(
            "Widgetul Samsung și switch-ul din aplicație folosesc aceeași comandă securizată și aceeași stare confirmată.",
            13f,
            muted,
        ))

        setContentView(scroll)
        updateNetworkLabel()
    }

    private fun refreshPowerState(showProgress: Boolean) {
        if (refreshInFlight || screen != Screen.CONTROL) return
        val token = BlynkTokenVault.read(this)
        if (token.isNullOrBlank()) {
            buildLoginUi("Sesiunea Blynk lipsește. Conectează-te din nou.")
            return
        }
        refreshInFlight = true
        if (showProgress && ::stateView.isInitialized) stateView.text = "Se actualizează starea…"
        if (::refreshButton.isInitialized) refreshButton.isEnabled = false
        val config = BlynkPrefs.load(this)

        lifecycleScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) { BlynkApiClient.readSnapshot(config, token) }
                latestSnapshot = snapshot
                renderSnapshot(snapshot)
            } catch (error: Exception) {
                latestSnapshot = null
                renderUnknown(error.message ?: "Nu s-a putut citi starea din Blynk.")
            } finally {
                refreshInFlight = false
                if (::refreshButton.isInitialized) refreshButton.isEnabled = true
            }
        }
    }

    private fun renderSnapshot(snapshot: BlynkApiClient.Snapshot) {
        latestSnapshot = snapshot
        val actual = snapshot.actualState()
        stateView.text = snapshotDescription(snapshot)
        detailView.text = when {
            !snapshot.online -> "ESP32 nu este conectat la Blynk Cloud. Comanda este dezactivată."
            !snapshot.heartbeatFresh() -> "Heartbeat lipsă sau expirat. Verifică internetul și firmware-ul ESP32."
            snapshot.relayOutput == null || snapshot.contactorState == null -> "Lipsește feedback-ul fizic al contactorului."
            snapshot.relayOutput != snapshot.contactorState -> "Feedback-ul releului și contactorului nu corespunde. Comutarea este blocată."
            else -> "Stare fizică verificată prin feedback-ul contactorului."
        }
        setSwitchVisual(actual, snapshot.feedbackReady())
        lifecycleScope.launch {
            ZessNeXWidgetState.update(
                context = this@MainActivity,
                label = "Alimentare casă",
                actualState = actual,
                online = snapshot.online,
                feedbackReady = snapshot.feedbackReady(),
                status = snapshotDescription(snapshot),
            )
        }
    }

    private fun renderUnknown(message: String) {
        stateView.text = "STARE NECUNOSCUTĂ"
        detailView.text = message
        setSwitchVisual(null, false)
        lifecycleScope.launch {
            ZessNeXWidgetState.update(
                context = this@MainActivity,
                label = "Alimentare casă",
                actualState = null,
                online = false,
                feedbackReady = false,
                status = message,
            )
        }
    }

    private fun setSwitchVisual(actual: Boolean?, enabled: Boolean) {
        if (!::powerSwitch.isInitialized) return
        renderingSwitch = true
        powerSwitch.isChecked = actual == true
        powerSwitch.isEnabled = enabled && actual != null
        renderingSwitch = false
    }

    private fun snapshotDescription(snapshot: BlynkApiClient.Snapshot): String = when {
        !snapshot.online -> "ESP32 OFFLINE"
        !snapshot.heartbeatFresh() -> "STARE NECONFIRMATĂ"
        snapshot.relayOutput == null || snapshot.contactorState == null -> "STARE NECUNOSCUTĂ"
        snapshot.relayOutput != snapshot.contactorState -> "EROARE FEEDBACK"
        snapshot.contactorState == true -> "ALIMENTARE PORNITĂ"
        else -> "ALIMENTARE OPRITĂ"
    }

    private fun networkDescription(): String {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return "Internet: indisponibil"
        val capabilities = manager.getNetworkCapabilities(network)
            ?: return "Internet: indisponibil"
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        ) return "Internet: fără acces validat"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Conectat prin DATE MOBILE"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Conectat prin Wi‑Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Conectat prin Ethernet"
            else -> "Conectat la internet"
        }
    }

    private fun updateNetworkLabel() {
        if (::networkView.isInitialized) networkView.text = networkDescription()
    }

    private fun clearConfiguration() {
        BlynkTokenVault.clear(this)
        BlynkPrefs.clear(this)
        latestSnapshot = null
        lifecycleScope.launch {
            ZessNeXWidgetState.update(
                this@MainActivity,
                "Alimentare casă",
                null,
                false,
                false,
                "DECONECTAT",
            )
        }
        buildLoginUi("Ai fost deconectat. Tokenul Blynk a fost șters din telefon.")
    }

    private fun label(value: String): TextView = text(value, 14f, muted, true).apply {
        setPadding(0, 0, 0, dp(7))
    }

    private fun button(value: String, action: () -> Unit): Button = Button(this).apply {
        text = value
        textSize = 14f
        setTextColor(Color.WHITE)
        background = rounded(copper, 14)
        setPadding(dp(14), dp(9), dp(14), dp(9))
        setOnClickListener { action() }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun show(value: String) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show()
    }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }

    private fun space(height: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
