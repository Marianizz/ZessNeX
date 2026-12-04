package com.zess.nex

import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.zess.nex.widget.ZessNeXWidgetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** Widget requests always require strong biometric auth and fresh physical feedback from ESP32. */
class PowerActionActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
        )
        if (!actionRunning.compareAndSet(false, true)) {
            finish()
            return
        }

        val canAuth = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            fail("Activează amprenta sau biometria puternică pentru a folosi widgetul Zess NeX.")
            return
        }

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    executeProtectedToggle()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    finishAction("Comandă anulată.")
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // The system prompt permits another attempt. No cloud request is made here.
                }
            },
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirmă Zess NeX")
            .setSubtitle("Autentifică-te pentru comutarea alimentării locuinței")
            .setDescription("Comanda este trimisă numai dacă ESP32 și contactorul raportează o stare validă.")
            .setNegativeButtonText("Anulează")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun executeProtectedToggle() {
        lifecycleScope.launch {
            try {
                val config = BlynkPrefs.load(this@PowerActionActivity)
                val token = BlynkTokenVault.read(this@PowerActionActivity)
                    ?: error("Tokenul Blynk lipsește. Deschide ZessNeX pentru configurare.")
                BlynkApiClient.validateConfig(config)

                val outcome = withContext(Dispatchers.IO) {
                    val before = BlynkApiClient.readSnapshot(config, token)
                    ensureSafeSnapshot(before)
                    val current = before.contactorState
                        ?: error("Starea contactorului nu este disponibilă.")
                    val target = !current

                    // This is an explicit target state, not a stale widget-side toggle.
                    BlynkApiClient.sendTarget(config, token, target)

                    var latest = before
                    repeat(15) {
                        delay(1_000)
                        latest = BlynkApiClient.readSnapshot(config, token)
                        if (!latest.online) error("ESP32 a ieșit offline în timpul comenzii.")
                        if (latest.heartbeatFresh() && latest.relayOutput == target && latest.contactorState == target) {
                            return@withContext ActionOutcome(
                                latest,
                                if (target) "Alimentarea este PORNITĂ · confirmată de contactor." else "Alimentarea este OPRITĂ · confirmată de contactor.",
                                true,
                            )
                        }
                    }
                    ActionOutcome(
                        latest,
                        "Comanda a fost trimisă, dar contactorul nu a confirmat noua stare în 15 secunde. Verifică instalația local.",
                        false,
                    )
                }

                updateWidget(outcome.snapshot, if (outcome.confirmed) null else outcome.message)
                finishAction(outcome.message)
            } catch (error: Exception) {
                val message = error.message ?: "Eroare necunoscută."
                runCatching { updateWidget(null, message) }
                finishAction(message)
            }
        }
    }

    private fun ensureSafeSnapshot(snapshot: BlynkApiClient.Snapshot) {
        if (!snapshot.online) {
            error("ESP32 este offline în Blynk. Nu s-a trimis nicio comandă.")
        }
        if (!snapshot.heartbeatFresh()) {
            error("Heartbeat-ul ESP32 lipsește sau este mai vechi de 30 de secunde. Comutarea este blocată.")
        }
        if (snapshot.relayOutput == null || snapshot.contactorState == null) {
            error("Lipsește feedback-ul releului sau al contactorului. Comutarea este blocată.")
        }
        if (snapshot.relayOutput != snapshot.contactorState) {
            error("DEFECT DE FEEDBACK: ieșirea ESP32 și contactorul nu indică aceeași stare. Comutarea este blocată.")
        }
    }

    private suspend fun updateWidget(snapshot: BlynkApiClient.Snapshot?, error: String? = null) {
        val ready = snapshot?.feedbackReady() ?: false
        val actual = snapshot?.actualState()
        val online = snapshot?.online ?: false
        val status = error ?: when {
            snapshot == null -> "STARE NECUNOSCUTĂ"
            !online -> "ESP32 OFFLINE"
            !snapshot.heartbeatFresh() -> "HEARTBEAT EXPIRAT"
            snapshot.relayOutput == null || snapshot.contactorState == null -> "FEEDBACK NECUNOSCUT"
            snapshot.relayOutput != snapshot.contactorState -> "DEFECT FEEDBACK"
            actual == true -> "PORNIT · confirmat"
            actual == false -> "OPRIT · confirmat"
            else -> "STARE NECUNOSCUTĂ"
        }
        ZessNeXWidgetState.update(
            context = this,
            label = "Alimentare casă",
            actualState = actual,
            online = online,
            feedbackReady = ready && error == null,
            status = status,
        )
    }

    private fun fail(message: String) = finishAction(message)

    private fun finishAction(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        actionRunning.set(false)
        finish()
    }

    override fun onDestroy() {
        actionRunning.set(false)
        super.onDestroy()
    }

    private data class ActionOutcome(
        val snapshot: BlynkApiClient.Snapshot,
        val message: String,
        val confirmed: Boolean,
    )

    companion object {
        private val actionRunning = AtomicBoolean(false)
    }
}
