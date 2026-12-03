package com.seol.roomguard

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** CI에서 화면을 PNG로 찍어 screenshots 브랜치에 올린다 (디자인 검수용, 앱에는 포함 안 됨) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
        )
        rule.mainClock.autoAdvance = false
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { RoomGuardTheme { content() } }
        rule.mainClock.advanceTimeBy(2500)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun demoVm() = RoomGuardViewModel(app).also { it.loadDemo() }

    @Test fun a_home_empty() { val vm = RoomGuardViewModel(app); shot("01_home_empty") { ScreenFrame(0) { HomeScreen(vm) {} } } }

    @Test fun b_home_result() { val vm = demoVm(); shot("02_home_result") { ScreenFrame(0) { HomeScreen(vm) {} } } }

    @Test fun c_wifi() { val vm = demoVm(); shot("03_wifi") { ScreenFrame(2) { WifiScreen(vm) } } }

    @Test fun d_network() { val vm = demoVm(); shot("04_network") { ScreenFrame(3) { NetworkScreen(vm) } } }

    @Test fun e_ble() { val vm = demoVm(); shot("05_ble") { ScreenFrame(4) { BleScreen(vm) } } }

    @Test fun f_checklist() { val vm = demoVm(); shot("06_checklist") { ScreenFrame(5) { ChecklistScreen(vm) } } }

    @Test fun g_history() { val vm = demoVm(); shot("07_history") { ScreenFrame(6) { HistoryScreen(vm) {} } } }

    @Test fun h_settings() { val vm = RoomGuardViewModel(app); shot("08_settings") { ScreenFrame(7) { SettingsScreen(vm) {} } } }

    @Test fun i_tracker() = shot("09_tracker") {
        ScreenFrame(2) {
            SignalTracker(
                "WI-FI TRACKER", "와이파이 위치 추적", "이 와이파이를 내보내는 기기 쪽으로 다가갈수록 숫자가 커지고 삐 소리가 빨라져요.",
                "MV2049381127", -52, android.os.SystemClock.elapsedRealtime(), 9000, "스캔 제한 켜짐 · 약 30초 간격", {},
            ) { ThrottleHint() }
        }
    }

    @Test fun j_lens_hud() = shot("10_lens_hud") {
        val frame = LensFrame(
            listOf(
                SpotView(1, 0.32f, 0.36f, 0.02f, SpotState.SUSPECT, true),
                SpotView(2, 0.70f, 0.58f, 0.015f, SpotState.CHECKING, false),
                SpotView(3, 0.55f, 0.80f, 0.02f, SpotState.LIGHT, false),
            ),
            0.75f, "플래시를 깜빡여 렌즈 반사를 확인하는 중…",
        )
        ScreenFrame(1) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                GlassSegmented(listOf("렌즈 반사", "적외선", "AI 분석"), 0, Modifier.fillMaxWidth()) {}
                Box(Modifier.fillMaxWidth().padding(top = 12.dp).weight(1f).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1A1E24))) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        drawHud(0.45f, RG.Cyan)
                        drawSpots(frame, 0.4f)
                    }
                }
                Box(Modifier.padding(bottom = 100.dp))
            }
        }
    }

    @Test fun k_ai_result() {
        val vm = RoomGuardViewModel(app)
        val bmp = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).also { b ->
            val c = ACanvas(b)
            val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1200f, 0xFF3A3F47.toInt(), 0xFF15181D.toInt(), Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, 900f, 1200f, p)
            c.drawRect(330f, 140f, 570f, 230f, Paint().apply { color = 0xFFE8E8E8.toInt() })
            c.drawRect(120f, 760f, 300f, 860f, Paint().apply { color = 0xFF2B2B2B.toInt() })
        }
        vm.showDemoAi(
            bmp,
            AiResult(
                "천장 화재감지기가 침대를 정면으로 향하고 있어 가장 먼저 확인해야 해요. 콘센트의 충전기도 살펴보세요.",
                listOf(
                    AiItem("천장 화재감지기", Level.DANGER, "침대를 정면으로 바라보는 위치예요. 플래시로 비춰 작은 렌즈 반사가 있는지 확인하세요.", floatArrayOf(0.11f, 0.36f, 0.2f, 0.64f)),
                    AiItem("콘센트 USB 충전기", Level.WARN, "안 쓰는데 꽂혀 있다면 의심해 보세요. 앞면의 작은 구멍을 확인하세요.", floatArrayOf(0.63f, 0.13f, 0.72f, 0.34f)),
                ),
            ),
        )
        shot("11_ai_result") { ScreenFrame(1) {
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp)) {
                GlassSegmented(listOf("렌즈 반사", "적외선", "AI 분석"), 2, Modifier.fillMaxWidth()) {}
                Box(Modifier.fillMaxWidth().padding(top = 12.dp).weight(1f).clip(RoundedCornerShape(28.dp))) {
                    AiOverlay(vm, 0, 0.4f, {}) {}
                }
                AiResultStrip(vm, 0) {}
            }
        } }
    }

    @Test fun l_guide() = shot("12_guide") { GuideScreen {} }

    @Test fun m_emf_levels() = shot("13_emf_levels") {
        ScreenFrame(5) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                for (lv in listOf(1, 3, 5)) {
                    GlassCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), glow = if (lv >= 4) EMF_COLORS[lv - 1] else null) {
                        androidx.compose.material3.Text("LEVEL $lv · ${EMF_NAMES[lv - 1]}", color = EMF_COLORS[lv - 1])
                        EmfFaces(lv)
                    }
                }
            }
        }
    }
}
