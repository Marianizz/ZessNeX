"""Static contract checks for the native ZessNeX/Blynk integration.

These tests do not replace an Android Gradle build, Blynk cloud test, or a
physical ESP32/contactor commissioning test.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[3]
APP = ROOT / "mobile" / "ZessNeX" / "app" / "src" / "main"
JAVA = APP / "java" / "com" / "zess" / "nex"


class BlynkWidgetContractTests(unittest.TestCase):
    def test_widget_is_registered_for_launcher(self):
        manifest = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn("ZessNeXWidgetReceiver", manifest)
        self.assertIn('android:widgetCategory="home_screen"', (APP / "res" / "xml" / "zessnex_widget_info.xml").read_text(encoding="utf-8"))

    def test_no_cleartext_and_private_power_activity(self):
        manifest = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn('android:usesCleartextTraffic="false"', manifest)
        self.assertIn('android:name=".PowerActionActivity"', manifest)
        self.assertIn('android:exported="false"', manifest)

    def test_biometric_strong_gates_the_widget_action(self):
        activity = (JAVA / "PowerActionActivity.kt").read_text(encoding="utf-8")
        self.assertIn("BIOMETRIC_STRONG", activity)
        self.assertIn("executeProtectedToggle()", activity)

    def test_cloud_client_uses_only_blynk_https_endpoints(self):
        client = (JAVA / "BlynkApiClient.kt").read_text(encoding="utf-8")
        self.assertIn("https://", client)
        self.assertIn("/external/api/isHardwareConnected", client)
        self.assertIn("/external/api/get?token=", client)
        self.assertIn("/external/api/update?token=", client)
        self.assertIn("instanceFollowRedirects = false", client)

    def test_token_is_encrypted_with_android_keystore(self):
        security = (JAVA / "AppSecurity.kt").read_text(encoding="utf-8")
        self.assertIn("BlynkTokenVault", security)
        self.assertIn("AndroidKeyStore", security)
        self.assertIn("AES/GCM/NoPadding", security)

    def test_explicit_target_and_physical_confirmation(self):
        activity = (JAVA / "PowerActionActivity.kt").read_text(encoding="utf-8")
        client = (JAVA / "BlynkApiClient.kt").read_text(encoding="utf-8")
        self.assertIn("val target = !current", activity)
        self.assertIn("sendTarget(config, token, target)", activity)
        self.assertIn("snapshot.relayOutput != snapshot.contactorState", activity)
        self.assertIn("heartbeatFresh()", activity)

    def test_esp32_firmware_uses_tls_and_does_not_restore_old_command(self):
        firmware = (ROOT / "esp32" / "zessnex-blynk" / "zessnex-blynk.ino").read_text(encoding="utf-8")
        self.assertIn("BlynkSimpleEsp32_SSL.h", firmware)
        self.assertIn("Blynk.config(BLYNK_AUTH_TOKEN, BLYNK_SERVER, 443)", firmware)
        self.assertIn("BLYNK_WRITE(V0)", firmware)
        import re
        executable = re.sub(r"//[^\n]*|/\*.*?\*/", "", firmware, flags=re.S)
        self.assertNotRegex(executable, r"Blynk\.sync(?:All|Virtual)\s*\(")

    def test_example_secrets_are_placeholders_only(self):
        secrets = (ROOT / "esp32" / "zessnex-blynk" / "secrets.example.h").read_text(encoding="utf-8")
        import re
        self.assertRegex(secrets, r'#define BLYNK_AUTH_TOKEN "YOUR_DEVICE_AUTH_TOKEN"')
        self.assertNotRegex(secrets, r'#define BLYNK_AUTH_TOKEN "(?!YOUR_DEVICE_AUTH_TOKEN)[^\"]+"')

    def test_mobile_app_has_blynk_login_and_main_power_switch(self):
        activity = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        self.assertIn("Conectare la Blynk", activity)
        self.assertIn("Device Auth Token", activity)
        self.assertIn("POWER CONTROL", activity)
        self.assertIn("PowerActionActivity::class.java", activity)
        self.assertIn("BIOMETRIC", (JAVA / "PowerActionActivity.kt").read_text(encoding="utf-8"))

    def test_mobile_data_network_state_is_declared_and_reported(self):
        manifest = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
        activity = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        self.assertIn('android.permission.ACCESS_NETWORK_STATE', manifest)
        self.assertIn("TRANSPORT_CELLULAR", activity)
        self.assertIn("Conectat prin DATE MOBILE", activity)
        self.assertIn("HttpsURLConnection", (JAVA / "BlynkApiClient.kt").read_text(encoding="utf-8"))

    def test_app_and_widget_share_same_power_action_and_state_refresh(self):
        activity = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        widget = (JAVA / "widget" / "ZessNeXWidget.kt").read_text(encoding="utf-8")
        self.assertIn("PowerActionActivity::class.java", activity)
        self.assertIn("actionStartActivity<PowerActionActivity>()", widget)
        self.assertIn("ZessNeXWidgetState.update", activity)

    def test_application_brand_name_is_zess_nex(self):
        strings = (APP / "res" / "values" / "strings.xml").read_text(encoding="utf-8")
        self.assertIn('<string name="app_name">Zess NeX</string>', strings)

    def test_main_switch_is_disabled_without_confirmed_hardware_state(self):
        activity = (JAVA / "MainActivity.kt").read_text(encoding="utf-8")
        self.assertIn("powerSwitch.isEnabled = enabled && actual != null", activity)
        self.assertIn("snapshot.feedbackReady()", activity)
        self.assertIn("setSwitchVisual(actual, snapshot.feedbackReady())", activity)


if __name__ == "__main__":
    unittest.main(verbosity=2)
