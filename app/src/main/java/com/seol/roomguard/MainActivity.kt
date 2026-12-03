@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.text.ExperimentalTextApi::class)

package com.seol.roomguard

/*
 * 룸가드(RoomGuard) — 숙소(호텔·모텔·에어비앤비) 몰카·와이파이·추적기 점검 앱
 *
 * 탭 구성
 *  0. 홈     : 안전 점수 링 + 원탭 전체 자동 점검 + 벤토 대시보드
 *  1. 렌즈   : 후면 카메라 + 플래시 깜빡임으로 렌즈 역반사(retro-reflection) 자동 탐지 / 전면 카메라 적외선 LED 탐지
 *  2. 와이파이: 연결된 와이파이 보안 수준, 이블 트윈(가짜 AP), DNS·HTTP·HTTPS 변조, 주변 카메라 핫스팟 탐지
 *  3. 기기   : 같은 와이파이에 붙은 IP 카메라 탐지 (포트 스캔 + RTSP/HTTP 지문 + ONVIF·UPnP·mDNS 탐색)
 *  4. 블루투스: AirTag·SmartTag·Tile 등 추적기와 카메라 이름 BLE 기기 탐지
 *  5. 점검   : 육안 체크리스트 + 자기장 + 초음파 스윕(실험)
 *  6. 기록   : 점검 리포트 저장·공유
 *
 * 참고한 오픈소스 (Apache-2.0)
 *  - maluta/privacy-scanner : 카메라 포트·HTTP/RTSP 시그니처·카메라 제조사 OUI 목록
 *  - seemoo-lab/AirGuard    : BLE 추적기 판별 규칙(애플 Find My 상태 바이트, 삼성/Tile/Chipolo/Pebblebee/구글 UUID)
 *  - frizensami/lapd        : 렌즈 반사점 단일 프레임 필터(작은 크기·원형도·정사각 bbox) 아이디어
 */

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult as BleScanResult
import android.bluetooth.le.ScanSettings
import android.bluetooth.le.ScanFilter
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.BackHandler
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.log10
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Size
import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Job
import java.io.IOException
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlin.math.pow
import androidx.activity.SystemBarStyle
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ═════════════════════════════════════════════════════════════════════════════
// Activity
// ═════════════════════════════════════════════════════════════════════════════

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 앱은 항상 어두운 화면 → 폰이 라이트 모드여도 상태바·내비바 아이콘은 밝게
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { RoomGuardTheme { App() } }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 공통 모델 · 유틸
// ═════════════════════════════════════════════════════════════════════════════

enum class Level { OK, INFO, WARN, DANGER }

data class Finding(val level: Level, val title: String, val detail: String = "")

fun Level.color(): Color = when (this) {
    Level.OK -> Color(0xFF3DFFB0)
    Level.INFO -> Color(0xFF7AA2FF)
    Level.WARN -> Color(0xFFFFC24D)
    Level.DANGER -> Color(0xFFFF4D6D)
}

fun Level.label(): String = when (this) {
    Level.OK -> "안전"
    Level.INFO -> "참고"
    Level.WARN -> "주의"
    Level.DANGER -> "위험"
}

fun Context.hasPerm(p: String): Boolean =
    ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

fun requiredPermissions(): Array<String> {
    val p = mutableListOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    if (Build.VERSION.SDK_INT >= 31) {
        p += Manifest.permission.BLUETOOTH_SCAN
        p += Manifest.permission.BLUETOOTH_CONNECT
    }
    if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.NEARBY_WIFI_DEVICES
    return p.toTypedArray()
}

/** VPN이 아닌 실제 와이파이 네트워크를 찾는다. */
@Suppress("DEPRECATION")
fun findWifiNetwork(cm: ConnectivityManager): Network? {
    fun isWifi(n: Network): Boolean {
        val c = cm.getNetworkCapabilities(n) ?: return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
    cm.activeNetwork?.let { if (isWifi(it)) return it }
    return cm.allNetworks.firstOrNull { isWifi(it) }
}

fun ipToInt(a: Inet4Address): Int = a.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
fun intToIp(v: Int) = "${v ushr 24 and 0xFF}.${v ushr 16 and 0xFF}.${v ushr 8 and 0xFF}.${v and 0xFF}"

/** MAC 앞 6자리(OUI). 로컬 관리(랜덤) 주소면 제조사를 알 수 없으므로 null. */
fun ouiOf(mac: String?): String? {
    val h = mac?.replace(":", "")?.replace("-", "")?.uppercase() ?: return null
    if (h.length < 6) return null
    val first = h.substring(0, 2).toIntOrNull(16) ?: return null
    if (first and 0x02 != 0) return null
    return h.substring(0, 6)
}

fun readUpTo(ins: InputStream, max: Int, stopAtHeaderEnd: Boolean = false): ByteArray {
    val out = ByteArrayOutputStream()
    val b = ByteArray(2048)
    try {
        while (out.size() < max) {
            val n = ins.read(b)
            if (n <= 0) break
            out.write(b, 0, n)
            if (stopAtHeaderEnd && String(out.toByteArray(), Charsets.ISO_8859_1).contains("\r\n\r\n")) break
        }
    } catch (_: Exception) {
    }
    return out.toByteArray()
}

@Suppress("DEPRECATION")
fun vibrate(ctx: Context) {
    try {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            ctx.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        v.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) {
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 시그니처 데이터 (privacy-scanner, AirGuard 참고)
// ═════════════════════════════════════════════════════════════════════════════

object Signatures {
    private fun oui(vendor: String, list: String): Map<String, String> =
        list.trim().split(Regex("\\s+")).associateWith { vendor }

    /** 카메라 전문 제조사 OUI — 이 제조사 AP/기기면 거의 확실히 카메라·녹화기 */
    val CAMERA_OUI: Map<String, String> =
        oui(
            "Hikvision", """
            00BC99 040312 04EECD 083BC1 085411 08A189 08CC81 0C75D2 1012FB 1868CB 188025 240F9B
            2428FD 2432AE 244845 2857BE 2CA59C 340962 3C1BF8 40ACBF 4419B6 4447CC 44A642 48785B
            4C1F86 4C62DF 4CBD8F 4CF5DC 50E538 548C81 54C415 5803FB 5850ED 5C345B 64DB8B 686DBC
            743FC2 80489F 807C62 80BEAF 80F5AE 849459 849A40 88DE39 8C22D2 8CE748 94E1AC 988B0A
            989DE5 98DF82 98F112 A0FF0C A41437 A42902 A44BD9 A4A459 A4D5C2 ACCB51 ACB92F B4A382
            BC2978 BC5E33 BC9B5E BCAD28 BCBAC2 C0517E C056E3 C06DED C42F90 C8A702 D4E853 DC07F8
            DCD26A E0BAAD E0CA3C E0DF13 E4D58B E8A0ED ECA971 ECC89C F84DFC FC9FFD 24B105
            """
        ) + oui("EZVIZ", "0CA64C 20BBBC 34C6DD 54D60D 588FCF 64244D 64F2FB 78A6A0 78C1AE 94EC13 AC1C26 EC97E0 F47018") +
            oui(
                "Dahua", """
            08EDED 14A78B 24526A 30DDAA 38AF29 3CE36B 3CEF8C 407AA4 4C11BF 4C99E8 5CF51A 64FD29
            6C1C71 74C929 8CE9B4 9002A9 98F9CC 9C1463 A0BD1D A8CA87 B44C3B BC325F C0395A C4AAC4
            D4430E E02EFE E0508B E4246C F4B1C2 F8CE07 FC5F49 FCB69D
            """
            ) + oui("Amcrest", "00651E 9C8ECD A06032") +
            oui("Uniview", "48EA63 6CF17E 88263F C47905") +
            oui("Axis", "00408C ACCC8E B8A44F E82725") +
            oui("Reolink", "EC71DB") +
            oui("Wyze", "2CAA8E 7C78B2 80482C D03F27 F0C88B") +
            oui("Blink", "3CA070 70AD43 74AB93 F074C1") +
            oui("Arlo", "486264 A41162 FC9C98") +
            oui("Foscam", "C0562D C8D719 008E10 E0B9E5 001EF2") +
            oui("Yi/샤오미 카메라", "78025E 7811DC 34CE00 04CF8C 28D127 58A60B 641327") +
            oui("Eufy", "98F1B1 78C57D 8CEEA7")

    /** 카메라에도 많이 쓰이지만 다른 IoT에도 쓰이는 칩 제조사 (단독으론 약한 신호) */
    val IOT_OUI: Map<String, String> = oui(
        "Espressif(ESP32)", """
        240AC4 2462AB 30AEA4 3C71BF 4C11AE 5CCF7F 600194 807D3A 84CCA8 84F3EB A020A6 A4CF12
        ACD074 B4E62D BCDDC2 C44F33 CC50E3 D8A01D DC4F22 EC94CB ECFABC 840D8E 3C6105 7C9EBD
        94B97E C82B96 E868E7 083AF2 34865D 10521C 48E729 98CDAC 3CE90E 8CAAB5 9C9C1F E09806
        A848FA 2CF432 24A160 18FE34 68C63A
        """
    )

    /** 소형 몰카·IP카메라 앱이 쓰는 와이파이 핫스팟 이름 패턴 */
    val CAM_SSID_STRONG = listOf(
        Regex("^MV\\d{6,}", RegexOption.IGNORE_CASE),          // V380 계열
        Regex("^GW_AP_", RegexOption.IGNORE_CASE),              // Yoosee
        Regex("(HD)?WIFI[-_ ]?CAM", RegexOption.IGNORE_CASE),
        Regex("IP[-_ ]?CAM", RegexOption.IGNORE_CASE),
        Regex("^IPC[-_\\d]", RegexOption.IGNORE_CASE),
        Regex("MINI[-_ ]?(CAM|DV)", RegexOption.IGNORE_CASE),
        Regex("SPY|HIDDEN", RegexOption.IGNORE_CASE),
        Regex("^(YCC365|CARECAM|LOOKCAM|ICSEE|XMJP|JOOAN|HICAM|BVCAM|ECAM|PIX[-_]?LINK|CLOUDCAM|CAMHI|DVR|NVR)", RegexOption.IGNORE_CASE),
        Regex("CAMERA|[-_]CAM\\b|^CAM[-_\\d]", RegexOption.IGNORE_CASE),
    )

    /** IoT 기기 초기 설정용 이름 (카메라일 수도, 플러그일 수도) */
    val CAM_SSID_WEAK = listOf(
        Regex("^(SmartLife|Tuya|ESP_|ESP32|ESP-|A9[-_]|LK-|XM[-_]|HAP-|Tapo_Cam|Tapo_)", RegexOption.IGNORE_CASE),
    )

    val CAMERA_PORTS = intArrayOf(
        554, 8554, 80, 443, 8080, 8443, 8000, 8200, 37777, 34567, 34599,
        9000, 1935, 5000, 6667, 8899, 7070, 9527, 49152,
    )

    val HTTP_HIGH = listOf(
        "ipcam", "ip camera", "ipcamera", "netcam", "network camera", "webcam", "web camera",
        "camera", "dvr", "nvr", "surveillance", "cctv", "hikvision", "dahua", "amcrest", "reolink",
        "foscam", "wyze", "onvif", "rtsp://", "live view", "liveview", "netsurveillance", "xmeye",
        "dnvrs-webs", "app-webs", "hikvision-webs", "dvrdvs-webs", "uc-httpd", "jaws/", "isapi",
        "cam/realmonitor", "streaming/channels", "webcamxp", "yawcam", "blue iris", "zoneminder",
        "motioneye", "ivms-", "sadp", "smart viewer", "dvr components",
    )

    val HTTP_MED = listOf(
        "stream", "video", "mjpeg", "h.264", "h.265", "snapshot", "motion detect", "playback",
        "ptz", "night vision", "goahead", "boa/", "thttpd", "mini_httpd", "web service",
    )

    val SSDP_CAM = listOf(
        "camera", "ipcam", "ip camera", "webcam", "surveillance", "dvr", "nvr", "networkcamera",
        "digitalsecuritycamera", "securitycamera", "hikvision", "dahua", "onvif",
    )

    val MDNS_CAM_HOST = Regex(
        "(wyze-?cam|ipcam-|camera-|dcs-\\d|hikvision|dahua|reolink|amcrest|yi-home|tapo[-_]c\\d|eufy-?cam|blink)",
        RegexOption.IGNORE_CASE,
    )

    val BLE_CAM_NAME = Regex("(cam|ipc|spy|hidden|dvr|nvr|mini[-_ ]?dv|wifi[-_ ]?cam)", RegexOption.IGNORE_CASE)

    // AirGuard 기준 추적기 UUID
    val UUID_SAMSUNG_TAG: ParcelUuid = ParcelUuid.fromString("0000FD5A-0000-1000-8000-00805F9B34FB")
    val UUID_SAMSUNG_FMM: ParcelUuid = ParcelUuid.fromString("0000FD69-0000-1000-8000-00805F9B34FB")
    val UUID_TILE: ParcelUuid = ParcelUuid.fromString("0000FEED-0000-1000-8000-00805F9B34FB")
    val UUID_TILE2: ParcelUuid = ParcelUuid.fromString("0000FEEC-0000-1000-8000-00805F9B34FB")
    val UUID_CHIPOLO: ParcelUuid = ParcelUuid.fromString("0000FE33-0000-1000-8000-00805F9B34FB")
    val UUID_PEBBLEBEE: ParcelUuid = ParcelUuid.fromString("0000FA25-0000-1000-8000-00805F9B34FB")
    val UUID_GOOGLE_FMDN: ParcelUuid = ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB")
}

// ═════════════════════════════════════════════════════════════════════════════
// ViewModel
// ═════════════════════════════════════════════════════════════════════════════

data class ApInfo(
    val ssid: String, val bssid: String, val security: String,
    val rssi: Int, val freq: Int, val flag: Level, val note: String,
)

data class WifiReport(
    val ssid: String?, val security: String?,
    val findings: List<Finding>, val nearby: List<ApInfo>,
)

data class HostResult(
    val ip: String, val ports: List<Int>, val evidence: List<String>,
    val score: Int, val isGateway: Boolean, val title: String,
    val name: String = "",
) {
    val level: Level
        get() = when {
            score >= 6 -> Level.DANGER
            score >= 3 -> Level.WARN
            else -> Level.INFO
        }
}

data class NetReport(val subnet: String, val hosts: List<HostResult>, val notes: List<Finding>)

data class BleDev(
    val addr: String, val name: String, val rssi: Int,
    val kind: String, val level: Level, val note: String, val seen: Int,
)

data class ScanRecord(val time: Long, val place: String, val score: Int, val lines: List<String>)

data class Zone(val title: String, val hint: String)

/** 원스톱 점검 때 렌즈 스윕을 안내하는 구역 순서 (Room Check식 방별 가이드) */
val ZONES = listOf(
    Zone("침대 주변", "침대를 정면으로 바라보는 벽, TV, 액자, 시계, 에어컨을 천천히 비추세요."),
    Zone("욕실", "거울, 수건걸이, 환풍기, 샤워기 거치대, 천장 모서리를 비추세요."),
    Zone("전자기기 · 콘센트", "충전기, 멀티탭, 셋톱박스, 공유기, 화재감지기 앞면의 작은 구멍을 비추세요."),
    Zone("입구 · 옷장", "현관 쪽 천장, 옷걸이·후크, 옷장 안 위쪽 모서리를 비추세요."),
)

/** 기기 안에만 저장 (SharedPreferences) — 내 기기 목록, 점검 기록 */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("roomguard", Context.MODE_PRIVATE)

    fun myDevices(): Set<String> = sp.getStringSet("my", emptySet())?.toSet() ?: emptySet()

    fun setMyDevices(s: Set<String>) {
        sp.edit().putStringSet("my", s).apply()
    }

    fun onboarded(): Boolean = sp.getBoolean("onboarded", false)

    fun setOnboarded() {
        sp.edit().putBoolean("onboarded", true).apply()
    }

    fun geminiKey(): String = sp.getString("gemini_key", "") ?: ""
    fun geminiModel(): String = sp.getString("gemini_model", GEMINI_MODELS[0].first) ?: GEMINI_MODELS[0].first

    fun setGemini(key: String, model: String) {
        sp.edit().putString("gemini_key", key).putString("gemini_model", model).apply()
    }

    fun history(): List<ScanRecord> = try {
        val arr = JSONArray(sp.getString("history", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val la = o.getJSONArray("lines")
            ScanRecord(o.getLong("t"), o.getString("p"), o.getInt("s"), (0 until la.length()).map { la.getString(it) })
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun saveHistory(list: List<ScanRecord>) {
        val arr = JSONArray()
        list.take(50).forEach { r ->
            arr.put(JSONObject().put("t", r.time).put("p", r.place).put("s", r.score).put("lines", JSONArray(r.lines)))
        }
        sp.edit().putString("history", arr.toString()).apply()
    }
}

fun formatTime(t: Long): String = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(t))

class RoomGuardViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    // ── 사용 방법 안내 (처음 켤 때 자동으로) ──
    var showGuide by mutableStateOf(!store.onboarded())
        private set

    fun openGuide() {
        showGuide = true
    }

    fun closeGuide() {
        showGuide = false
        store.setOnboarded()
    }

    // ── 내 기기 (Maple Labs식: 내 폰·이어폰·노트북은 경고와 점수에서 제외) ──
    val myDevices = mutableStateListOf<String>().apply { addAll(store.myDevices()) }

    fun isMine(key: String) = key in myDevices

    fun clearMine() {
        myDevices.clear()
        store.setMyDevices(emptySet())
    }

    fun toggleMine(key: String) {
        if (key in myDevices) myDevices.remove(key) else myDevices.add(key)
        store.setMyDevices(myDevices.toSet())
    }

    // ── 점검 기록 (HMA·Room Check식 날짜별 리포트) ──
    var history by mutableStateOf(store.history())
        private set
    private var savedThisRun = true

    fun saveReport(): Boolean {
        val s = score ?: return false
        val rec = ScanRecord(System.currentTimeMillis(), wifiReport?.ssid ?: "이름 없는 장소", s, reportLines())
        history = listOf(rec) + history
        store.saveHistory(history)
        savedThisRun = true
        return true
    }

    fun deleteRecord(r: ScanRecord) {
        history = history - r
        store.saveHistory(history)
    }

    private fun maybeAutoSave() {
        if (!savedThisRun && !fullBusy && guideStep == null) saveReport()
    }

    fun reportLines(): List<String> {
        val out = mutableListOf<String>()
        wifiReport?.let { w ->
            out += "와이파이: ${w.ssid ?: "-"} (${w.security ?: "보안 확인 불가"})"
            w.findings.filter { it.level >= Level.WARN }.forEach { out += "  [${it.level.label()}] ${it.title}" }
        }
        netReport?.let { n ->
            val sus = n.hosts.filter { it.level >= Level.WARN && !isMine("net:${it.ip}") }
            out += "같은 망 기기: ${n.hosts.size}대, 의심 ${sus.size}대"
            sus.forEach { out += "  [${it.level.label()}] ${it.ip} ${it.title.ifBlank { it.name }}" }
        }
        if (bleDone) {
            val sus = bleDevices.filter { it.level >= Level.WARN && !isMine("ble:${it.addr}") }
            out += "블루투스: ${bleDevices.size}개, 주의 ${sus.size}개"
            sus.forEach { out += "  [${it.level.label()}] ${it.name.ifBlank { it.kind }} (${it.rssi}dBm)" }
        }
        out += if (lensUsed) "렌즈 스윕: 의심 반사 ${lensRecords}건" else "렌즈 스윕: 안 함"
        out += "직접 점검: ${checks.values.count { it }}/${CHECKLIST.size}"
        return out
    }

    fun shareText(r: ScanRecord): String =
        "[룸가드 점검 리포트]\n${formatTime(r.time)} · ${r.place}\n안전 점수 ${r.score}/100\n\n" + r.lines.joinToString("\n")

    // ── 원스톱: 자동 검사 + 구역별 렌즈 가이드 + 자동 저장 ──
    var guideStep by mutableStateOf<Int?>(null)
        private set

    fun startOneStop() {
        runFullScan()
        guideStep = 0
    }

    fun nextZone() {
        val g = guideStep ?: return
        if (g + 1 >= ZONES.size) finishGuide() else guideStep = g + 1
    }

    fun finishGuide() {
        guideStep = null
        viewModelScope.launch {
            while (fullBusy) delay(300)
            maybeAutoSave()
        }
    }

    // ── 블루투스 신호 추적 (가까워질수록 삐 소리가 빨라짐) ──
    var trackAddr by mutableStateOf<String?>(null)
        private set
    var trackName by mutableStateOf("")
        private set
    var trackRssi by mutableStateOf<Int?>(null)
        private set
    var trackLastSeen by mutableLongStateOf(0L)
        private set
    private var trackCb: ScanCallback? = null

    @SuppressLint("MissingPermission")
    fun startTrack(d: BleDev) {
        stopTrack()
        val scanner = getApplication<Application>().getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner ?: return
        trackAddr = d.addr
        trackName = d.name.ifBlank { d.kind }
        trackRssi = null
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: BleScanResult) {
                if (result.device?.address != trackAddr) return
                val prev = trackRssi
                trackRssi = if (prev == null) result.rssi else (prev * 3 + result.rssi) / 4
                trackLastSeen = SystemClock.elapsedRealtime()
            }
        }
        trackCb = cb
        try {
            val filter = ScanFilter.Builder().setDeviceAddress(d.addr).build()
            scanner.startScan(listOf(filter), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        } catch (_: Exception) {
            trackAddr = null
            trackCb = null
        }
    }

    @SuppressLint("MissingPermission")
    fun stopTrack() {
        val cb = trackCb
        if (cb != null) {
            try {
                getApplication<Application>().getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(cb)
            } catch (_: Exception) {
            }
        }
        trackCb = null
        trackAddr = null
    }

    // ── 와이파이 위치 추적: 연결된 AP는 RSSI 실시간, 아니면 스캔 반복 ──
    var wifiTrack by mutableStateOf<ApInfo?>(null)
        private set
    var wifiTrackRssi by mutableStateOf<Int?>(null)
        private set
    var wifiTrackSeen by mutableLongStateOf(0L)
        private set
    var wifiTrackMode by mutableStateOf("")
        private set
    var wifiThrottled by mutableStateOf(false)
        private set
    private var wifiTrackJob: Job? = null

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun startWifiTrack(ap: ApInfo) {
        stopWifiTrack()
        val wm = getApplication<Application>().applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiTrack = ap
        wifiTrackRssi = null
        wifiThrottled = if (Build.VERSION.SDK_INT >= 30) wm.isScanThrottleEnabled else true
        wifiTrackJob = viewModelScope.launch(Dispatchers.IO) {
            var lastScan = 0L
            var lastTs = 0L
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val info = try { wm.connectionInfo } catch (_: Exception) { null }
                if (info != null && info.bssid.equals(ap.bssid, ignoreCase = true)) {
                    // 지금 붙어 있는 와이파이는 스캔 없이 RSSI를 1초 안쪽으로 계속 읽을 수 있다
                    wifiTrackMode = "연결된 와이파이 · 실시간"
                    pushWifiRssi(info.rssi)
                    delay(700)
                } else {
                    if (Build.VERSION.SDK_INT >= 30) wifiThrottled = wm.isScanThrottleEnabled
                    wifiTrackMode = if (wifiThrottled) "스캔 제한 켜짐 · 약 30초 간격" else "스캔 반복 · 약 3초 간격"
                    if (now - lastScan > 2500) {
                        try { wm.startScan() } catch (_: Exception) {}
                        lastScan = now
                    }
                    val r = try { wm.scanResults?.firstOrNull { it.BSSID.equals(ap.bssid, ignoreCase = true) } } catch (_: Exception) { null }
                    if (r != null && r.timestamp != lastTs && now - r.timestamp / 1000 < 40_000) {
                        lastTs = r.timestamp
                        pushWifiRssi(r.level)
                    }
                    delay(800)
                }
            }
        }
    }

    private fun pushWifiRssi(rssi: Int) {
        val p = wifiTrackRssi
        wifiTrackRssi = if (p == null) rssi else (p + rssi) / 2
        wifiTrackSeen = SystemClock.elapsedRealtime()
    }

    fun stopWifiTrack() {
        wifiTrackJob?.cancel()
        wifiTrackJob = null
        wifiTrack = null
    }

    // ── Gemini 이미지 분석 ──
    var geminiKey by mutableStateOf(store.geminiKey())
        private set
    var geminiModel by mutableStateOf(store.geminiModel())
        private set
    var aiBusy by mutableStateOf(false)
        private set
    var aiImage by mutableStateOf<Bitmap?>(null)
        private set
    var aiResult by mutableStateOf<AiResult?>(null)
        private set
    var aiError by mutableStateOf<String?>(null)
        private set

    fun saveGemini(key: String, model: String) {
        geminiKey = key.trim()
        geminiModel = model
        store.setGemini(geminiKey, geminiModel)
    }

    fun analyzeImage(bmp: Bitmap) {
        if (aiBusy || geminiKey.isBlank()) return
        aiBusy = true
        aiImage = bmp
        aiResult = null
        aiError = null
        viewModelScope.launch {
            try {
                aiResult = withContext(Dispatchers.IO) { GeminiClient(geminiKey, geminiModel).analyze(bmp) }
            } catch (e: Exception) {
                aiError = e.message ?: "분석에 실패했어요"
            } finally {
                aiBusy = false
            }
        }
    }

    internal fun showDemoAi(bmp: Bitmap, r: AiResult) {
        aiImage = bmp
        aiResult = r
    }

    fun clearAi() {
        aiImage = null
        aiResult = null
        aiError = null
    }

    suspend fun testGemini(key: String, model: String): String =
        withContext(Dispatchers.IO) { GeminiClient(key.trim(), model).ping() }

    /** 스크린샷 검수용 예시 데이터 */
    internal fun loadDemo() {
        wifiReport = WifiReport(
            "HOTEL_GUEST_5G", "WPA2",
            listOf(
                Finding(Level.DANGER, "같은 이름인데 보안 방식이 다른 와이파이", "'HOTEL_GUEST_5G' : WPA2, OPEN — 누군가 똑같은 이름으로 가짜 와이파이를 띄웠을 수 있어요."),
                Finding(Level.INFO, "WPA2 개인용 암호화", "괜찮은 수준이지만 투숙객 모두 같은 비밀번호를 써요."),
                Finding(Level.OK, "DNS 응답 정상", "알려진 주소가 올바른 IP로 풀려요."),
                Finding(Level.OK, "HTTPS 인증서 정상 (3/3)", "www.google.com: Google Trust Services"),
            ),
            listOf(
                ApInfo("MV2049381127", "24:0a:c4:11:22:33", "OPEN", -46, 2437, Level.WARN, "소형 카메라 앱이 쓰는 핫스팟 이름 패턴"),
                ApInfo("HOTEL_GUEST_5G", "88:36:6c:aa:bb:cc", "WPA2", -52, 5180, Level.OK, ""),
                ApInfo("HOTEL_GUEST_5G", "02:11:22:33:44:55", "OPEN", -61, 5180, Level.OK, ""),
                ApInfo("숨겨진 와이파이", "c0:56:e3:00:11:22", "WPA2", -70, 2412, Level.DANGER, "카메라 제조사(Hikvision) 장비가 직접 띄운 와이파이"),
            ),
        )
        netReport = NetReport(
            "192.168.10.0/24",
            listOf(
                HostResult("192.168.10.37", listOf(80, 554, 8899), listOf("RTSP 영상 스트리밍 서버(554) 응답 · H264DVR", "ONVIF 카메라 표준 응답 (IPC-HD)"), 12, false, "IPC-HD", "IPCAM-3F21"),
                HostResult("192.168.10.1", listOf(80, 443), listOf("이 망의 공유기(게이트웨이)", "웹서버: lighttpd"), 0, true, "공유기"),
                HostResult("192.168.10.24", emptyList(), listOf("응답은 하지만 카메라 포트는 닫힘 (폰·노트북 등)"), 0, false, "", "GALAXY-S26"),
            ),
            listOf(Finding(Level.DANGER, "카메라일 가능성이 높은 기기 1대", "아래 빨간 카드의 IP를 확인하세요.")),
        )
        bleDevices = listOf(
            BleDev("AA:BB:CC:00:11:22", "", -58, "AirTag", Level.DANGER, "주인 폰과 떨어진 채 신호를 내는 에어태그", 14),
            BleDev("AA:BB:CC:00:11:33", "Galaxy Buds3 Pro", -49, "삼성 기기", Level.INFO, "갤럭시 폰·워치·버즈 등", 30),
            BleDev("AA:BB:CC:00:11:44", "", -83, "이름 없는 기기", Level.INFO, "", 3),
        )
        bleDone = true
        lensUsed = true
        lensRecords = 0
        checks[0] = true; checks[1] = true; checks[4] = true
        history = listOf(
            ScanRecord(System.currentTimeMillis() - 86_400_000L, "HOTEL_GUEST_5G", 54, reportLines()),
            ScanRecord(System.currentTimeMillis() - 8 * 86_400_000L, "Airbnb_Seongsu", 96, listOf("와이파이: Airbnb_Seongsu (WPA3)", "렌즈 스윕: 의심 반사 0건")),
        )
        fullDone = true
    }

    override fun onCleared() {
        stopTrack()
        stopWifiTrack()
    }

    var wifiReport by mutableStateOf<WifiReport?>(null)
        private set
    var wifiBusy by mutableStateOf(false)
        private set

    var netReport by mutableStateOf<NetReport?>(null)
        private set
    var netBusy by mutableStateOf(false)
        private set
    var netProgress by mutableFloatStateOf(0f)
        private set
    var netStage by mutableStateOf("")
        private set

    var bleDevices by mutableStateOf<List<BleDev>>(emptyList())
        private set
    var bleBusy by mutableStateOf(false)
        private set
    var bleProgress by mutableFloatStateOf(0f)
        private set
    var bleError by mutableStateOf<String?>(null)
        private set
    var bleDone by mutableStateOf(false)
        private set

    val checks = mutableStateMapOf<Int, Boolean>()

    // 렌즈 탭 결과 (홈 대시보드·점수에 반영)
    var lensUsed by mutableStateOf(false)
    var lensRecords by mutableIntStateOf(0)

    // ── 원탭 전체 점검: 와이파이·네트워크·블루투스를 동시에 돌린다 ──
    var fullBusy by mutableStateOf(false)
        private set
    var fullDone by mutableStateOf(false)
        private set

    val fullProgress: Float
        get() {
            val w = if (wifiReport != null && !wifiBusy) 1f else if (wifiBusy) 0.5f else 0f
            val n = if (netBusy) netProgress else if (netReport != null) 1f else 0f
            val b = if (bleBusy) bleProgress else if (bleDone) 1f else 0f
            return (w + n + b) / 3f
        }

    fun runFullScan() {
        if (fullBusy) return
        fullBusy = true
        fullDone = false
        savedThisRun = false
        runWifiCheck()
        runNetScan()
        runBleScan()
        viewModelScope.launch {
            delay(600)
            while (wifiBusy || netBusy || bleBusy) delay(300)
            fullBusy = false
            fullDone = true
            maybeAutoSave()
        }
    }

    /** 점검한 모듈 결과로 계산한 객실 안전 점수(0~100). 아무것도 안 했으면 null. */
    val score: Int?
        get() {
            val w = wifiReport
            val n = netReport
            val ran = w != null || n != null || bleDone || lensUsed
            if (!ran) return null
            var penalty = 0
            w?.findings?.forEach {
                penalty += when (it.level) { Level.DANGER -> 18; Level.WARN -> 7; else -> 0 }
            }
            n?.hosts?.filter { !isMine("net:${it.ip}") }?.forEach {
                penalty += when (it.level) { Level.DANGER -> 30; Level.WARN -> 12; else -> 0 }
            }
            bleDevices.filter { !isMine("ble:${it.addr}") }.forEach {
                penalty += when (it.level) { Level.DANGER -> 30; Level.WARN -> 6; else -> 0 }
            }
            penalty += lensRecords * 20
            return (100 - penalty).coerceIn(0, 100)
        }

    fun runWifiCheck() {
        if (wifiBusy) return
        wifiBusy = true
        viewModelScope.launch {
            wifiReport = try {
                withContext(Dispatchers.IO) { WifiChecker(getApplication()).run() }
            } catch (e: Exception) {
                WifiReport(null, null, listOf(Finding(Level.WARN, "검사 중 오류", e.toString())), emptyList())
            }
            wifiBusy = false
        }
    }

    fun runNetScan() {
        if (netBusy) return
        netBusy = true
        netProgress = 0f
        viewModelScope.launch {
            netReport = try {
                withContext(Dispatchers.IO) {
                    NetScanner(getApplication()).run { p, s -> netProgress = p; netStage = s }
                }
            } catch (e: Exception) {
                NetReport("", emptyList(), listOf(Finding(Level.WARN, "검사 중 오류", e.toString())))
            }
            netBusy = false
        }
    }

    @SuppressLint("MissingPermission")
    fun runBleScan(seconds: Int = 20) {
        if (bleBusy) return
        val ctx: Context = getApplication()
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) { bleError = "이 기기는 블루투스를 지원하지 않아요"; return }
        if (!adapter.isEnabled) { bleError = "블루투스를 켜고 다시 눌러 주세요"; return }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) { bleError = "블루투스 스캐너를 열 수 없어요"; return }

        val found = ConcurrentHashMap<String, BleDev>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: BleScanResult) = handle(result)
            override fun onBatchScanResults(results: MutableList<BleScanResult>) = results.forEach { handle(it) }
            override fun onScanFailed(errorCode: Int) { bleError = "스캔 실패 (코드 $errorCode) — 잠시 후 다시 시도" }
            private fun handle(r: BleScanResult) {
                val addr = r.device?.address ?: return
                val (kind, level, note) = classifyBle(r)
                val prev = found[addr]
                val name = r.scanRecord?.deviceName.orEmpty().ifBlank { prev?.name.orEmpty() }
                val rssi = if (prev == null) r.rssi else (prev.rssi * 2 + r.rssi) / 3
                found[addr] = BleDev(addr, name, rssi, kind, level, note, (prev?.seen ?: 0) + 1)
            }
        }
        val order = compareByDescending<BleDev> { it.level.ordinal }.thenByDescending { it.rssi }
        bleBusy = true; bleError = null; bleProgress = 0f; bleDone = false
        viewModelScope.launch {
            try {
                val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
                scanner.startScan(null, settings, cb)
                for (i in 1..seconds) {
                    delay(1000)
                    bleProgress = i / seconds.toFloat()
                    bleDevices = found.values.sortedWith(order)
                }
            } catch (e: SecurityException) {
                bleError = "블루투스 권한이 필요해요"
            } catch (e: Exception) {
                bleError = "스캔 오류: ${e.message}"
            } finally {
                try { scanner.stopScan(cb) } catch (_: Exception) {}
                bleDevices = found.values.sortedWith(order)
                bleBusy = false
                bleDone = true
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 1) 렌즈 탐지 — 플래시 깜빡임 검증 + 반사점 필터 + 프레임 추적
// ═════════════════════════════════════════════════════════════════════════════

/**
 * 원리: 카메라 렌즈는 빛을 들어온 방향 그대로 되돌려 보내서(역반사) 플래시를 비추면 작고 아주 밝은 점으로 보인다.
 *  - 작고 동그란, 주변보다 훨씬 밝은 점만 후보로 (LAPD의 단일 프레임 필터)
 *  - 플래시를 1.1초 켜고 0.55초 끈다. 켤 때만 보이고 끄면 사라지는 점 = 반사체(렌즈 의심),
 *    끌 때도 보이는 점 = 스스로 빛나는 광원(대기 LED, 조명) → 제외
 *  - 여러 프레임 동안 같은 자리에 있어야 확정(노이즈 제거), 폰이 빨리 움직이면 판정 보류(자이로)
 */
class TorchPhase {
    @Volatile var on = true
    @Volatile var changedAt = 0L
    @Volatile var cycling = false
}

class MotionGate : SensorEventListener {
    @Volatile var rate = 0f
    override fun onSensorChanged(e: SensorEvent) {
        val x = e.values[0]; val y = e.values[1]; val z = e.values[2]
        rate = sqrt(x * x + y * y + z * z)
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

enum class SpotState { CHECKING, SUSPECT, LIGHT }

data class SpotView(val id: Int, val u: Float, val v: Float, val r: Float, val state: SpotState, val strong: Boolean)

data class LensFrame(val spots: List<SpotView>, val aspect: Float, val status: String)

class LensAnalyzer(
    private val phase: TorchPhase,
    private val motion: MotionGate,
    private val irMode: Boolean,
    private val mirror: Boolean,
    private val sink: (LensFrame) -> Unit,
) : ImageAnalysis.Analyzer {

    private companion object {
        const val STEP = 2            // 2x2 최대값 풀링 → 640x480 기준 320x240 격자
        const val MAX_AREA = 36       // 격자 기준 최대 반사점 넓이
        const val MATCH_D = 0.06f     // 프레임 간 같은 점으로 볼 거리(정규화 좌표)
        const val TTL_MS = 1600L
        const val SETTLE_MS = 230L    // 플래시 전환 직후 무시 구간
        const val MAX_TRACKS = 60
    }

    private class Track(val id: Int, var u: Float, var v: Float, var r: Float, var lastSeen: Long) {
        var hitsOn = 0
        var seenThisOff = false
        var offSeen = 0       // 플래시 꺼진 구간에서도 보인 횟수 → 광원
        var offVanished = 0   // 플래시 꺼지자 사라진 횟수 → 반사체(렌즈 의심)
    }

    private class Blob(val u: Float, val v: Float, val r: Float, val contrast: Int)

    private var lum = IntArray(0)
    private var mark = ByteArray(0)
    private var stack = IntArray(0)
    private var row = ByteArray(0)
    private val tracks = ArrayList<Track>()
    private var nextId = 1
    private var lastPhaseOn = true
    private var offFrames = 0

    override fun analyze(image: ImageProxy) {
        try {
            process(image)
        } catch (_: Throwable) {
        } finally {
            image.close()
        }
    }

    private fun process(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val w = image.width
        val h = image.height
        val rot = image.imageInfo.rotationDegrees
        val plane = image.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val gw = w / STEP
        val gh = h / STEP
        val n = gw * gh
        if (lum.size != n) { lum = IntArray(n); mark = ByteArray(n); stack = IntArray(n) }
        if (row.size < rs) row = ByteArray(rs)
        java.util.Arrays.fill(lum, 0)

        // Y 평면 → 최대값 풀링 격자
        for (y in 0 until gh * STEP) {
            buf.position(y * rs)
            val len = min(rs, buf.remaining())
            buf.get(row, 0, len)
            val base = (y / STEP) * gw
            for (gx in 0 until gw) {
                var m = 0
                for (k in 0 until STEP) {
                    val idx = (gx * STEP + k) * ps
                    if (idx < len) {
                        val v = row[idx].toInt() and 0xFF
                        if (v > m) m = v
                    }
                }
                if (m > lum[base + gx]) lum[base + gx] = m
            }
        }
        var sum = 0L
        for (i in 0 until n) sum += lum[i]
        val mean = (sum / n).toInt()

        val thr = if (irMode) min(245, max(150, mean + 90)) else min(250, max(220, mean + 100))
        val minContrast = if (irMode) 70 else 90
        java.util.Arrays.fill(mark, 0)
        val blobs = ArrayList<Blob>()

        for (i in 0 until n) {
            if (mark[i].toInt() != 0 || lum[i] < thr) continue
            var sp = 0
            stack[sp++] = i; mark[i] = 1
            var area = 0; var minX = gw; var maxX = 0; var minY = gh; var maxY = 0
            var sx = 0L; var sy = 0L; var peak = 0
            while (sp > 0) {
                val c = stack[--sp]
                val cx = c % gw
                val cy = c / gw
                area++; sx += cx; sy += cy
                if (cx < minX) minX = cx; if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy; if (cy > maxY) maxY = cy
                if (lum[c] > peak) peak = lum[c]
                if (cx > 0) { val nb = c - 1; if (mark[nb].toInt() == 0 && lum[nb] >= thr) { mark[nb] = 1; stack[sp++] = nb } }
                if (cx < gw - 1) { val nb = c + 1; if (mark[nb].toInt() == 0 && lum[nb] >= thr) { mark[nb] = 1; stack[sp++] = nb } }
                if (cy > 0) { val nb = c - gw; if (mark[nb].toInt() == 0 && lum[nb] >= thr) { mark[nb] = 1; stack[sp++] = nb } }
                if (cy < gh - 1) { val nb = c + gw; if (mark[nb].toInt() == 0 && lum[nb] >= thr) { mark[nb] = 1; stack[sp++] = nb } }
            }
            // ── 단일 프레임 필터 ──
            if (area > MAX_AREA) continue                                         // 너무 큼(조명·창문·거울면)
            if (minX <= 1 || minY <= 1 || maxX >= gw - 2 || maxY >= gh - 2) continue // 화면 가장자리
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (abs(bw - bh) > max(1, max(bw, bh) / 2)) continue                  // 길쭉함(금속 모서리 반사)
            if (area >= 4 && area.toFloat() / (bw * bh) < 0.5f) continue          // 원형도 낮음
            val pad = max(3, max(bw, bh))
            val ring = ringMean(minX - pad, minY - pad, maxX + pad, maxY + pad, gw, gh)
            val contrast = peak - ring
            if (contrast < minContrast) continue                                  // 주변도 밝음(흰 벽 반사)
            val bx = (sx.toFloat() / area + 0.5f) / gw
            val by = (sy.toFloat() / area + 0.5f) / gh
            val (u0, v0) = toUpright(bx, by, rot)
            blobs += Blob(if (mirror) 1f - u0 else u0, v0, max(bw, bh).toFloat() / gw, contrast)
        }
        blobs.sortByDescending { it.contrast }
        val cand = if (blobs.size > 20) blobs.subList(0, 20) else blobs

        // ── 플래시 위상 · 움직임 ──
        val moving = motion.rate > 1.0f
        val cycling = phase.cycling
        val phaseOn = !cycling || phase.on
        val settling = cycling && now - phase.changedAt < SETTLE_MS

        if (cycling && phaseOn && !lastPhaseOn) {
            // 꺼짐 구간 종료 → 판정
            if (offFrames >= 2) {
                for (t in tracks) {
                    if (t.seenThisOff) t.offSeen++ else if (t.hitsOn > 0) t.offVanished++
                }
            }
            for (t in tracks) t.seenThisOff = false
            offFrames = 0
        }
        lastPhaseOn = phaseOn

        if (!moving && !settling) {
            if (!phaseOn) offFrames++
            match(cand, phaseOn, now)
        }
        tracks.removeAll { now - it.lastSeen > TTL_MS }

        val views = ArrayList<SpotView>()
        for (t in tracks) {
            val st = stateOf(t, cycling) ?: continue
            val recent = now - t.lastSeen < 700
            if (st != SpotState.SUSPECT && !recent) continue
            views += SpotView(t.id, t.u, t.v, t.r, st, t.offVanished >= 2)
        }

        val aspect = if (rot == 90 || rot == 270) h.toFloat() / w else w.toFloat() / h
        val status = when {
            moving -> "천천히 움직여 주세요 (흔들려서 판정 보류)"
            !irMode && mean > 150 -> "주변이 밝아요. 불을 끄면 렌즈 반사가 훨씬 잘 보여요"
            irMode && mean > 70 -> "불을 끄고 어둡게 해야 적외선 LED가 보여요"
            irMode -> "어두운 곳에서 빛나는 점(보라·흰색)을 찾는 중…"
            cycling -> "플래시를 깜빡여 렌즈 반사를 확인하는 중…"
            else -> "플래시가 없어 계속 반짝이는 점만 찾아요"
        }
        sink(LensFrame(views, aspect, status))
    }

    private fun match(blobs: List<Blob>, phaseOn: Boolean, now: Long) {
        val oldSize = tracks.size
        val used = BooleanArray(oldSize)
        val born = ArrayList<Track>()
        for (b in blobs) {
            var best = -1
            var bd = MATCH_D * MATCH_D
            for (i in 0 until oldSize) {
                if (used[i]) continue
                val t = tracks[i]
                val du = t.u - b.u
                val dv = t.v - b.v
                val d = du * du + dv * dv
                if (d < bd) { bd = d; best = i }
            }
            if (best >= 0) {
                used[best] = true
                val t = tracks[best]
                t.u = t.u * 0.6f + b.u * 0.4f
                t.v = t.v * 0.6f + b.v * 0.4f
                t.r = b.r
                t.lastSeen = now
                if (phaseOn) t.hitsOn++ else t.seenThisOff = true
            } else if (oldSize + born.size < MAX_TRACKS) {
                val t = Track(nextId++, b.u, b.v, b.r, now)
                if (phaseOn) t.hitsOn = 1 else t.seenThisOff = true
                born += t
            }
        }
        tracks.addAll(born)
    }

    private fun stateOf(t: Track, cycling: Boolean): SpotState? {
        if (!cycling) {
            return when {
                t.hitsOn >= 10 -> SpotState.SUSPECT
                t.hitsOn >= 3 -> SpotState.CHECKING
                else -> null
            }
        }
        if (t.offSeen > 0 && t.offSeen >= t.offVanished) return SpotState.LIGHT
        if (t.seenThisOff && t.offVanished == 0) return SpotState.LIGHT
        if (t.hitsOn >= 4 && t.offVanished >= 1) return SpotState.SUSPECT
        return if (t.hitsOn >= 2) SpotState.CHECKING else null
    }

    private fun ringMean(x0: Int, y0: Int, x1: Int, y1: Int, gw: Int, gh: Int): Int {
        val ax = max(0, x0); val ay = max(0, y0)
        val bx = min(gw - 1, x1); val by = min(gh - 1, y1)
        var s = 0L
        var c = 0
        for (x in ax..bx) { s += lum[ay * gw + x] + lum[by * gw + x]; c += 2 }
        for (y in ay + 1 until by) { s += lum[y * gw + ax] + lum[y * gw + bx]; c += 2 }
        return if (c == 0) 255 else (s / c).toInt()
    }

    private fun toUpright(x: Float, y: Float, rot: Int): Pair<Float, Float> = when (rot) {
        90 -> Pair(1f - y, x)
        180 -> Pair(1f - x, 1f - y)
        270 -> Pair(y, 1f - x)
        else -> Pair(x, y)
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 2) 와이파이 보안 검사
// ═════════════════════════════════════════════════════════════════════════════

fun securityOf(cap: String): String = when {
    cap.contains("WEP") -> "WEP"
    cap.contains("EAP") -> "WPA-Enterprise"
    cap.contains("SAE") -> "WPA3"
    cap.contains("OWE") -> "OWE"
    cap.contains("WPA2") || cap.contains("RSN") -> "WPA2"
    cap.contains("WPA") -> "WPA"
    else -> "OPEN"
}

fun securityFromType(t: Int): String? = when (t) {
    0 -> "OPEN"; 1 -> "WEP"; 2 -> "WPA2"; 4 -> "WPA3"; 6 -> "OWE"
    3, 5, 9, 11, 12 -> "WPA-Enterprise"
    else -> null
}

class WifiChecker(private val ctx: Context) {

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    suspend fun run(): WifiReport {
        val f = mutableListOf<Finding>()
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val lm = ctx.getSystemService(LocationManager::class.java)

        if (!wm.isWifiEnabled) f += Finding(Level.INFO, "와이파이가 꺼져 있어요", "켜야 주변 와이파이까지 검사할 수 있어요.")
        val locOn = if (Build.VERSION.SDK_INT >= 28) lm?.isLocationEnabled ?: true else true
        if (!locOn) f += Finding(Level.WARN, "위치(GPS)가 꺼져 있어요", "안드로이드는 위치가 켜져 있어야 와이파이 이름과 주변 와이파이 목록을 앱에 알려줘요.")

        try { wm.startScan() } catch (_: Exception) {}
        delay(3500)
        val scans = try { wm.scanResults ?: emptyList() } catch (e: SecurityException) { emptyList() }

        // ── 연결된 와이파이 ──
        val net = findWifiNetwork(cm)
        val info = wm.connectionInfo
        var ssid: String? = null
        var sec: String? = null
        if (net != null && info != null) {
            ssid = info.ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            val bssid = info.bssid?.takeIf { it != "02:00:00:00:00:00" }
            val match = scans.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }
            sec = match?.let { securityOf(it.capabilities.orEmpty()) }
                ?: if (Build.VERSION.SDK_INT >= 31) securityFromType(info.currentSecurityType) else null

            when (sec) {
                "OPEN" -> f += Finding(Level.DANGER, "비밀번호 없는 공개 와이파이", "같은 와이파이의 누구든 내 통신을 엿볼 수 있어요. 로그인·결제는 모바일 데이터나 VPN으로 하세요.")
                "WEP" -> f += Finding(Level.DANGER, "WEP 암호화", "몇 분이면 뚫리는 옛날 방식이에요. 사실상 공개 와이파이와 같아요.")
                "WPA" -> f += Finding(Level.WARN, "구형 WPA(TKIP) 암호화", "취약점이 알려진 방식이에요. 중요한 작업은 VPN을 켜고 하세요.")
                "WPA2" -> f += Finding(Level.INFO, "WPA2 개인용 암호화", "괜찮은 수준이지만 투숙객 모두 같은 비밀번호를 써서, 비번을 아는 사람은 이론상 트래픽을 해독할 수 있어요.")
                "WPA3" -> f += Finding(Level.OK, "WPA3 암호화", "현재 가장 안전한 와이파이 암호화예요.")
                "OWE" -> f += Finding(Level.OK, "Enhanced Open(OWE)", "비번은 없지만 기기마다 따로 암호화돼요.")
                "WPA-Enterprise" -> f += Finding(Level.OK, "기업용(802.1X) 인증", "사용자별로 따로 암호화돼요.")
            }

            // 이블 트윈: 같은 이름, 다른 보안/제조사
            if (ssid != null) {
                val same = scans.filter { it.SSID == ssid }
                val secs = same.map { securityOf(it.capabilities.orEmpty()) }.toSet()
                if (secs.size > 1) {
                    f += Finding(
                        Level.DANGER, "같은 이름인데 보안 방식이 다른 와이파이",
                        "'$ssid' : ${secs.joinToString()} — 누군가 똑같은 이름으로 가짜 와이파이(이블 트윈)를 띄웠을 수 있어요. 비밀번호 없는 쪽엔 절대 붙지 마세요.",
                    )
                }
                val vendors = same.mapNotNull { ouiOf(it.BSSID) }.toSet()
                if (vendors.size > 1) {
                    f += Finding(
                        Level.WARN, "같은 이름 와이파이의 공유기 제조사가 달라요",
                        "제조사 ${vendors.size}곳(${vendors.joinToString()}). 공유기를 섞어 쓴 숙소일 수도 있지만, 가짜 AP일 수도 있어요. 신호가 유독 센 AP가 있다면 의심하세요.",
                    )
                }
            }
        } else {
            f += Finding(Level.INFO, "와이파이에 연결돼 있지 않아요", "숙소 와이파이에 연결하고 다시 검사하면 DNS·HTTPS 변조 검사까지 해요.")
        }

        // 연결 안 된 와이파이 중 같은 이름에 공개/보안 버전이 공존하는 경우
        scans.filter { !it.SSID.isNullOrBlank() && it.SSID != ssid }
            .groupBy { it.SSID }
            .forEach { (s, g) ->
                val secs = g.map { securityOf(it.capabilities.orEmpty()) }.toSet()
                if (secs.size > 1 && "OPEN" in secs) {
                    f += Finding(Level.WARN, "'$s' 이름이 공개/보안 버전으로 동시에 떠 있어요", "숙소 와이파이라면 비밀번호 없는(OPEN) 쪽은 피하세요.")
                }
            }

        // ── 네트워크 변조 검사 ──
        if (net != null) {
            val caps = cm.getNetworkCapabilities(net)
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true) {
                f += Finding(Level.INFO, "로그인 페이지가 있는 와이파이", "호텔 인증 페이지를 통과하기 전엔 아래 DNS·HTTPS 검사가 실패로 보일 수 있어요.")
            } else if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == false) {
                f += Finding(Level.WARN, "인터넷 연결 검증 실패", "와이파이는 연결됐지만 안드로이드가 정상 인터넷으로 확인하지 못했어요.")
            }
            val lp = cm.getLinkProperties(net)
            if (Build.VERSION.SDK_INT >= 28 && lp?.isPrivateDnsActive == true) {
                f += Finding(Level.OK, "보안 DNS(개인 DNS) 사용 중", lp?.privateDnsServerName ?: "자동 모드")
            } else {
                f += Finding(Level.INFO, "보안 DNS 미사용", "설정 > 연결 > 기타 연결 설정 > 개인 DNS에 'dns.google'을 넣으면 DNS 변조를 막을 수 있어요.")
            }
            f += dnsCheck(net)
            f += httpCheck(net)
            f += tlsCheck(net)
            val vpn = cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
            f += if (vpn) Finding(Level.OK, "VPN 사용 중", "통신이 암호화 터널로 나가서 숙소 망에서 엿보기 어려워요.")
            else Finding(Level.INFO, "VPN 미사용", "공용 와이파이에선 VPN이 가장 확실한 방어예요.")
            f += Finding(Level.INFO, "ARP 스푸핑은 직접 탐지 불가", "안드로이드 10부터 앱이 ARP 테이블을 못 읽어요. 대신 DNS·HTTPS 검사가 중간자 공격 흔적을 잡아요.")
        }

        // ── 주변 와이파이: 카메라 핫스팟 ──
        val nearby = scans.map { r ->
            val s = r.SSID.orEmpty()
            val oui = ouiOf(r.BSSID)
            val camVendor = oui?.let { Signatures.CAMERA_OUI[it] }
            val iot = oui?.let { Signatures.IOT_OUI[it] }
            val strong = Signatures.CAM_SSID_STRONG.any { it.containsMatchIn(s) }
            val weak = Signatures.CAM_SSID_WEAK.any { it.containsMatchIn(s) }
            val (lvl, note) = when {
                camVendor != null -> Level.DANGER to "카메라 제조사($camVendor) 장비가 직접 띄운 와이파이"
                strong -> Level.WARN to "소형 카메라 앱이 쓰는 핫스팟 이름 패턴"
                iot != null && (s.isBlank() || weak) -> Level.WARN to "$iot 칩 기기 (저가 IoT·카메라에 흔함)"
                s.isBlank() && r.level > -65 -> Level.WARN to "가까운 숨겨진 와이파이 · 이 방 안의 공유기나 기기를 꼭 확인하세요"
                weak -> Level.INFO to "IoT 기기 초기설정용 이름"
                iot != null -> Level.INFO to "$iot 칩 기기"
                s.isBlank() -> Level.INFO to "이름을 숨긴 와이파이"
                else -> Level.OK to ""
            }
            ApInfo(s.ifBlank { "숨겨진 와이파이" }, r.BSSID.orEmpty(), securityOf(r.capabilities.orEmpty()), r.level, r.frequency, lvl, note)
        }.sortedWith(compareByDescending<ApInfo> { it.flag.ordinal }.thenByDescending { it.rssi })

        val sus = nearby.filter { it.flag >= Level.WARN }
        f += if (sus.isNotEmpty()) {
            Finding(
                sus.maxOf { it.flag }, "카메라로 의심되는 주변 와이파이 ${sus.size}개",
                sus.take(6).joinToString("\n") { "• ${it.ssid} (${it.rssi}dBm) — ${it.note}" } +
                    "\n신호가 -50dBm보다 세면 같은 방일 가능성이 커요. 폰을 들고 움직이며 신호가 가장 세지는 곳을 찾아보세요.",
            )
        } else if (nearby.isNotEmpty()) {
            Finding(Level.OK, "카메라로 보이는 주변 와이파이 없음", "주변 와이파이 ${nearby.size}개를 확인했어요.")
        } else {
            Finding(Level.INFO, "주변 와이파이 목록을 못 받았어요", "위치(GPS)와 와이파이를 켜고, 잠시 뒤 다시 검사해 보세요(안드로이드 스캔 횟수 제한: 2분에 4번).")
        }

        return WifiReport(ssid, sec, f.sortedByDescending { it.level.ordinal }, nearby)
    }

    private fun resolve(net: Network, host: String): List<InetAddress>? =
        try { net.getAllByName(host).toList() } catch (_: Exception) { null }

    private fun dnsCheck(net: Network): List<Finding> {
        val out = mutableListOf<Finding>()
        val expect = mapOf(
            "dns.google" to listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"),
            "one.one.one.one" to listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"),
        )
        var bad = 0
        var fail = 0
        for ((host, okList) in expect) {
            val ok = okList.map { InetAddress.getByName(it) } // IP 리터럴이라 DNS 조회 안 함
            val got = resolve(net, host)
            if (got.isNullOrEmpty()) { fail++; continue }
            val wrong = got.filter { g -> ok.none { it.address.contentEquals(g.address) } }
            if (wrong.isNotEmpty()) {
                bad++
                out += Finding(
                    Level.DANGER, "DNS 응답이 조작됐어요",
                    "$host → ${wrong.joinToString { it.hostAddress.orEmpty() }} (정상: ${okList[0]})" +
                        " — 가짜 사이트로 유도될 수 있어요. 이 와이파이에선 로그인·결제 금지.",
                )
            }
        }
        val rnd = "rg" + UUID.randomUUID().toString().replace("-", "").take(16) + ".com"
        resolve(net, rnd)?.firstOrNull()?.let {
            out += Finding(Level.WARN, "존재하지 않는 주소에도 DNS가 응답해요", "없는 도메인이 ${it.hostAddress}로 연결돼요. 광고를 끼워 넣거나 다른 곳으로 돌리는 DNS일 수 있어요.")
        }
        if (bad == 0 && fail == 0) out += Finding(Level.OK, "DNS 응답 정상", "알려진 주소가 올바른 IP로 풀려요.")
        else if (fail == expect.size) out += Finding(Level.INFO, "DNS 조회 실패", "로그인 페이지 통과 전이거나 인터넷이 막혀 있어요.")
        return out
    }

    private fun httpCheck(net: Network): Finding = try {
        val c = net.openConnection(URL("http://connectivitycheck.gstatic.com/generate_204")) as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.useCaches = false
        val code = c.responseCode
        val loc = c.getHeaderField("Location")
        val bodyLen = try { (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().size } ?: 0 } catch (_: Exception) { 0 }
        c.disconnect()
        when {
            code == 204 && bodyLen == 0 -> Finding(Level.OK, "HTTP 응답 변조 없음", "평문 HTTP 요청이 원래 응답 그대로 돌아와요.")
            code in 300..399 -> Finding(Level.WARN, "HTTP 요청이 다른 곳으로 돌려져요", "응답 $code → ${loc ?: "?"}. 로그인 페이지라면 정상, 아니면 트래픽 가로채기를 의심하세요.")
            else -> Finding(Level.WARN, "HTTP 응답이 바뀌어서 와요", "코드 $code, 본문 ${bodyLen}바이트 (정상은 204·빈 본문). 로그인 페이지이거나 중간에서 응답을 바꾸는 중일 수 있어요.")
        }
    } catch (e: Exception) {
        Finding(Level.INFO, "HTTP 검사 실패", e.javaClass.simpleName)
    }

    private fun tlsCheck(net: Network): List<Finding> {
        val urls = listOf("https://www.google.com/generate_204", "https://www.naver.com/", "https://github.com/")
        val fails = mutableListOf<String>()
        val issuers = mutableListOf<String>()
        var ok = 0
        for (u in urls) {
            val host = URL(u).host
            try {
                val c = net.openConnection(URL(u)) as HttpsURLConnection
                c.connectTimeout = 5000
                c.readTimeout = 5000
                c.instanceFollowRedirects = false
                c.connect()
                val cert = c.serverCertificates.firstOrNull() as? X509Certificate
                cert?.issuerX500Principal?.name?.let { nm ->
                    val org = Regex("O=([^,]+)").find(nm)?.groupValues?.get(1) ?: nm.take(40)
                    issuers += "$host: $org"
                }
                c.disconnect()
                ok++
            } catch (e: SSLException) {
                fails += "$host(${e.javaClass.simpleName})"
            } catch (_: Exception) {
            }
        }
        return when {
            fails.isNotEmpty() -> listOf(
                Finding(
                    Level.DANGER, "HTTPS 인증서 검증 실패",
                    "${fails.joinToString()} — 누군가 암호화 연결 중간에 끼어들었을 수 있어요(중간자 공격). 로그인 페이지 통과 전이 아니라면 이 와이파이를 쓰지 마세요.",
                ),
            )
            ok > 0 -> listOf(Finding(Level.OK, "HTTPS 인증서 정상 ($ok/${urls.size})", issuers.joinToString("\n")))
            else -> listOf(Finding(Level.INFO, "HTTPS 검사 불가", "인터넷 연결이 안 돼요."))
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 3) 같은 와이파이의 IP 카메라 탐지
// ═════════════════════════════════════════════════════════════════════════════

class DiscInfo {
    var score = 0
    val evidence = mutableListOf<String>()
    var name = ""
}

class Discovery(private val net: Network, private val lp: LinkProperties, private val selfIp: String) {
    private val map = ConcurrentHashMap<String, DiscInfo>()

    private fun add(ip: String, score: Int, ev: String, name: String = "") {
        if (ip == selfIp) return
        val d = map.getOrPut(ip) { DiscInfo() }
        synchronized(d) {
            if (ev !in d.evidence) { d.evidence += ev; d.score += score }
            if (name.isNotBlank() && d.name.isBlank()) d.name = name.take(40)
        }
    }

    suspend fun runAll(): Map<String, DiscInfo> = coroutineScope {
        listOf(
            async(Dispatchers.IO) { onvif() },
            async(Dispatchers.IO) { ssdp() },
            async(Dispatchers.IO) { mdns() },
        ).awaitAll()
        map
    }

    private inline fun receiveLoop(s: DatagramSocket, ms: Long, onPacket: (ip: String, data: ByteArray) -> Unit) {
        val end = SystemClock.elapsedRealtime() + ms
        val buf = ByteArray(9000)
        s.soTimeout = 500
        while (SystemClock.elapsedRealtime() < end) {
            val p = DatagramPacket(buf, buf.size)
            try { s.receive(p) } catch (_: SocketTimeoutException) { continue } catch (_: Exception) { break }
            val ip = p.address?.hostAddress ?: continue
            if (ip == selfIp) continue
            onPacket(ip, p.data.copyOf(p.length))
        }
    }

    private fun onvif() {
        val probe = """<?xml version="1.0" encoding="UTF-8"?><e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope" xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:dn="http://www.onvif.org/ver10/network/wsdl"><e:Header><w:MessageID>uuid:${UUID.randomUUID()}</w:MessageID><w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To><w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header><e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"""
        try {
            DatagramSocket().use { s ->
                net.bindSocket(s)
                val msg = probe.toByteArray()
                val grp = InetAddress.getByName("239.255.255.250")
                repeat(2) { s.send(DatagramPacket(msg, msg.size, grp, 3702)) }
                receiveLoop(s, 3500) { ip, data ->
                    val txt = String(data, Charsets.UTF_8)
                    if (txt.contains("ProbeMatch")) {
                        val name = Regex("onvif://www\\.onvif\\.org/name/([^\\s<]+)").find(txt)?.groupValues?.get(1)
                            ?.let { try { URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it } }.orEmpty()
                        val hw = Regex("onvif://www\\.onvif\\.org/hardware/([^\\s<]+)").find(txt)?.groupValues?.get(1).orEmpty()
                        val extra = listOf(name, hw).filter { it.isNotBlank() }.joinToString(" / ")
                        add(ip, 6, "ONVIF 카메라 표준 응답" + (if (extra.isNotBlank()) " ($extra)" else ""), name.ifBlank { hw })
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun ssdp() {
        val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n".toByteArray()
        val servers = ConcurrentHashMap<String, String>()
        val locations = ConcurrentHashMap<String, String>()
        try {
            DatagramSocket().use { s ->
                net.bindSocket(s)
                val grp = InetAddress.getByName("239.255.255.250")
                repeat(2) { s.send(DatagramPacket(msg, msg.size, grp, 1900)) }
                receiveLoop(s, 3500) { ip, data ->
                    val txt = String(data, Charsets.ISO_8859_1)
                    Regex("(?im)^server:\\s*(.+)$").find(txt)?.groupValues?.get(1)?.trim()?.let { servers.putIfAbsent(ip, it) }
                    Regex("(?im)^location:\\s*(\\S+)").find(txt)?.groupValues?.get(1)?.trim()?.let { locations.putIfAbsent(ip, it) }
                }
            }
        } catch (_: Exception) {
        }
        val ips = (servers.keys + locations.keys).toSet()
        for (ip in ips.take(16)) {
            val server = servers[ip].orEmpty()
            var desc = ""
            locations[ip]?.let { loc ->
                try {
                    val c = net.openConnection(URL(loc)) as HttpURLConnection
                    c.connectTimeout = 1500; c.readTimeout = 1500
                    desc = String(readUpTo(c.inputStream, 16384), Charsets.UTF_8)
                    c.disconnect()
                } catch (_: Exception) {
                }
            }
            fun tag(t: String) = Regex("<$t>([^<]*)</$t>", RegexOption.IGNORE_CASE).find(desc)?.groupValues?.get(1)?.trim().orEmpty()
            val friendly = tag("friendlyName")
            val model = listOf(tag("manufacturer"), tag("modelName")).filter { it.isNotBlank() }.joinToString(" ")
            val hay = "$server $desc".lowercase()
            val hits = Signatures.SSDP_CAM.filter { hay.contains(it) }
            if (hits.isNotEmpty()) add(ip, 4, "UPnP 기기 정보에 카메라 흔적: ${hits.take(3).joinToString()}", friendly)
            else add(ip, 0, "UPnP 기기: ${listOf(friendly, model).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { server }.take(60)}", friendly)
        }
    }

    @Suppress("DEPRECATION")
    private fun mdns() {
        val types = listOf("_rtsp._tcp.local", "_camera._tcp.local", "_onvif._tcp.local", "_nvr._tcp.local", "_axis-video._tcp.local")
        val q = ByteArrayOutputStream().apply {
            fun u16(v: Int) { write(v shr 8 and 0xFF); write(v and 0xFF) }
            u16(0); u16(0); u16(types.size); u16(0); u16(0); u16(0)
            for (t in types) {
                t.split('.').filter { it.isNotEmpty() }.forEach { lbl -> val b = lbl.toByteArray(); write(b.size); write(b) }
                write(0)
                u16(12)       // PTR
                u16(0x8001)   // QU(유니캐스트 응답 요청) + IN
            }
        }.toByteArray()
        val grp = InetAddress.getByName("224.0.0.251")
        val labels = listOf("_rtsp" to "RTSP 스트리밍", "_camera" to "카메라", "_onvif" to "ONVIF", "_nvr" to "녹화기(NVR)", "_axis-video" to "Axis 카메라")
        val nif = lp.interfaceName?.let { try { NetworkInterface.getByName(it) } catch (_: Exception) { null } }
        val sock: DatagramSocket = try {
            MulticastSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(5353))
                if (nif != null) joinGroup(InetSocketAddress(grp, 5353), nif) else joinGroup(grp)
            }
        } catch (_: Exception) {
            try { DatagramSocket() } catch (_: Exception) { return }
        }
        try {
            try { net.bindSocket(sock) } catch (_: Exception) {}
            repeat(2) { sock.send(DatagramPacket(q, q.size, grp, 5353)) }
            receiveLoop(sock, 3500) { ip, data ->
                if (data.size < 12 || (data[2].toInt() and 0x80) == 0) return@receiveLoop // 응답 패킷만
                val txt = String(data, Charsets.ISO_8859_1)
                val hits = labels.filter { txt.contains(it.first) }
                if (hits.isNotEmpty()) add(ip, 5, "mDNS로 ${hits.joinToString { it.second }} 서비스 광고")
                Signatures.MDNS_CAM_HOST.find(txt)?.let { add(ip, 4, "카메라 이름의 기기(mDNS): ${it.value}", it.value) }
            }
        } catch (_: Exception) {
        } finally {
            try { sock.close() } catch (_: Exception) {}
        }
    }
}

class NetScanner(private val ctx: Context) {

    suspend fun run(progress: (Float, String) -> Unit): NetReport = coroutineScope {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val net = findWifiNetwork(cm)
            ?: return@coroutineScope NetReport("", emptyList(), listOf(Finding(Level.WARN, "와이파이에 먼저 연결해 주세요", "같은 와이파이에 붙은 기기만 검사할 수 있어요.")))
        val lp = cm.getLinkProperties(net)
            ?: return@coroutineScope NetReport("", emptyList(), listOf(Finding(Level.WARN, "네트워크 정보를 못 읽었어요")))
        val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address }
            ?: return@coroutineScope NetReport("", emptyList(), listOf(Finding(Level.WARN, "IPv4 주소가 없는 망이에요")))
        val self = la.address as Inet4Address
        val selfIp = self.hostAddress.orEmpty()
        val gw = lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress

        val notes = mutableListOf<Finding>()
        val usePrefix = min(30, max(la.prefixLength, 24))
        if (la.prefixLength < 24) notes += Finding(Level.INFO, "큰 네트워크(/${la.prefixLength})라 내 주변 254개 주소만 검사해요")
        val mask = -1 shl (32 - usePrefix)
        val base = ipToInt(self) and mask
        val count = 1 shl (32 - usePrefix)
        val targets = (1 until count - 1).map { intToIp(base + it) }.filter { it != selfIp }
        val subnet = "${intToIp(base)}/$usePrefix"

        val lock = wm.createMulticastLock("roomguard").apply { setReferenceCounted(false) }
        try {
            lock.acquire()
            progress(0.02f, "ONVIF·UPnP·mDNS로 카메라 찾는 중")
            val discJob = async(Dispatchers.IO) { Discovery(net, lp, selfIp).runAll() }

            val alive = ConcurrentHashMap.newKeySet<String>()
            val openPorts = ConcurrentHashMap<String, MutableList<Int>>()
            val sem = Semaphore(128)
            val ports = Signatures.CAMERA_PORTS
            val total = targets.size * ports.size
            val done = AtomicInteger()
            targets.flatMap { ip -> ports.map { p -> ip to p } }.map { (ip, p) ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        when (tcpProbe(net, ip, p, 400)) {
                            1 -> {
                                alive.add(ip)
                                openPorts.getOrPut(ip) { java.util.Collections.synchronizedList(mutableListOf<Int>()) }.add(p)
                            }
                            0 -> alive.add(ip)
                        }
                        val d = done.incrementAndGet()
                        if (d % 64 == 0 || d == total) progress(0.05f + 0.75f * d / total, "포트 검사 $d/$total")
                    }
                }
            }.awaitAll()

            progress(0.82f, "발견한 기기의 정체 확인 중")
            val disc = discJob.await()
            val ips = (openPorts.keys + disc.keys).toSet()
            val results = ips.map { ip ->
                async(Dispatchers.IO) { analyzeHost(net, ip, openPorts[ip]?.toList()?.sorted() ?: emptyList(), disc[ip], ip == gw) }
            }.awaitAll().toMutableList()
            results += alive.filter { it !in ips }.map { ip ->
                async(Dispatchers.IO) {
                    val nm = deviceName(net, ip)
                    val camName = nm.isNotBlank() && CAM_NAME.containsMatchIn(nm)
                    HostResult(
                        ip, emptyList(),
                        listOfNotNull(
                            if (ip == gw) "이 망의 공유기(게이트웨이)" else "응답은 하지만 카메라 포트는 닫힘 (폰·노트북 등)",
                            if (camName) "기기 이름에 카메라 흔적: $nm" else null,
                        ),
                        if (camName) 4 else 0, ip == gw, if (ip == gw) "공유기" else "", nm,
                    )
                }
            }.awaitAll()
            progress(1f, "완료")

            val sorted = results.sortedWith(compareByDescending<HostResult> { it.score }.thenBy { it.ip })
            val danger = sorted.count { it.level == Level.DANGER }
            val warn = sorted.count { it.level == Level.WARN }
            notes.add(
                0,
                when {
                    danger > 0 -> Finding(Level.DANGER, "카메라일 가능성이 높은 기기 ${danger}대", "아래 빨간 카드의 IP를 확인하세요. 숙소 공용 CCTV(복도·로비)일 수도 있지만, 객실 안 기기라면 즉시 숙소와 경찰(112)에 알리세요.")
                    warn > 0 -> Finding(Level.WARN, "카메라로 의심되는 기기 ${warn}대", "영상 관련 포트나 흔적이 있어요. 정체가 확실하지 않으니 렌즈 탭으로 객실을 꼭 훑어보세요.")
                    else -> Finding(Level.OK, "같은 와이파이에서 카메라로 보이는 기기 없음", "기기 ${sorted.size}대를 확인했어요.")
                },
            )
            if (alive.size <= 1 && disc.isEmpty()) {
                notes += Finding(Level.INFO, "투숙객 기기끼리 막힌 망(AP 격리)일 수 있어요", "보안상 좋은 설정이지만, 이 경우 같은 망 카메라도 안 보여요.")
            }
            notes += Finding(Level.INFO, "이 검사로 못 찾는 몰카도 있어요", "LTE 유심형이거나 별도 공유기·SD카드 녹화형은 숙소 와이파이에 안 붙어요. 와이파이 탭(주변 핫스팟)과 렌즈 탭도 함께 쓰세요.")
            NetReport(subnet, sorted, notes)
        } finally {
            try { lock.release() } catch (_: Exception) {}
        }
    }

    /** 1 = 열림, 0 = 닫힘(기기는 있음), -1 = 응답 없음 */
    private fun tcpProbe(net: Network, ip: String, port: Int, timeout: Int): Int {
        val s = Socket()
        return try {
            net.bindSocket(s)
            s.connect(InetSocketAddress(ip, port), timeout)
            1
        } catch (e: ConnectException) {
            if (e.message?.contains("refused", ignoreCase = true) == true) 0 else -1
        } catch (_: Exception) {
            -1
        } finally {
            try { s.close() } catch (_: Exception) {}
        }
    }

    private val CAM_NAME = Regex("(cam|ipc|hikvision|dahua|dvr|nvr|ezviz|reolink|tapo|imou|wyze|xmeye|yoosee|v380)", RegexOption.IGNORE_CASE)

    /** NetBIOS 노드 상태 조회(UDP 137) — 윈도우 PC·저가 카메라·NAS가 자기 이름을 알려줌 */
    private fun netbiosName(net: Network, ip: String): String? = try {
        DatagramSocket().use { s ->
            net.bindSocket(s)
            s.soTimeout = 800
            val q = ByteArray(50)
            q[0] = 0x52; q[1] = 0x47; q[5] = 1; q[12] = 0x20
            q[13] = 'C'.code.toByte(); q[14] = 'K'.code.toByte()
            for (i in 15 until 45) q[i] = 'A'.code.toByte()
            q[47] = 0x21; q[49] = 1
            s.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val p = DatagramPacket(buf, buf.size)
            s.receive(p)
            if (p.length < 57 + 18 || (buf[56].toInt() and 0xFF) == 0) null
            else String(buf, 57, 15, Charsets.US_ASCII).trim().takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) {
        null
    }

    private fun deviceName(net: Network, ip: String): String {
        netbiosName(net, ip)?.let { return it }
        return try {
            val h = InetAddress.getByName(ip).canonicalHostName
            if (h == null || h == ip) "" else h.removeSuffix(".").take(40)
        } catch (_: Exception) {
            ""
        }
    }

    private fun connect(net: Network, ip: String, port: Int): Socket {
        val s = Socket()
        net.bindSocket(s)
        s.connect(InetSocketAddress(ip, port), 900)
        s.soTimeout = 1500
        return s
    }

    private fun rtspProbe(net: Network, ip: String, port: Int): String? = try {
        connect(net, ip, port).use { s ->
            s.getOutputStream().write("OPTIONS rtsp://$ip:$port/ RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: RoomGuard\r\n\r\n".toByteArray())
            val txt = String(readUpTo(s.getInputStream(), 2048, stopAtHeaderEnd = true), Charsets.ISO_8859_1)
            if (!txt.startsWith("RTSP/")) null
            else Regex("(?im)^server:\\s*(.+)$").find(txt)?.groupValues?.get(1)?.trim().orEmpty()
        }
    } catch (_: Exception) {
        null
    }

    private class HttpInfo(val server: String, val title: String, val high: List<String>, val medium: List<String>)

    private fun httpProbe(net: Network, ip: String, port: Int): HttpInfo? = try {
        connect(net, ip, port).use { s ->
            s.getOutputStream().write("GET / HTTP/1.0\r\nHost: $ip\r\nUser-Agent: Mozilla/5.0\r\nConnection: close\r\n\r\n".toByteArray())
            val txt = String(readUpTo(s.getInputStream(), 8192), Charsets.ISO_8859_1)
            if (!txt.startsWith("HTTP/")) null
            else {
                val server = Regex("(?im)^server:\\s*(.+)$").find(txt)?.groupValues?.get(1)?.trim().orEmpty()
                val realm = Regex("(?i)realm=\"([^\"]*)\"").find(txt)?.groupValues?.get(1).orEmpty()
                val title = Regex("(?is)<title>(.*?)</title>").find(txt)?.groupValues?.get(1)?.trim()?.take(60) ?: realm
                val lower = txt.lowercase()
                HttpInfo(server, title, Signatures.HTTP_HIGH.filter { lower.contains(it) }, Signatures.HTTP_MED.filter { lower.contains(it) })
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun analyzeHost(net: Network, ip: String, ports: List<Int>, disc: DiscInfo?, isGw: Boolean): HostResult {
        var score = 0
        var title = ""
        val ev = mutableListOf<String>()
        if (isGw) ev += "이 망의 공유기(게이트웨이)"
        disc?.let { synchronized(it) { score += it.score; ev += it.evidence; title = it.name } }

        for (p in ports) when (p) {
            554, 8554, 7070, 6667 -> {
                val banner = rtspProbe(net, ip, p)
                if (banner != null) {
                    score += 6
                    ev += "RTSP 영상 스트리밍 서버($p) 응답" + (if (banner.isNotBlank()) " · $banner" else "")
                } else if (p == 554 || p == 8554) {
                    score += 3; ev += "RTSP 포트 $p 열림"
                }
            }
            37777 -> { score += 4; ev += "다후아(Dahua) 전용 포트 37777" }
            34567, 34599 -> { score += 4; ev += "중국산 DVR(XMEye) 포트 $p" }
            8000 -> { score += 2; ev += "하이크비전 SDK 포트 8000 가능성" }
            8200 -> { score += 2; ev += "하이크비전 보조 포트 8200" }
            9527 -> { score += 2; ev += "중국산 카메라 디버그 포트 9527" }
            9000 -> { score += 1; ev += "카메라 전용 포트 9000 가능성(리오링크 등)" }
            1935 -> { score += 1; ev += "RTMP 방송 포트 1935" }
        }
        var httpHit = false
        for (p in ports.filter { it == 80 || it == 8080 || it == 8899 || it == 8000 || it == 8200 || it == 5000 }) {
            val h = httpProbe(net, ip, p) ?: continue
            if (title.isBlank() && h.title.isNotBlank()) title = h.title
            if (h.high.isNotEmpty() && !httpHit) {
                httpHit = true
                score += 5; ev += "웹페이지($p)에 카메라 흔적: ${h.high.take(3).joinToString()}"
            } else if (h.medium.isNotEmpty() && !httpHit) {
                score += 1; ev += "웹페이지($p)에 영상 관련 단어: ${h.medium.take(3).joinToString()}"
            }
            if (h.server.isNotBlank()) ev += "웹서버: ${h.server.take(40)}"
        }
        // Fing식 기기 식별: NetBIOS 이름 → 역방향 DNS 이름
        val nm = deviceName(net, ip)
        if (nm.isNotBlank() && CAM_NAME.containsMatchIn(nm)) { score += 4; ev += "기기 이름에 카메라 흔적: $nm" }
        if (ev.isEmpty()) ev += "열린 포트: ${ports.joinToString()}"
        return HostResult(ip, ports, ev.distinct(), score, isGw, title.ifBlank { if (isGw) "공유기" else "" }, nm)
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 4) 블루투스 — 추적기·카메라 (AirGuard 규칙)
// ═════════════════════════════════════════════════════════════════════════════

fun classifyBle(r: BleScanResult): Triple<String, Level, String> {
    val rec = r.scanRecord ?: return Triple("알 수 없는 기기", Level.INFO, "")
    val sd = rec.serviceData ?: emptyMap()
    val su = rec.serviceUuids ?: emptyList()
    fun has(u: ParcelUuid) = sd.containsKey(u) || su.contains(u)

    rec.getManufacturerSpecificData(0x004C)?.let { m ->
        if (m.size >= 3 && m[0] == 0x12.toByte()) {
            // 애플 오프라인 찾기 패킷: 상태 바이트 4~5비트 = 기기 종류, 길이 0x19 = 주인과 오래 떨어짐
            val type = (m[2].toInt() and 0x30) shr 4
            val separated = m[1] == 0x19.toByte()
            return when (type) {
                1 -> if (separated) Triple("AirTag", Level.DANGER, "주인 폰과 떨어진 채 신호를 내는 에어태그 — 누가 숨겨둔 추적기일 수 있어요")
                else Triple("AirTag", Level.WARN, "주인 폰 근처에 있는 에어태그 (다른 사람 소지품일 수도)")
                2 -> if (separated) Triple("Find My 추적기", Level.DANGER, "주인과 떨어진 애플 Find My 호환 추적기(서드파티)")
                else Triple("Find My 추적기", Level.WARN, "애플 Find My 호환 추적기(서드파티)")
                3 -> Triple("AirPods", Level.INFO, "애플 이어폰")
                else -> Triple("애플 기기", Level.INFO, if (separated) "주인과 떨어진 애플 기기(분실 모드)" else "아이폰·맥 등")
            }
        }
        if (m.isNotEmpty() && m[0] == 0x07.toByte()) return Triple("AirPods/Beats", Level.INFO, "애플 이어폰")
        return Triple("애플 기기", Level.INFO, "아이폰·애플워치 등")
    }

    if (has(Signatures.UUID_SAMSUNG_TAG)) {
        val d = sd[Signatures.UUID_SAMSUNG_TAG]
        val state = if (d != null && d.isNotEmpty()) {
            val b = d[0].toInt()
            val b5 = (b shr 2) and 1
            val b6 = (b shr 1) and 1
            val b7 = b and 1
            when {
                b5 == 0 && b6 == 1 && b7 == 1 -> "주인과 오래 떨어짐"
                b5 == 0 && b6 == 1 && b7 == 0 -> "주인과 떨어짐"
                b5 == 0 && b6 == 0 && b7 == 1 -> "방금 떨어짐"
                else -> "주인 폰과 연결됨"
            }
        } else "상태 모름"
        val lvl = if (state.contains("떨어짐")) Level.DANGER else Level.WARN
        return Triple("갤럭시 SmartTag", lvl, "삼성 추적기 · $state")
    }
    sd[Signatures.UUID_GOOGLE_FMDN]?.let { d ->
        if (d.isNotEmpty() && (d[0].toInt() and 0xFE) == 0x40) {
            val off = (d[0].toInt() and 1) == 1
            return if (off) Triple("구글 Find Hub 추적기", Level.DANGER, "주인과 떨어진 구글 네트워크 태그")
            else Triple("구글 Find Hub 기기", Level.WARN, "구글 내 기기 찾기 네트워크 태그·기기")
        }
    }
    if (has(Signatures.UUID_TILE) || has(Signatures.UUID_TILE2)) return Triple("Tile 추적기", Level.WARN, "분실방지 태그")
    if (has(Signatures.UUID_CHIPOLO)) return Triple("Chipolo 추적기", Level.WARN, "분실방지 태그")
    if (has(Signatures.UUID_PEBBLEBEE)) return Triple("Pebblebee 추적기", Level.WARN, "분실방지 태그")
    if (has(Signatures.UUID_SAMSUNG_FMM)) return Triple("삼성 기기", Level.INFO, "갤럭시 폰·워치·버즈 등")

    val name = rec.deviceName.orEmpty()
    if (Signatures.BLE_CAM_NAME.containsMatchIn(name)) return Triple("카메라 의심 이름", Level.WARN, "이름에 카메라 관련 단어가 있어요")
    return Triple(if (name.isBlank()) "이름 없는 기기" else "일반 기기", Level.INFO, "")
}

/** 자유공간 경로손실로 와이파이 AP까지 거리 추정(m). 벽이 있으면 실제보다 멀게 나와요 */
fun wifiDistance(rssi: Int, freqMhz: Int): Double =
    10.0.pow((27.55 - 20 * log10(freqMhz.coerceAtLeast(2400).toDouble()) + abs(rssi)) / 20.0)

/** BLE 1m 기준 송신세기 -59dBm 가정 */
fun bleDistance(rssi: Int, txPower: Int = -59): Double = 10.0.pow((txPower - rssi) / 20.0)

fun fmtDist(m: Double): String = when {
    m < 1.0 -> "1m 이내"
    m < 10.0 -> "약 %.1fm".format(m)
    m < 100.0 -> "약 ${m.roundToInt()}m"
    else -> "100m 이상"
}

fun proximity(rssi: Int): String = when {
    rssi >= -55 -> "매우 가까움(~1m)"
    rssi >= -70 -> "가까움(같은 방)"
    rssi >= -85 -> "조금 떨어짐"
    else -> "멀리"
}


// ═════════════════════════════════════════════════════════════════════════════
// 5) Gemini 이미지 인식 — 사진 속 몰카 의심 지점을 바운딩 박스로
// ═════════════════════════════════════════════════════════════════════════════

/** (모델 ID, 화면 표시 이름) */
val GEMINI_MODELS = listOf(
    "gemini-3.8-flash" to "3.8 Flash · 정확",
    "gemini-3.5-flash-lite" to "3.5 Flash-Lite · 빠름",
)

class AiItem(val label: String, val risk: Level, val reason: String, val box: FloatArray?)

class AiResult(val summary: String, val items: List<AiItem>)

class GeminiClient(private val key: String, private val model: String) {

    private companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
        const val PROMPT = """너는 숙소 객실의 몰래카메라 점검을 돕는 보안 전문가야. 이 사진에서 몰래카메라가 숨어 있을 수 있는 물체나 지점을 찾아.
- 특히 볼 것: 1~3mm 크기의 작은 구멍(핀홀), 렌즈처럼 반사되는 점, 침대·욕실·샤워 공간을 정면으로 향한 물건, 화재감지기, 시계, USB 충전기·어댑터, 멀티탭, 액자, 인형, 휴지 케이스, 공기청정기, 셋톱박스, 스피커, 옷걸이·후크, 환풍기, 거울, 어울리지 않는 위치의 전자기기, 설명이 안 되는 전선.
- 위험도: 렌즈나 핀홀이 실제로 보이면 high, 숨기기 좋은 물건이 침대·욕실 쪽을 향하면 medium, 일반적으로 확인해 볼 만한 물건이면 low.
- 사진에 없는 것은 절대 지어내지 말고 최대 8개까지만. 의심할 게 없으면 items는 빈 배열로.
- label, reason, summary는 자연스러운 한국어로 짧게 써. reason에는 왜 의심스러운지와 직접 확인하는 방법(예: 플래시로 비춰 반사 확인, 손톱 거울 테스트)을 함께 적어.
- box_2d는 [ymin, xmin, ymax, xmax] 형식이고 0~1000으로 정규화한 좌표야.
- summary는 이 사진에 대한 전체 판단을 한두 문장으로."""
        const val SCHEMA = """{"type":"OBJECT","properties":{"summary":{"type":"STRING"},"items":{"type":"ARRAY","items":{"type":"OBJECT","properties":{"label":{"type":"STRING"},"risk":{"type":"STRING","enum":["high","medium","low"]},"reason":{"type":"STRING"},"box_2d":{"type":"ARRAY","items":{"type":"INTEGER"}}},"required":["label","risk","reason","box_2d"]}}},"required":["summary","items"]}"""
    }

    private fun open(url: String, method: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 90_000
        c.setRequestProperty("x-goog-api-key", key)
        c.setRequestProperty("Content-Type", "application/json")
        return c
    }

    private fun readBody(c: HttpURLConnection, code: Int): String =
        (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()

    private fun errorMessage(code: Int, body: String): String {
        val msg = try { JSONObject(body).optJSONObject("error")?.optString("message").orEmpty() } catch (_: Exception) { "" }
        return when (code) {
            400 -> if (msg.contains("API key", true)) "API 키가 올바르지 않아요. 설정에서 다시 확인해 주세요." else "요청이 거절됐어요: ${msg.take(120)}"
            401, 403 -> "이 키로는 Gemini를 쓸 수 없어요(권한·결제 설정 확인). ${msg.take(80)}"
            404 -> "모델($model)을 찾을 수 없어요. 설정에서 다른 모델을 골라 주세요."
            429 -> "사용량 한도를 넘었어요. 잠시 뒤 다시 시도해 주세요."
            in 500..599 -> "Gemini 서버가 잠시 불안정해요. 다시 시도해 주세요."
            else -> "오류 $code: ${msg.take(120)}"
        }
    }

    /** 연결 테스트: 모델 정보 조회 */
    fun ping(): String {
        val c = open(BASE + model, "GET")
        return try {
            val code = c.responseCode
            val body = readBody(c, code)
            if (code in 200..299) "연결 성공 · ${JSONObject(body).optString("displayName", model)}" else errorMessage(code, body)
        } catch (e: Exception) {
            "연결 실패: ${e.javaClass.simpleName}"
        } finally {
            c.disconnect()
        }
    }

    fun analyze(src: Bitmap): AiResult {
        val maxSide = 1280f
        val scale = min(1f, maxSide / max(src.width, src.height))
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        val jpeg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        val parts = JSONArray()
            .put(JSONObject().put("text", PROMPT))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", JSONObject(SCHEMA))
                    .put("temperature", 0.3),
            )
            .put("store", false) // 방 사진이 Google 쪽 로그에 남지 않도록 요청

        val c = open("$BASE$model:generateContent", "POST")
        try {
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = readBody(c, code)
            if (code !in 200..299) throw IOException(errorMessage(code, text))
            val root = JSONObject(text)
            val cand = root.optJSONArray("candidates")?.optJSONObject(0)
                ?: throw IOException("응답이 비어 있어요" + (root.optJSONObject("promptFeedback")?.optString("blockReason")?.let { " ($it)" } ?: ""))
            val ps = cand.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            val out = (0 until ps.length())
                .mapNotNull { ps.optJSONObject(it) }
                .filter { !it.optBoolean("thought", false) }
                .joinToString("") { it.optString("text") }
                .trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val json = JSONObject(out)
            val arr = json.optJSONArray("items") ?: JSONArray()
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val b = o.optJSONArray("box_2d")
                val box = if (b != null && b.length() == 4) FloatArray(4) { (b.optDouble(it, 0.0) / 1000.0).toFloat().coerceIn(0f, 1f) } else null
                val risk = when (o.optString("risk")) { "high" -> Level.DANGER; "medium" -> Level.WARN; else -> Level.INFO }
                AiItem(o.optString("label"), risk, o.optString("reason"), box)
            }.sortedByDescending { it.risk.ordinal }
            return AiResult(json.optString("summary"), items)
        } finally {
            c.disconnect()
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// UI — 다크 퍼스트 · 글래스모피즘 2.0 · 오로라 배경 · 네온 HUD
// ═════════════════════════════════════════════════════════════════════════════

object RG {
    val Bg = Color(0xFF05070D)
    val Text = Color(0xFFEAF2FF)
    val Sub = Color(0xFF8A97B0)
    val Dim = Color(0xFF6B7891) // 작은 글씨도 배경 대비 4.5:1 이상
    val Cyan = Color(0xFF00E5FF)
    val Violet = Color(0xFF7C4DFF)
    val Line = Color(0x1FFFFFFF)
    val BtnStart = Color(0xFF00B8D4)
    val BtnEnd = Color(0xFF6A3DFF)
}

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
    Font(R.font.pretendard_black, FontWeight.Black),
)

val Mono = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** 한국어는 어절 단위로 줄바꿈(Android 13+), 숫자는 고정폭(tnum) */
val KoreanLineBreak = LineBreak(
    strategy = LineBreak.Strategy.HighQuality,
    strictness = LineBreak.Strictness.Normal,
    wordBreak = LineBreak.WordBreak.Phrase,
)

val BaseText = TextStyle(
    fontFamily = Pretendard,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.2).sp,
    lineBreak = KoreanLineBreak,
)

val NumStyle = TextStyle(fontFeatureSettings = "tnum")

val LocalRequestPerms = staticCompositionLocalOf<() -> Unit> { {} }

enum class Glyph { HOME, LENS, WIFI, NET, BLE, CHECK, GEAR, SPARK, HISTORY, MAGNET, HELP, IR }

@Composable
fun RoomGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RG.Cyan,
            onPrimary = Color(0xFF00141A),
            secondary = RG.Violet,
            background = RG.Bg,
            surface = RG.Bg,
            surfaceContainer = Color(0xFF0B0F18),
            onBackground = RG.Text,
            onSurface = RG.Text,
            outline = RG.Line,
        ),
        typography = Typography(
            bodyLarge = BaseText,
            bodyMedium = BaseText.copy(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = BaseText.copy(fontSize = 12.sp, lineHeight = 17.sp),
            labelLarge = BaseText.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = BaseText.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides RG.Text, content = content)
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val vm: RoomGuardViewModel = viewModel()
    var permTick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val request = { launcher.launch(requiredPermissions()) }
    LaunchedEffect(Unit) {
        if (requiredPermissions().any { !ctx.hasPerm(it) }) launcher.launch(requiredPermissions())
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0 && !vm.showGuide) { tab = 0 }
    BackHandler(enabled = vm.showGuide) { vm.closeGuide() }

    CompositionLocalProvider(LocalRequestPerms provides request) {
        Box(Modifier.fillMaxSize()) {
            AuroraBackground()
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(280, delayMillis = 60)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 12 * dir }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { -it / 16 * dir })
                    },
                    label = "tab",
                ) { t ->
                    key(permTick) {
                        when (t) {
                            0 -> HomeScreen(vm) { tab = it }
                            1 -> LensScreen(vm, onOpenSettings = { tab = 7 }) { tab = 0 }
                            2 -> WifiScreen(vm)
                            3 -> NetworkScreen(vm)
                            4 -> BleScreen(vm)
                            5 -> ChecklistScreen(vm)
                            6 -> HistoryScreen(vm) { tab = 0 }
                            else -> SettingsScreen(vm) { tab = 0 }
                        }
                    }
                }
            }
            FloatingNav(if (tab > 5) 0 else tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
            AnimatedVisibility(vm.showGuide, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
                GuideScreen { vm.closeGuide() }
            }
        }
    }
}

// ── 배경 · 공통 컴포넌트 ───────────────────────────────────────────────────

@Composable
fun AuroraBackground() {
    val t = rememberInfiniteTransition(label = "aurora")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(RG.Bg)
        val w = size.width
        val h = size.height
        val c1 = Offset(w * (0.1f + 0.6f * a), h * (0.08f + 0.06f * b))
        val c2 = Offset(w * (0.9f - 0.5f * b), h * (0.45f + 0.15f * a))
        val c3 = Offset(w * (0.3f + 0.3f * b), h * 0.95f)
        drawCircle(Brush.radialGradient(listOf(RG.Cyan.copy(alpha = 0.20f), Color.Transparent), center = c1, radius = w * 0.85f), radius = w * 0.85f, center = c1)
        drawCircle(Brush.radialGradient(listOf(RG.Violet.copy(alpha = 0.18f), Color.Transparent), center = c2, radius = w * 0.8f), radius = w * 0.8f, center = c2)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF00FFA3).copy(alpha = 0.07f), Color.Transparent), center = c3, radius = w * 0.7f), radius = w * 0.7f, center = c3)
        val step = 28.dp.toPx()
        var x = 0f
        while (x < w) { drawLine(Color(0x07FFFFFF), Offset(x, 0f), Offset(x, h), 1f); x += step }
        var y = 0f
        while (y < h) { drawLine(Color(0x07FFFFFF), Offset(0f, y), Offset(w, y), 1f); y += step }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    glow: Color? = null,
    corner: Dp = 24.dp,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.98f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "card")
    var m = modifier.graphicsLayer { scaleX = sc; scaleY = sc }
    // 반투명 유리 위에 elevation 그림자를 쓰면 안쪽에 어두운 사각형이 비쳐서, 바깥 후광을 직접 그린다
    if (glow != null) m = m.drawBehind {
        val cr = corner.toPx()
        for (i in 1..7) {
            val g = i * 2.5f.dp.toPx()
            drawRoundRect(
                glow.copy(alpha = 0.055f * (8 - i) / 7f),
                topLeft = Offset(-g, -g + 2.dp.toPx()),
                size = GSize(size.width + g * 2, size.height + g * 2),
                cornerRadius = CornerRadius(cr + g),
            )
        }
    }
    m = m.clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0x1CFFFFFF), Color(0x08FFFFFF))))
        .drawWithContent {
            drawContent()
            // 유리 윗면 하이라이트
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, Color(0x55FFFFFF), Color.Transparent)),
                Offset(size.width * 0.1f, 0.75f), Offset(size.width * 0.9f, 0.75f), 1.5f,
            )
        }
        .border(
            1.dp,
            Brush.linearGradient(listOf(Color(0x40FFFFFF), Color(0x0AFFFFFF), (glow ?: Color.White).copy(alpha = 0.28f))),
            shape,
        )
    if (onClick != null) m = m.clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun NeonButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    icon: Glyph? = null,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed && enabled) 0.96f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "btn")
    val bg = if (secondary) Brush.linearGradient(listOf(Color(0x1AFFFFFF), Color(0x0AFFFFFF)))
    else Brush.linearGradient(listOf(RG.BtnStart, RG.BtnEnd))
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer { scaleX = sc; scaleY = sc }
            .height(if (secondary) 48.dp else 56.dp)
            .then(if (!secondary && enabled) Modifier.shadow(if (pressed) 10.dp else 22.dp, shape, ambientColor = RG.Cyan, spotColor = RG.Cyan) else Modifier)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (secondary) Color(0x33FFFFFF) else Color(0x70FFFFFF), shape)
            .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                GlyphIcon(icon, Color.White, 18.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text, color = Color.White, fontWeight = if (secondary) FontWeight.SemiBold else FontWeight.Bold,
                fontSize = if (secondary) 14.sp else 16.sp, maxLines = 1, style = LocalTextStyle.current.merge(NumStyle),
            )
        }
    }
}

@Composable
fun NeonProgress(progress: Float?, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "prog")
    val x by t.animateFloat(-0.4f, 1.0f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "x")
    val anim by animateFloatAsState(progress ?: 0f, label = "p")
    Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color(0x1AFFFFFF), cornerRadius = r)
        val brush = Brush.horizontalGradient(listOf(RG.Cyan, RG.Violet))
        if (progress == null) {
            drawRoundRect(brush, topLeft = Offset(size.width * x, 0f), size = GSize(size.width * 0.4f, size.height), cornerRadius = r)
        } else {
            drawRoundRect(brush, size = GSize(size.width * anim.coerceIn(0f, 1f), size.height), cornerRadius = r)
        }
    }
}

@Composable
fun ScreenHeader(kicker: String, title: String, sub: String) {
    Column(Modifier.padding(top = 14.dp, bottom = 16.dp)) {
        Text(kicker, fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 4.dp))
        Text(sub, fontSize = 14.sp, color = RG.Sub, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun IconPill(g: Glyph, text: String?, desc: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(50))
            .clickable(role = Role.Button, onClickLabel = desc) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .padding(horizontal = if (text == null) 10.dp else 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(g, RG.Text, 18.dp)
        if (text != null) {
            Spacer(Modifier.width(6.dp))
            Text(text, fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Dim, fontFamily = Mono, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(top = 18.dp, bottom = 8.dp))
}

@Composable
fun LevelChip(level: Level) {
    val c = level.color()
    Text(
        level.label(),
        color = c,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.14f))
            .border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
fun StatusDot(color: Color) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Canvas(Modifier.size(14.dp)) {
        drawCircle(color.copy(alpha = 0.28f * a), size.minDimension / 2f)
        drawCircle(color, size.minDimension / 4.5f)
    }
}

@Composable
fun SignalBars(rssi: Int, color: Color) {
    val n = when { rssi >= -55 -> 4; rssi >= -67 -> 3; rssi >= -80 -> 2; else -> 1 }
    Canvas(Modifier.size(width = 22.dp, height = 16.dp)) {
        val bw = size.width / 4f
        for (i in 0 until 4) {
            val bh = size.height * (i + 1) / 4f
            drawRoundRect(
                if (i < n) color else Color(0x26FFFFFF),
                topLeft = Offset(i * bw + bw * 0.15f, size.height - bh),
                size = GSize(bw * 0.7f, bh),
                cornerRadius = CornerRadius(2f),
            )
        }
    }
}

/** 외부 아이콘 라이브러리 없이 직접 그린 라인 아이콘 */
@Composable
fun GlyphIcon(g: Glyph, color: Color, size: Dp = 24.dp, desc: String? = null) {
    val sem = if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier.clearAndSetSemantics { }
    Canvas(Modifier.size(size).then(sem)) {
        val s = this.size.minDimension
        val st = Stroke(width = s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        when (g) {
            Glyph.HOME -> {
                val shield = Path().apply {
                    moveTo(0.5f * s, 0.08f * s); lineTo(0.86f * s, 0.22f * s); lineTo(0.86f * s, 0.5f * s)
                    cubicTo(0.86f * s, 0.74f * s, 0.68f * s, 0.88f * s, 0.5f * s, 0.94f * s)
                    cubicTo(0.32f * s, 0.88f * s, 0.14f * s, 0.74f * s, 0.14f * s, 0.5f * s)
                    lineTo(0.14f * s, 0.22f * s); close()
                }
                drawPath(shield, color, style = st)
                val ck = Path().apply { moveTo(0.34f * s, 0.5f * s); lineTo(0.46f * s, 0.62f * s); lineTo(0.67f * s, 0.4f * s) }
                drawPath(ck, color, style = st)
            }
            Glyph.LENS -> {
                drawCircle(color, 0.40f * s, center, style = st)
                drawCircle(color, 0.18f * s, center, style = st)
                drawCircle(color, 0.05f * s, p(0.42f, 0.42f))
            }
            Glyph.WIFI -> {
                for (i in 0..2) {
                    val r = (0.18f + i * 0.16f) * s
                    drawArc(
                        color = color, startAngle = 225f, sweepAngle = 90f, useCenter = false,
                        topLeft = Offset(0.5f * s - r, 0.8f * s - r), size = GSize(2 * r, 2 * r), style = st,
                    )
                }
                drawCircle(color, 0.06f * s, p(0.5f, 0.8f))
            }
            Glyph.NET -> {
                val a = p(0.5f, 0.2f); val b = p(0.2f, 0.78f); val c = p(0.8f, 0.78f)
                drawLine(color, a, b, st.width, cap = StrokeCap.Round)
                drawLine(color, a, c, st.width, cap = StrokeCap.Round)
                drawLine(color, b, c, st.width, cap = StrokeCap.Round)
                listOf(a, b, c).forEach { drawCircle(color, 0.11f * s, it) }
            }
            Glyph.BLE -> {
                val rune = Path().apply {
                    moveTo(0.3f * s, 0.32f * s); lineTo(0.7f * s, 0.68f * s); lineTo(0.5f * s, 0.88f * s)
                    lineTo(0.5f * s, 0.12f * s); lineTo(0.7f * s, 0.32f * s); lineTo(0.3f * s, 0.68f * s)
                }
                drawPath(rune, color, style = st)
            }
            Glyph.CHECK -> {
                drawRoundRect(color, topLeft = p(0.18f, 0.1f), size = GSize(0.64f * s, 0.8f * s), cornerRadius = CornerRadius(0.12f * s), style = st)
                for (row in 0..1) {
                    val y = 0.36f + row * 0.28f
                    val ck = Path().apply { moveTo(0.3f * s, y * s); lineTo(0.36f * s, (y + 0.06f) * s); lineTo(0.46f * s, (y - 0.06f) * s) }
                    drawPath(ck, color, style = st)
                    drawLine(color, p(0.55f, y), p(0.7f, y), st.width, cap = StrokeCap.Round)
                }
            }
            Glyph.GEAR -> {
                drawCircle(color, 0.14f * s, center, style = st)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val ca = cos(a).toFloat()
                    val sa = sin(a).toFloat()
                    drawLine(color, Offset(center.x + 0.27f * s * ca, center.y + 0.27f * s * sa), Offset(center.x + 0.40f * s * ca, center.y + 0.40f * s * sa), st.width * 1.3f, cap = StrokeCap.Round)
                }
                drawCircle(color, 0.28f * s, center, style = st)
            }
            Glyph.SPARK -> {
                fun star(cx: Float, cy: Float, r: Float) = Path().apply {
                    moveTo(cx * s, (cy - r) * s)
                    quadraticTo(cx * s, cy * s, (cx + r) * s, cy * s)
                    quadraticTo(cx * s, cy * s, cx * s, (cy + r) * s)
                    quadraticTo(cx * s, cy * s, (cx - r) * s, cy * s)
                    quadraticTo(cx * s, cy * s, cx * s, (cy - r) * s)
                    close()
                }
                drawPath(star(0.42f, 0.55f, 0.34f), color)
                drawPath(star(0.78f, 0.22f, 0.15f), color)
            }
            Glyph.MAGNET -> {
                val u = Path().apply {
                    moveTo(0.22f * s, 0.14f * s); lineTo(0.22f * s, 0.52f * s)
                    cubicTo(0.22f * s, 0.98f * s, 0.78f * s, 0.98f * s, 0.78f * s, 0.52f * s)
                    lineTo(0.78f * s, 0.14f * s)
                }
                drawPath(u, color, style = st)
                drawLine(color, p(0.12f, 0.3f), p(0.32f, 0.3f), st.width, cap = StrokeCap.Round)
                drawLine(color, p(0.68f, 0.3f), p(0.88f, 0.3f), st.width, cap = StrokeCap.Round)
            }
            Glyph.HELP -> {
                drawCircle(color, 0.42f * s, center, style = st)
                val q = Path().apply {
                    moveTo(0.38f * s, 0.38f * s)
                    cubicTo(0.38f * s, 0.24f * s, 0.62f * s, 0.24f * s, 0.62f * s, 0.38f * s)
                    cubicTo(0.62f * s, 0.48f * s, 0.5f * s, 0.48f * s, 0.5f * s, 0.6f * s)
                }
                drawPath(q, color, style = st)
                drawCircle(color, 0.05f * s, p(0.5f, 0.73f))
            }
            Glyph.IR -> {
                drawCircle(color, 0.12f * s, center)
                for (k in 1..2) {
                    val r = (0.12f + k * 0.14f) * s
                    drawArc(color = color, startAngle = -45f, sweepAngle = 90f, useCenter = false, topLeft = Offset(center.x - r, center.y - r), size = GSize(2 * r, 2 * r), style = st)
                    drawArc(color = color, startAngle = 135f, sweepAngle = 90f, useCenter = false, topLeft = Offset(center.x - r, center.y - r), size = GSize(2 * r, 2 * r), style = st)
                }
            }
            Glyph.HISTORY -> {
                drawArc(color = color, startAngle = -60f, sweepAngle = 300f, useCenter = false, topLeft = p(0.12f, 0.12f), size = GSize(0.76f * s, 0.76f * s), style = st)
                val hand = Path().apply { moveTo(0.5f * s, 0.3f * s); lineTo(0.5f * s, 0.5f * s); lineTo(0.64f * s, 0.6f * s) }
                drawPath(hand, color, style = st)
                val tip = Path().apply { moveTo(0.83f * s, 0.12f * s); lineTo(0.84f * s, 0.32f * s); lineTo(0.66f * s, 0.27f * s) }
                drawPath(tip, color, style = st)
            }
        }
    }
}

@Composable
fun FloatingNav(tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(
        Glyph.HOME to "홈", Glyph.LENS to "렌즈", Glyph.WIFI to "와이파이",
        Glyph.NET to "기기", Glyph.BLE to "블루투스", Glyph.CHECK to "점검",
    )
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xEE111827), Color(0xF20A0F18))))
            .border(1.dp, Brush.linearGradient(listOf(Color(0x40FFFFFF), Color(0x0DFFFFFF))), shape)
            .padding(6.dp),
    ) {
        items.forEachIndexed { i, (g, label) ->
            val sel = i == tab
            val k by animateFloatAsState(if (sel) 1f else 0f, tween(250), label = "nav$i")
            val col = if (sel) RG.Cyan else RG.Sub
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(RG.Cyan.copy(alpha = 0.13f * k))
                    .selectable(selected = sel, role = Role.Tab) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTab(i)
                    }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val lift by animateFloatAsState(if (sel) -2f else 0f, spring(dampingRatio = 0.5f), label = "lift$i")
                Box(Modifier.graphicsLayer { translationY = lift * density }) { GlyphIcon(g, col, 22.dp) }
                Text(label, fontSize = 10.sp, color = col, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
fun FindingCard(f: Finding) {
    val c = f.level.color()
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), glow = if (f.level == Level.DANGER) c else null, padding = 14.dp) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.2f)))),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelChip(f.level)
                    Spacer(Modifier.width(8.dp))
                    Text(f.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
                }
                if (f.detail.isNotBlank()) {
                    Text(f.detail, fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
    }
}

@Composable
fun PermissionNeeded(what: String) {
    val ctx = LocalContext.current
    val request = LocalRequestPerms.current
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        GlassCard(Modifier.fillMaxWidth(), glow = RG.Violet, padding = 22.dp) {
            Text("PERMISSION", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono)
            Text("$what 권한이 필요해요", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Text("권한을 허용해야 이 검사를 할 수 있어요. 한 번 거절했다면 앱 설정에서 직접 켜 주세요.", color = RG.Sub, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 12.dp))
            NeonButton("권한 허용", Modifier.fillMaxWidth(), onClick = request)
            Spacer(Modifier.height(10.dp))
            NeonButton("앱 설정 열기", Modifier.fillMaxWidth(), secondary = true) {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

@Composable
fun GlassSegmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    Row(modifier.clip(shape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x22FFFFFF), shape).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(
                        if (sel) Brush.linearGradient(listOf(RG.BtnStart, RG.BtnEnd))
                        else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(i)
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) Color.White else RG.Sub)
            }
        }
    }
}

// ── 0) 홈 대시보드 ────────────────────────────────────────────────────────

@Composable
fun ScoreRing(score: Int?, scanning: Boolean, progress: Float, label: String, modifier: Modifier = Modifier) {
    val anim by animateFloatAsState((score ?: 0) / 100f, tween(1400, easing = FastOutSlowInEasing), label = "score")
    val t = rememberInfiniteTransition(label = "ring")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "sweep")
    val idle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "idle")
    val pulse by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse")
    val color = when {
        scanning || score == null -> RG.Cyan
        score >= 85 -> Level.OK.color()
        score >= 60 -> Level.WARN.color()
        else -> Level.DANGER.color()
    }
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension
            val c = center
            val r = s * 0.39f
            val sw = s * 0.045f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.20f * pulse), Color.Transparent), center = c, radius = s * 0.5f), radius = s * 0.5f, center = c)
            // 바깥 눈금
            rotate(idle, c) {
                for (i in 0 until 72) {
                    val ang = Math.toRadians(i * 5.0)
                    val major = i % 6 == 0
                    val r1 = s * 0.485f
                    val r2 = if (major) s * 0.455f else s * 0.47f
                    val ca = cos(ang).toFloat()
                    val sa = sin(ang).toFloat()
                    drawLine(
                        if (major) color.copy(alpha = 0.55f) else Color(0x30FFFFFF),
                        Offset(c.x + r1 * ca, c.y + r1 * sa), Offset(c.x + r2 * ca, c.y + r2 * sa),
                        if (major) 3f else 1.5f,
                    )
                }
            }
            drawCircle(Color(0x14FFFFFF), r, c, style = Stroke(sw))
            val tl = Offset(c.x - r, c.y - r)
            val sz = GSize(2 * r, 2 * r)
            if (scanning) {
                // 레이더 스윕
                rotate(sweep, c) {
                    val rr = r * 0.9f
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, RG.Cyan.copy(alpha = 0.35f)), center = c),
                        startAngle = 0f, sweepAngle = 360f, useCenter = true,
                        topLeft = Offset(c.x - rr, c.y - rr), size = GSize(2 * rr, 2 * rr),
                    )
                    drawLine(RG.Cyan.copy(alpha = 0.9f), c, Offset(c.x + rr, c.y), 2.5f)
                }
                drawArc(
                    Brush.sweepGradient(listOf(RG.Cyan, RG.Violet, RG.Cyan), center = c),
                    startAngle = -90f, sweepAngle = 360f * progress.coerceIn(0.02f, 1f), useCenter = false,
                    topLeft = tl, size = sz, style = Stroke(sw, cap = StrokeCap.Round),
                )
            } else if (score != null) {
                drawArc(
                    Brush.sweepGradient(listOf(color.copy(alpha = 0.35f), color, color.copy(alpha = 0.35f)), center = c),
                    startAngle = -90f, sweepAngle = 360f * anim, useCenter = false,
                    topLeft = tl, size = sz, style = Stroke(sw, cap = StrokeCap.Round),
                )
            } else {
                rotate(idle * 2, c) {
                    drawArc(
                        RG.Cyan.copy(alpha = 0.5f), startAngle = 0f, sweepAngle = 60f, useCenter = false,
                        topLeft = tl, size = sz, style = Stroke(sw, cap = StrokeCap.Round),
                    )
                }
            }
            drawCircle(Color(0x12FFFFFF), r * 0.78f, c, style = Stroke(1.5f))
            drawCircle(Color(0x0BFFFFFF), r * 0.56f, c, style = Stroke(1f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (scanning) "${(progress * 100).toInt()}" else if (score == null) "--" else "${(anim * 100).roundToInt()}",
                fontSize = 68.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp, lineHeight = 72.sp,
                style = LocalTextStyle.current.merge(NumStyle),
            )
            val en = label.substringBefore(" · ")
            val ko = label.substringAfter(" · ", "")
            Text(en, fontSize = 12.sp, color = color, letterSpacing = 4.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
            if (ko.isNotBlank()) Text(ko, fontSize = 13.sp, color = color.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
fun BentoTile(
    glyph: Glyph, title: String, value: String, sub: String, level: Level?,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val accent = level?.color() ?: RG.Cyan
    GlassCard(modifier, glow = if (level == Level.DANGER) accent else null, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(glyph, accent, 20.dp) }
            Spacer(Modifier.weight(1f))
            if (level != null) StatusDot(accent)
        }
        Text(
            value, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1,
            style = LocalTextStyle.current.merge(NumStyle), modifier = Modifier.padding(top = 14.dp),
        )
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
        Text(sub, fontSize = 12.sp, color = RG.Sub, maxLines = 2, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

fun worst(levels: List<Level>): Level? = levels.maxByOrNull { it.ordinal }

@Composable
fun HomeScreen(vm: RoomGuardViewModel, go: (Int) -> Unit) {
    val score = vm.score
    val scanning = vm.fullBusy
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current
    LaunchedEffect(vm.fullDone) {
        if (vm.fullDone) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if ((vm.score ?: 100) < 60) vibrate(ctx)
        }
    }
    val label = when {
        scanning -> "SCANNING · 검사 중"
        score == null -> "READY · 점검 전"
        score >= 85 -> "SECURE · 안전"
        score >= 60 -> "CAUTION · 주의"
        else -> "THREAT · 위험"
    }
    val headline = when {
        scanning -> "와이파이, 같은 망 기기, 블루투스를 동시에 훑고 있어요. 20초 정도 걸려요."
        score == null -> "숙소에 들어오면 전체 자동 점검을 먼저 누르고, 마지막에 렌즈 스윕으로 마무리하세요."
        score >= 85 -> if (vm.lensUsed) "큰 위험 신호가 없어요. 편하게 쉬어도 좋아요." else "네트워크 쪽은 깨끗해요. 와이파이에 안 붙는 몰카도 있으니 렌즈 스윕까지 해 주세요."
        score >= 60 -> "확인이 필요한 항목이 있어요. 주황색 카드를 눌러 내용을 확인해 보세요."
        else -> "위험 신호가 발견됐어요. 빨간 카드를 열어 위치를 확인하고, 객실 안이라면 숙소와 112에 알리세요."
    }

    val w = vm.wifiReport
    val n = vm.netReport
    val wifiLevel = w?.let { worst(it.findings.map { f -> f.level }.filter { l -> l != Level.INFO }) ?: Level.OK }
    val netHosts = n?.hosts?.filter { !vm.isMine("net:${it.ip}") } ?: emptyList()
    val netSus = netHosts.count { it.level >= Level.WARN }
    val netLevel = n?.let { worst(netHosts.map { h -> h.level }.filter { l -> l != Level.INFO }) ?: Level.OK }
    val bleMine = vm.bleDevices.filter { !vm.isMine("ble:${it.addr}") }
    val bleSus = bleMine.count { it.level >= Level.WARN }
    val bleLevel = if (!vm.bleDone) null else worst(bleMine.map { it.level }.filter { it != Level.INFO }) ?: Level.OK
    val lensLevel = if (!vm.lensUsed) null else if (vm.lensRecords > 0) Level.DANGER else Level.OK
    val checked = vm.checks.values.count { it }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 120.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.HOME, RG.Cyan, 22.dp)
                Spacer(Modifier.width(8.dp))
                Text("ROOMGUARD", fontFamily = Mono, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                IconPill(Glyph.HELP, null, "사용 방법") { vm.openGuide() }
                Spacer(Modifier.width(8.dp))
                IconPill(Glyph.HISTORY, "${vm.history.size}", "점검 기록") { go(6) }
                Spacer(Modifier.width(8.dp))
                IconPill(Glyph.GEAR, null, "설정") { go(7) }
            }
        }
        item {
            ScoreRing(score, scanning, vm.fullProgress, label, Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 12.dp))
        }
        item {
            Text(headline, fontSize = 15.sp, lineHeight = 22.sp, color = RG.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        }
        item {
            Column(Modifier.padding(top = 18.dp)) {
                NeonButton(
                    if (scanning) "점검 중… ${(vm.fullProgress * 100).toInt()}%" else "원스톱 점검 시작",
                    Modifier.fillMaxWidth(), enabled = !scanning,
                ) {
                    vm.startOneStop()
                    go(1)
                }
                if (scanning) NeonProgress(vm.fullProgress, Modifier.padding(top = 12.dp))
                if (!scanning) {
                    Text(
                        "자동 검사(와이파이·같은 망·블루투스)를 돌리는 동안 구역별로 렌즈 스윕을 안내하고, 끝나면 리포트를 저장해요.",
                        fontSize = 12.sp, color = RG.Dim, lineHeight = 17.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeonButton("자동 검사만", Modifier.weight(1f), secondary = true) { vm.runFullScan() }
                        var saved by remember { mutableStateOf(false) }
                        NeonButton(if (saved) "저장됨" else "결과 저장", Modifier.weight(1f), enabled = score != null && !saved, secondary = true) {
                            saved = vm.saveReport()
                        }
                    }
                }
            }
        }
        item { SectionLabel("MODULES") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoTile(
                    Glyph.LENS, "렌즈 스윕",
                    if (!vm.lensUsed) "미실시" else "의심 ${vm.lensRecords}건",
                    "플래시 깜빡임으로 렌즈 반사를 찾아요. 와이파이에 안 붙는 몰카까지 잡는 핵심 검사예요.",
                    lensLevel, Modifier.fillMaxWidth(),
                ) { go(1) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BentoTile(
                        Glyph.WIFI, "와이파이",
                        if (vm.wifiBusy) "검사 중" else w?.security ?: "—",
                        w?.findings?.firstOrNull()?.title ?: "암호화·가짜 AP·변조",
                        wifiLevel, Modifier.weight(1f),
                    ) { go(2) }
                    BentoTile(
                        Glyph.NET, "같은 망 기기",
                        if (vm.netBusy) "${(vm.netProgress * 100).toInt()}%" else n?.let { "${it.hosts.size}대" } ?: "—",
                        if (n == null) "IP 카메라 탐지" else if (netSus > 0) "의심 ${netSus}대" else "카메라 없음",
                        netLevel, Modifier.weight(1f),
                    ) { go(3) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BentoTile(
                        Glyph.BLE, "블루투스",
                        if (vm.bleBusy) "${(vm.bleProgress * 100).toInt()}%" else if (vm.bleDone) "${vm.bleDevices.size}개" else "—",
                        if (!vm.bleDone) "추적기·카메라 기기" else if (bleSus > 0) "주의 ${bleSus}개" else "추적기 없음",
                        bleLevel, Modifier.weight(1f),
                    ) { go(4) }
                    BentoTile(
                        Glyph.CHECK, "직접 점검",
                        "$checked/${CHECKLIST.size}",
                        "숨기기 쉬운 곳 체크리스트",
                        if (checked == CHECKLIST.size) Level.OK else null, Modifier.weight(1f),
                    ) { go(5) }
                }
            }
        }
        item {
            Text(
                "모든 검사는 폰 안에서만 처리되고, 어디에도 전송되지 않아요.",
                fontSize = 12.sp, color = RG.Dim, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
        }
    }
}

// ── 1) 렌즈 화면 ─────────────────────────────────────────────────────────

@Composable
fun LensScreen(vm: RoomGuardViewModel, onOpenSettings: () -> Unit, onGuideDone: () -> Unit) {
    val ctx = LocalContext.current
    if (!ctx.hasPerm(Manifest.permission.CAMERA)) { PermissionNeeded("카메라"); return }

    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 렌즈 반사, 1 적외선, 2 AI 분석
    val irMode = mode == 1
    val aiMode = mode == 2
    var irBack by rememberSaveable { mutableStateOf(false) } // 적외선 모드에서 후면 카메라 사용
    val useFront = irMode && !irBack
    var showRemote by remember { mutableStateOf(false) }
    val modeNow by rememberUpdatedState(mode)
    var aiSel by remember { mutableIntStateOf(-1) }
    val phase = remember { TorchPhase() }
    val motion = remember { MotionGate() }
    var frame by remember { mutableStateOf(LensFrame(emptyList(), 0.75f, "카메라 준비 중…")) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val suspects = remember { mutableStateListOf<Int>() }
    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val tone = remember { try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80) } catch (_: Exception) { null } }

    val t = rememberInfiniteTransition(label = "hud")
    val scanY by t.animateFloat(0.05f, 0.95f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse), label = "scan")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "pulse")

    // 가장 먼저 선언 → 가장 나중에 정리됨 (카메라 해제 후 executor 종료)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val sm = ctx.getSystemService(SensorManager::class.java)
        sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sm.registerListener(motion, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose {
            view.keepScreenOn = false
            sm?.unregisterListener(motion)
            tone?.release()
            executor.shutdown()
        }
    }

    DisposableEffect(irMode, useFront) {
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        var disposed = false
        suspects.clear()
        val main = ContextCompat.getMainExecutor(ctx)
        future.addListener({
            if (disposed) return@addListener
            val p = future.get()
            provider = p
            val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val ratio43 = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()
            val preview = Preview.Builder().setResolutionSelector(ratio43).build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val small = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
            val a = ImageAnalysis.Builder()
                .setResolutionSelector(small)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            a.setAnalyzer(executor, LensAnalyzer(phase, motion, irMode, useFront) { f ->
                main.execute {
                    if (disposed) return@execute
                    frame = f
                    if (modeNow == 2) return@execute
                    val fresh = f.spots.filter { it.state == SpotState.SUSPECT && it.id !in suspects }.map { it.id }
                    if (fresh.isNotEmpty()) {
                        suspects.addAll(fresh)
                        vm.lensRecords = suspects.size
                        try { tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250) } catch (_: Exception) {}
                        vibrate(ctx)
                    }
                }
            })
            analysis = a
            try {
                p.unbindAll()
                camera = p.bindToLifecycle(owner, selector, preview, a)
                vm.lensUsed = true
            } catch (e: Exception) {
                frame = frame.copy(status = "카메라를 열 수 없어요: ${e.message}")
            }
        }, main)
        onDispose {
            disposed = true
            try { camera?.cameraControl?.enableTorch(false) } catch (_: Exception) {}
            analysis?.clearAnalyzer()
            provider?.unbindAll()
            camera = null
        }
    }

    // 노출 낮추기(반사점만 도드라지게) + 플래시 깜빡임
    LaunchedEffect(camera, irMode, aiMode) {
        val cam = camera ?: return@LaunchedEffect
        val es = cam.cameraInfo.exposureState
        if (es.isExposureCompensationSupported) {
            val idx = if (irMode || aiMode) 0 else (es.exposureCompensationRange.lower * 2) / 3
            try { cam.cameraControl.setExposureCompensationIndex(idx) } catch (_: Exception) {}
        }
        if (irMode || aiMode || !cam.cameraInfo.hasFlashUnit()) {
            phase.cycling = false
            try { cam.cameraControl.enableTorch(false) } catch (_: Exception) {}
            return@LaunchedEffect
        }
        phase.cycling = true
        try {
            while (isActive) {
                phase.on = true; phase.changedAt = SystemClock.elapsedRealtime()
                cam.cameraControl.enableTorch(true)
                delay(1100)
                phase.on = false; phase.changedAt = SystemClock.elapsedRealtime()
                cam.cameraControl.enableTorch(false)
                delay(550)
            }
        } finally {
            phase.cycling = false
        }
    }

    val suspectNow = frame.spots.count { it.state == SpotState.SUSPECT }
    val checking = frame.spots.count { it.state == SpotState.CHECKING }
    val lights = frame.spots.count { it.state == SpotState.LIGHT }
    val hudColor = if (suspectNow > 0) Level.DANGER.color() else RG.Cyan

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("LENS SWEEP", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                Text("렌즈 탐지", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            if (!aiMode) IconPill(Glyph.HISTORY, "${suspects.size}", "렌즈 의심 기록 초기화") { suspects.clear(); vm.lensRecords = 0 }
        }
        val g = vm.guideStep
        if (g != null) {
            val z = ZONES[g]
            GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), glow = RG.Violet, padding = 14.dp, corner = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("STEP ${g + 1}/${ZONES.size}", fontSize = 11.sp, letterSpacing = 2.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(z.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (vm.fullBusy) Text("자동 검사 ${(vm.fullProgress * 100).toInt()}%", fontSize = 11.sp, color = RG.Sub, fontFamily = Mono)
                    else Text("자동 검사 완료", fontSize = 11.sp, color = Level.OK.color(), fontFamily = Mono)
                }
                Text(z.hint, fontSize = 13.sp, color = RG.Sub, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("그만하기", Modifier.weight(1f), secondary = true) {
                        vm.finishGuide()
                        onGuideDone()
                    }
                    val last = g == ZONES.size - 1
                    NeonButton(if (last) "끝내고 결과 보기" else "다음 구역", Modifier.weight(1.6f)) {
                        vm.nextZone()
                        if (last) onGuideDone()
                    }
                }
            }
        } else {
            GlassSegmented(listOf("렌즈 반사", "적외선", "AI 분석"), mode, Modifier.fillMaxWidth()) { mode = it }
            Spacer(Modifier.height(12.dp))
        }
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = hudColor, spotColor = hudColor)
                .clip(RoundedCornerShape(28.dp)).background(Color.Black)
                .border(1.dp, hudColor.copy(alpha = 0.5f), RoundedCornerShape(28.dp)),
        ) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                drawHud(scanY, if (aiMode) RG.Violet else hudColor)
                if (!aiMode) drawSpots(frame, pulse)
            }
            if (aiMode) {
                AiOverlay(vm, aiSel, scanY, onOpenSettings) {
                    val bmp = previewView.bitmap
                    if (bmp != null) {
                        aiSel = -1
                        vm.analyzeImage(bmp)
                    }
                }
            } else Text(
                frame.status,
                color = Color.White, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0x99000000))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            if (showRemote && irMode) {
                GlassCard(Modifier.align(Alignment.Center).padding(18.dp), glow = RG.Violet, padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.IR, RG.Violet, 22.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("리모컨으로 카메라 테스트", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "1. TV·에어컨 리모컨 앞쪽을 지금 화면의 카메라에 대요.\n2. 리모컨 버튼을 꾹 누르세요.\n3. 화면에 보라·흰빛이 깜빡이면 이 카메라로 적외선을 볼 수 있어요.\n\n빛이 안 보이면 이 카메라엔 적외선 차단 필터가 있는 거예요. 아래에서 카메라를 바꿔 다시 해 보세요.",
                        fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                    )
                    NeonButton("알겠어요", Modifier.fillMaxWidth()) { showRemote = false }
                }
            }
            if (suspectNow > 0 && !aiMode) {
                Text(
                    "렌즈 의심 반사 ${suspectNow}개 · 빨간 표적을 직접 확인하세요",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                        .shadow(16.dp, RoundedCornerShape(16.dp), ambientColor = Level.DANGER.color(), spotColor = Level.DANGER.color())
                        .clip(RoundedCornerShape(16.dp)).background(Color(0xE6C4163B))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
        if (aiMode) {
            AiResultStrip(vm, aiSel, { aiSel = if (aiSel == it) -1 else it })
        } else {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountPill("의심", suspectNow, Level.DANGER.color(), Modifier.weight(1f))
            CountPill("확인 중", checking, Level.WARN.color(), Modifier.weight(1f))
            CountPill("광원", lights, RG.Sub, Modifier.weight(1f))
        }
        if (irMode) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallPill(if (useFront) "후면 카메라로 바꾸기" else "전면 카메라로 바꾸기", RG.Cyan) { irBack = !irBack }
                SmallPill("리모컨 테스트", RG.Violet) { showRemote = true }
            }
        }
        Text(
            if (irMode) "적외선은 눈에 안 보이지만 카메라엔 보라·흰 점으로 보여요. 방 불을 모두 끄고 천천히 둘러보세요. 먼저 리모컨 테스트로 이 카메라가 적외선을 보는지 확인하면 좋아요."
            else "불을 끄고 가슴 높이에서 천천히 비추세요. 플래시를 켤 때만 반짝이는 점을 빨간 표적으로 표시해요.",
            fontSize = 12.sp, color = RG.Sub, lineHeight = 17.sp, modifier = Modifier.padding(top = 10.dp),
        )
        }
    }
}

/** AI 모드: 셔터 버튼 / 분석 중 / 결과 이미지 + 바운딩 박스 */
@Composable
fun BoxScope.AiOverlay(vm: RoomGuardViewModel, selected: Int, scanY: Float, onOpenSettings: () -> Unit, onShoot: () -> Unit) {
    val img = vm.aiImage
    val measurer = rememberTextMeasurer()
    if (img != null) {
        val bmp = remember(img) { img.asImageBitmap() }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Image(bmp, contentDescription = "분석한 사진", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(Modifier.fillMaxSize()) {
                val sc = min(size.width / img.width, size.height / img.height)
                val dw = img.width * sc
                val dh = img.height * sc
                val ox = (size.width - dw) / 2f
                val oy = (size.height - dh) / 2f
                if (vm.aiBusy) {
                    val y = oy + dh * scanY
                    drawRect(Color(0x55000000), topLeft = Offset(ox, oy), size = GSize(dw, dh))
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, RG.Violet.copy(alpha = 0.35f)), startY = y - 80f, endY = y),
                        topLeft = Offset(ox, y - 80f), size = GSize(dw, 80f),
                    )
                    drawLine(RG.Violet, Offset(ox, y), Offset(ox + dw, y), 3f)
                }
                vm.aiResult?.items?.forEachIndexed { i, it ->
                    val b = it.box ?: return@forEachIndexed
                    val c = it.risk.color()
                    val dimmed = selected >= 0 && selected != i
                    val tl = Offset(ox + b[1] * dw, oy + b[0] * dh)
                    val sz = GSize((b[3] - b[1]) * dw, (b[2] - b[0]) * dh)
                    if (selected == i) drawRoundRect(c.copy(alpha = 0.18f), tl, sz, CornerRadius(14f))
                    drawRoundRect(c.copy(alpha = if (dimmed) 0.35f else 1f), tl, sz, CornerRadius(14f), style = Stroke(if (selected == i) 7f else 4.5f))
                    val r = 26f
                    val tag = Offset(tl.x + r * 0.2f, tl.y - r * 0.2f)
                    drawCircle(c.copy(alpha = if (dimmed) 0.4f else 1f), r, Offset(tag.x + r * 0.6f, tag.y + r * 0.6f))
                    val num = measurer.measure("${i + 1}", TextStyle(color = Color(0xFF05070D), fontSize = 13.sp, fontWeight = FontWeight.Black, fontFamily = Pretendard))
                    drawText(num, topLeft = Offset(tag.x + r * 0.6f - num.size.width / 2f, tag.y + r * 0.6f - num.size.height / 2f))
                }
            }
            if (vm.aiBusy) {
                Row(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(50)).background(Color(0xCC0B0F18))
                        .border(1.dp, RG.Violet.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.SPARK, RG.Violet, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Gemini가 사진을 살펴보는 중…", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else if (vm.geminiKey.isBlank()) {
        GlassCard(Modifier.align(Alignment.Center).padding(20.dp), glow = RG.Violet, padding = 18.dp) {
            GlyphIcon(Glyph.SPARK, RG.Violet, 28.dp)
            Text("Gemini 키를 먼저 넣어 주세요", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text("설정에서 Google AI Studio의 API 키를 붙여넣으면, 찍은 사진에서 몰카를 숨기기 쉬운 곳을 찾아 표시해요.", fontSize = 13.sp, color = RG.Sub, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            NeonButton("설정 열기", Modifier.fillMaxWidth(), icon = Glyph.GEAR, onClick = onOpenSettings)
        }
    } else {
        val haptic = LocalHapticFeedback.current
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(76.dp)
                    .shadow(24.dp, CircleShape, ambientColor = RG.Violet, spotColor = RG.Violet)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(RG.BtnStart, RG.BtnEnd)))
                    .border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "AI로 사진 분석") {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onShoot()
                    },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.SPARK, Color.White, 30.dp, desc = "AI 분석") }
            Text(
                "찍어서 분석",
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun AiResultStrip(vm: RoomGuardViewModel, selected: Int, onSelect: (Int) -> Unit) {
    val res = vm.aiResult
    val err = vm.aiError
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        when {
            err != null -> {
                FindingCard(Finding(Level.WARN, "분석하지 못했어요", err))
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val img = vm.aiImage
                    if (img != null) NeonButton("다시 시도", Modifier.weight(1f), secondary = true) { vm.analyzeImage(img) }
                    NeonButton("다시 찍기", Modifier.weight(1f), secondary = true) { vm.clearAi() }
                }
            }
            res != null -> {
                Text(res.summary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (res.items.isEmpty()) {
                    Text("사진 속에서 특별히 의심되는 곳은 찾지 못했어요.", fontSize = 13.sp, color = RG.Sub, modifier = Modifier.padding(top = 4.dp))
                } else {
                    LazyRow(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(res.items.size) { i ->
                            val it = res.items[i]
                            val c = it.risk.color()
                            GlassCard(
                                Modifier.width(250.dp), glow = if (selected == i) c else null, padding = 12.dp, corner = 18.dp,
                                onClick = { onSelect(i) },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(22.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                                        Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(0xFF05070D))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(it.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(6.dp))
                                    LevelChip(it.risk)
                                }
                                Text(it.reason, fontSize = 12.sp, color = RG.Sub, lineHeight = 17.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                NeonButton("다시 찍기", Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true) { vm.clearAi() }
            }
            vm.aiBusy -> Text("보통 5~15초 걸려요. 화면을 그대로 두세요.", fontSize = 13.sp, color = RG.Sub)
            else -> Text(
                "방 한쪽 벽이 다 보이게 찍으면 숨기기 쉬운 물건을 찾아 번호로 표시해요. 사진은 분석을 위해서만 Gemini로 보내고, Google 쪽 기록 저장은 끄고 요청해요.",
                fontSize = 12.sp, color = RG.Sub, lineHeight = 17.sp,
            )
        }
    }
}

@Composable
fun CountPill(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x12FFFFFF))
            .border(1.dp, if (count > 0) color.copy(alpha = 0.5f) else Color(0x1AFFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.sp, color = RG.Sub, modifier = Modifier.weight(1f))
        Text("$count", fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Mono)
    }
}

fun DrawScope.drawHud(scanY: Float, color: Color) {
    val w = size.width
    val h = size.height
    val len = 30.dp.toPx()
    val m = 14.dp.toPx()
    val sw = 3.dp.toPx()
    // 모서리 브래킷
    listOf(
        Triple(Offset(m, m), 1f, 1f), Triple(Offset(w - m, m), -1f, 1f),
        Triple(Offset(m, h - m), 1f, -1f), Triple(Offset(w - m, h - m), -1f, -1f),
    ).forEach { (o, dx, dy) ->
        drawLine(color, o, Offset(o.x + len * dx, o.y), sw, cap = StrokeCap.Round)
        drawLine(color, o, Offset(o.x, o.y + len * dy), sw, cap = StrokeCap.Round)
    }
    // 스캔 라인
    val y = h * scanY
    val band = 70.dp.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.16f)), startY = y - band, endY = y),
        topLeft = Offset(0f, y - band), size = GSize(w, band),
    )
    drawLine(color.copy(alpha = 0.8f), Offset(0f, y), Offset(w, y), 1.5.dp.toPx())
    // 가운데 조준선
    val r = 16.dp.toPx()
    drawCircle(color.copy(alpha = 0.45f), r, center, style = Stroke(1.dp.toPx()))
    drawLine(color.copy(alpha = 0.45f), Offset(center.x - r * 1.8f, center.y), Offset(center.x - r * 0.6f, center.y), 1.dp.toPx())
    drawLine(color.copy(alpha = 0.45f), Offset(center.x + r * 0.6f, center.y), Offset(center.x + r * 1.8f, center.y), 1.dp.toPx())
    drawLine(color.copy(alpha = 0.45f), Offset(center.x, center.y - r * 1.8f), Offset(center.x, center.y - r * 0.6f), 1.dp.toPx())
    drawLine(color.copy(alpha = 0.45f), Offset(center.x, center.y + r * 0.6f), Offset(center.x, center.y + r * 1.8f), 1.dp.toPx())
}

fun DrawScope.drawSpots(f: LensFrame, pulse: Float) {
    val vw = size.width
    val vh = size.height
    val a = f.aspect
    val cw: Float
    val ch: Float
    if (vw / vh > a) { ch = vh; cw = vh * a } else { cw = vw; ch = vw / a }
    val ox = (vw - cw) / 2f
    val oy = (vh - ch) / 2f
    for (s in f.spots) {
        val c = Offset(ox + s.u * cw, oy + s.v * ch)
        val rad = max(22f, s.r * cw * 2.5f)
        when (s.state) {
            SpotState.SUSPECT -> {
                val col = Color(0xFFFF4D6D)
                drawCircle(col.copy(alpha = 0.16f), rad * 1.5f, c)
                drawCircle(col.copy(alpha = 0.7f * (1f - pulse)), rad * (1.1f + 0.9f * pulse), c, style = Stroke(3f))
                drawCircle(col, rad, c, style = Stroke(width = if (s.strong) 7f else 5f))
                val g = rad * 0.55f
                drawLine(col, Offset(c.x - rad - g, c.y), Offset(c.x - rad + g * 0.5f, c.y), 4f, cap = StrokeCap.Round)
                drawLine(col, Offset(c.x + rad - g * 0.5f, c.y), Offset(c.x + rad + g, c.y), 4f, cap = StrokeCap.Round)
                drawLine(col, Offset(c.x, c.y - rad - g), Offset(c.x, c.y - rad + g * 0.5f), 4f, cap = StrokeCap.Round)
                drawLine(col, Offset(c.x, c.y + rad - g * 0.5f), Offset(c.x, c.y + rad + g), 4f, cap = StrokeCap.Round)
            }
            SpotState.CHECKING -> drawCircle(Color(0xFFFFC24D), rad, c, style = Stroke(width = 3f))
            SpotState.LIGHT -> drawCircle(
                Color(0x99FFFFFF), rad * 0.7f, c,
                style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))),
            )
        }
    }
}

// ── 2) 와이파이 화면 ──────────────────────────────────────────────────────

@Composable
fun WifiScreen(vm: RoomGuardViewModel) {
    val ctx = LocalContext.current
    if (!ctx.hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) { PermissionNeeded("위치(와이파이 목록 확인용)"); return }
    DisposableEffect(Unit) { onDispose { vm.stopWifiTrack() } }
    val tracking = vm.wifiTrack
    if (tracking != null) {
        SignalTracker(
            kicker = "WI-FI TRACKER", title = "와이파이 위치 추적",
            desc = "이 와이파이를 내보내는 기기 쪽으로 다가갈수록 숫자가 커지고 삐 소리가 빨라져요. 방 구석구석에서 잠깐씩 멈춰 신호가 갱신되길 기다리세요.",
            name = tracking.ssid, rssi = vm.wifiTrackRssi, lastSeen = vm.wifiTrackSeen,
            staleMs = if (vm.wifiThrottled) 45_000 else 9_000, mode = vm.wifiTrackMode,
            onStop = { vm.stopWifiTrack() },
            distanceOf = { wifiDistance(it, tracking.freq) },
        ) { if (vm.wifiThrottled && vm.wifiTrackMode.startsWith("스캔")) ThrottleHint() }
        return
    }
    val r = vm.wifiReport
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                ScreenHeader("WI-FI AUDIT", "와이파이 보안", "연결한 와이파이가 안전한지, 통신이 변조되는지, 주변에 카메라가 띄운 와이파이가 있는지 확인해요.")
                NeonButton(if (vm.wifiBusy) "검사 중…" else if (r == null) "검사 시작" else "다시 검사", Modifier.fillMaxWidth(), enabled = !vm.wifiBusy) { vm.runWifiCheck() }
                if (vm.wifiBusy) NeonProgress(null, Modifier.padding(top = 12.dp))
            }
        }
        if (r == null && !vm.wifiBusy) {
            item { EmptyHint(Glyph.WIFI, "아직 검사 전이에요", "숙소 와이파이에 연결한 뒤 검사를 누르면 약 10초 동안 암호화·가짜 와이파이·통신 변조·카메라 핫스팟을 확인해요.") }
        }
        if (r != null) {
            item {
                GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.WIFI, RG.Cyan, 26.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.ssid ?: "연결 안 됨", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(r.security ?: "보안 방식 확인 불가", fontSize = 12.sp, color = RG.Sub, fontFamily = Mono)
                        }
                    }
                }
            }
            items(r.findings) { FindingCard(it) }
            item { SectionLabel("NEARBY · ${r.nearby.size}") }
            item {
                GlassCard(Modifier.fillMaxWidth(), padding = 6.dp) {
                    r.nearby.forEachIndexed { i, ap ->
                        val hl = ap.flag >= Level.WARN
                        Row(
                            Modifier.fillMaxWidth()
                                .then(if (hl) Modifier.clip(RoundedCornerShape(16.dp)).background(ap.flag.color().copy(alpha = 0.13f)) else Modifier)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SignalBars(ap.rssi, if (hl) ap.flag.color() else RG.Cyan)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ap.ssid, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${fmtDist(wifiDistance(ap.rssi, ap.freq))} · ${ap.security} · ${ap.rssi}dBm · ${if (ap.freq > 4900) "5GHz" else "2.4GHz"}" + (if (ap.note.isNotBlank()) "\n${ap.note}" else ""),
                                    fontSize = 12.sp, color = RG.Sub, lineHeight = 16.sp,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (ap.flag != Level.OK) LevelChip(ap.flag)
                                SmallPill("추적", RG.Cyan) { vm.startWifiTrack(ap) }
                            }
                        }
                        if (i < r.nearby.size - 1) Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(RG.Line))
                    }
                }
            }
        }
    }
}

// ── 3) 기기 화면 ─────────────────────────────────────────────────────────

@Composable
fun NetworkScreen(vm: RoomGuardViewModel) {
    val r = vm.netReport
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                ScreenHeader("NETWORK SCAN", "같은 망 기기", "숙소 와이파이에 붙은 IP 카메라를 찾아요. 카메라 포트, 영상 스트리밍(RTSP) 응답, 카메라 웹페이지, ONVIF·UPnP·mDNS 신호를 확인해요.")
                NeonButton(if (vm.netBusy) "검사 중…" else if (r == null) "검사 시작 · 약 20초" else "다시 검사", Modifier.fillMaxWidth(), enabled = !vm.netBusy) { vm.runNetScan() }
                if (vm.netBusy) {
                    NeonProgress(vm.netProgress, Modifier.padding(top = 12.dp))
                    Text(vm.netStage, fontSize = 12.sp, color = RG.Sub, fontFamily = Mono, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (r == null && !vm.netBusy) {
            item { EmptyHint(Glyph.NET, "아직 검사 전이에요", "같은 와이파이에 붙은 기기 254개 주소를 훑어 카메라 포트·영상 스트리밍·카메라 웹페이지를 찾아요. 약 20초 걸려요.") }
        }
        if (r != null) {
            if (r.subnet.isNotBlank()) item { SectionLabel("RANGE · ${r.subnet}") }
            items(r.notes) { FindingCard(it) }
            if (r.hosts.isNotEmpty()) item { SectionLabel("DEVICES · ${r.hosts.size}") }
            items(r.hosts) { h ->
                val mine = vm.isMine("net:${h.ip}")
                val lv = if (mine) Level.INFO else h.level
                val c = if (mine) RG.Dim else lv.color()
                GlassCard(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).alpha(if (mine) 0.6f else 1f),
                    glow = if (lv == Level.DANGER) c else null, padding = 14.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.NET, c, 18.dp) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.ip, fontWeight = FontWeight.Bold, fontSize = 15.sp, fontFamily = Mono)
                            val sub = listOf(h.title, h.name).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = RG.Sub, maxLines = 1)
                        }
                        if (mine) MineChip() else LevelChip(lv)
                    }
                    h.evidence.forEach {
                        Text("›  $it", fontSize = 13.sp, color = RG.Sub, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (h.ports.isNotEmpty()) {
                        Text("PORTS  ${h.ports.joinToString(" · ")}", fontSize = 11.sp, color = RG.Dim, fontFamily = Mono, modifier = Modifier.padding(top = 8.dp))
                    }
                    Row(Modifier.padding(top = 10.dp)) {
                        SmallPill(if (mine) "내 기기 해제" else "내 기기로 표시", RG.Sub) { vm.toggleMine("net:${h.ip}") }
                    }
                }
            }
        }
    }
}

// ── 4) 블루투스 화면 ──────────────────────────────────────────────────────

@Composable
fun SmallPill(text: String, color: Color, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Text(
        text, fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
fun MineChip() {
    Text(
        "내 기기", color = RG.Sub, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
fun BleScreen(vm: RoomGuardViewModel) {
    val ctx = LocalContext.current
    val perm = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION
    if (!ctx.hasPerm(perm)) { PermissionNeeded("주변 기기(블루투스)"); return }
    DisposableEffect(Unit) { onDispose { vm.stopTrack() } }
    if (vm.trackAddr != null) { TrackerView(vm); return }

    val list = vm.bleDevices
    val trackers = list.filter { it.level >= Level.WARN && !vm.isMine("ble:${it.addr}") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                ScreenHeader("BLUETOOTH", "블루투스 · 추적기", "에어태그·갤럭시 스마트태그 같은 추적기와, 이름이 카메라처럼 보이는 블루투스 기기를 찾아요. 의심 기기는 '위치 추적'으로 숨긴 곳까지 따라가 보세요.")
                NeonButton(if (vm.bleBusy) "스캔 중…" else "20초 스캔", Modifier.fillMaxWidth(), enabled = !vm.bleBusy) { vm.runBleScan() }
                if (vm.bleBusy) NeonProgress(vm.bleProgress, Modifier.padding(top = 12.dp))
                vm.bleError?.let { Spacer(Modifier.height(8.dp)); FindingCard(Finding(Level.WARN, it)) }
                if (vm.bleDone || list.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FindingCard(
                        if (trackers.isEmpty()) Finding(Level.OK, "추적기·카메라 의심 기기 없음", "블루투스 기기 ${list.size}개를 확인했어요.")
                        else Finding(
                            trackers.maxOf { it.level }, "주의할 기기 ${trackers.size}개",
                            "'위치 추적'을 누르면 가까워질수록 삐 소리가 빨라져요. 내 이어폰·워치라면 '내 기기'로 표시해 두면 다음부터 경고에서 빠져요.",
                        ),
                    )
                }
            }
        }
        if (list.isEmpty() && !vm.bleBusy && !vm.bleDone) {
            item { EmptyHint(Glyph.BLE, "아직 스캔 전이에요", "블루투스를 켜고 20초 스캔을 누르면 주변의 추적기와 수상한 이름의 기기를 찾아요.") }
        }
        if (list.isNotEmpty()) item { SectionLabel("DEVICES · ${list.size}") }
        items(list, key = { it.addr }) { d ->
            val mine = vm.isMine("ble:${d.addr}")
            val lv = if (mine) Level.INFO else d.level
            val c = if (mine) RG.Dim else if (lv >= Level.WARN) lv.color() else RG.Cyan
            GlassCard(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).alpha(if (mine) 0.6f else 1f),
                glow = if (lv == Level.DANGER) c else null, padding = 12.dp, corner = 18.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SignalBars(d.rssi, c)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name.ifBlank { d.kind }, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(
                            (if (d.name.isBlank()) "" else "${d.kind} · ") + "${fmtDist(bleDistance(d.rssi))} · ${d.rssi}dBm" + (if (d.note.isNotBlank()) "\n${d.note}" else ""),
                            fontSize = 12.sp, color = RG.Sub, lineHeight = 16.sp,
                        )
                    }
                    if (mine) MineChip() else LevelChip(lv)
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallPill("위치 추적", RG.Cyan) { vm.startTrack(d) }
                    SmallPill(if (mine) "내 기기 해제" else "내 기기", RG.Sub) { vm.toggleMine("ble:${d.addr}") }
                }
            }
        }
    }
}

@Composable
fun TrackerView(vm: RoomGuardViewModel) {
    SignalTracker(
        kicker = "BLUETOOTH TRACKER", title = "블루투스 위치 추적",
        desc = "폰을 들고 방 안을 천천히 움직이세요. 가까워질수록 삐 소리가 빨라지고 숫자가 커져요. -50dBm 근처면 손 닿는 거리예요.",
        name = vm.trackName, rssi = vm.trackRssi, lastSeen = vm.trackLastSeen, staleMs = 4000, mode = "블루투스 · 실시간",
        onStop = { vm.stopTrack() },
    )
}

/** 신호 세기 추적 화면 — 가까워질수록 삐 소리가 빨라지고 원이 커진다 (블루투스·와이파이 공용) */
@Composable
fun SignalTracker(
    kicker: String, title: String, desc: String, name: String,
    rssi: Int?, lastSeen: Long, staleMs: Long, mode: String?,
    onStop: () -> Unit,
    distanceOf: (Int) -> Double = { bleDistance(it) },
    footer: @Composable () -> Unit = {},
) {
    val tone = remember { try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90) } catch (_: Exception) { null } }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            tone?.release()
        }
    }
    val rssiNow by rememberUpdatedState(rssi)
    val seenNow by rememberUpdatedState(lastSeen)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            val rr = rssiNow
            if (rr != null && now - seenNow < staleMs) {
                try { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 60) } catch (_: Exception) {}
                val kk = (rr + 95).coerceIn(0, 55) / 55f
                delay((1400 - 1250 * kk).toLong())
            } else {
                delay(500)
            }
        }
    }
    val fresh = rssi != null && now - lastSeen < staleMs
    val k = if (rssi != null && fresh) (rssi + 95).coerceIn(0, 55) / 55f else 0f
    val anim by animateFloatAsState(k, tween(400), label = "k")
    val col = when {
        !fresh -> RG.Dim
        k > 0.7f -> Level.DANGER.color()
        k > 0.4f -> Level.WARN.color()
        else -> RG.Cyan
    }
    val t = rememberInfiniteTransition(label = "trk")
    val wave by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "w")

    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 110.dp)) {
        ScreenHeader(kicker, title, desc)
        Text(name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (mode != null) {
            Text(mode, fontSize = 12.sp, color = RG.Sub, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp))
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth(0.82f).aspectRatio(1f)) {
                val c = center
                val maxR = size.minDimension / 2f
                for (i in 1..4) drawCircle(Color(0x18FFFFFF), maxR * i / 4f, c, style = Stroke(1.5f))
                if (fresh) drawCircle(col.copy(alpha = 0.5f * (1f - wave)), maxR * wave, c, style = Stroke(3f))
                val core = maxR * (0.12f + 0.6f * anim)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.32f), Color.Transparent), center = c, radius = core * 1.6f), core * 1.6f, c)
                drawCircle(col.copy(alpha = 0.9f), core, c, style = Stroke(2.5f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (rssi != null && fresh) "$rssi" else "--", fontSize = 56.sp, fontWeight = FontWeight.Black,
                    style = LocalTextStyle.current.merge(NumStyle),
                )
                Text(if (rssi != null && fresh) "dBm · ${proximity(rssi)}" else "신호 기다리는 중…", fontSize = 13.sp, color = RG.Sub)
                if (rssi != null && fresh) {
                    Text(fmtDist(distanceOf(rssi)), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = col, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        footer()
        NeonButton("추적 끝내기", Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true, onClick = onStop)
    }
}

fun openDevOptions(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        try { ctx.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}

@Composable
fun ThrottleHint() {
    val ctx = LocalContext.current
    GlassCard(Modifier.fillMaxWidth(), glow = Level.WARN.color(), padding = 14.dp, corner = 20.dp) {
        Text("안드로이드 스캔 제한 때문에 30초마다만 갱신돼요", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            "설정 → 개발자 옵션 → 'Wi-Fi 검색 제한'을 끄면 3초마다 갱신돼요. 개발자 옵션이 안 보이면 휴대전화 정보 → 소프트웨어 정보에서 빌드번호를 7번 누르세요. 다 쓰고 다시 켜 두면 배터리에 좋아요.",
            fontSize = 12.sp, color = RG.Sub, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
        NeonButton("개발자 옵션 열기", Modifier.fillMaxWidth(), secondary = true) { openDevOptions(ctx) }
    }
}

@Composable
fun EmptyHint(g: Glyph, title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(RG.Cyan.copy(alpha = 0.08f)).border(1.dp, RG.Cyan.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(g, RG.Cyan.copy(alpha = 0.8f), 30.dp) }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        Text(text, fontSize = 13.sp, color = RG.Sub, textAlign = TextAlign.Center, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp))
    }
}

// ── 5) 점검 화면 ─────────────────────────────────────────────────────────

val CHECKLIST = listOf(
    "천장 화재감지기·스프링클러 모양 물건 (침대·욕실 방향으로 구멍이 있는지)",
    "벽시계·탁상시계·알람시계 앞면의 작은 검은 점",
    "USB 충전기·멀티탭·콘센트 (구멍이 하나 더 있거나 안 쓰는데 꽂혀 있는 것)",
    "TV·셋톱박스·공유기·스피커 앞면의 1~3mm 구멍",
    "거울: 손톱 끝을 대 봤을 때 비친 손톱과 틈이 없으면 반투명 거울 의심",
    "액자·인형·화분·휴지 케이스·옷걸이·후크",
    "에어컨·환풍기 그릴, 조명 틈새, 천장 몰딩",
    "욕실: 수건걸이·샤워기 거치대·드라이기 거치대·배수구 주변",
    "침대와 샤워 공간을 정면으로 향한 물건 전부",
    "어울리지 않게 전선이 연결된 물건, 뜨거운 장식품",
)

@Composable
fun ChecklistScreen(vm: RoomGuardViewModel) {
    val haptic = LocalHapticFeedback.current
    val done = vm.checks.values.count { it }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                ScreenHeader("MANUAL SWEEP", "직접 점검", "몰카는 주로 아래 물건에 숨겨요. 렌즈 탭을 켜고 하나씩 확인하면서 체크하세요.")
                MagnetCard()
                Spacer(Modifier.height(12.dp))
                UltrasonicCard()
                SectionLabel("CHECKLIST · $done/${CHECKLIST.size}")
                NeonProgress(done / CHECKLIST.size.toFloat(), Modifier.padding(bottom = 10.dp))
            }
        }
        items(CHECKLIST.size) { i ->
            val on = vm.checks[i] ?: false
            val c = if (on) Level.OK.color() else Color(0x40FFFFFF)
            GlassCard(
                Modifier.fillMaxWidth().padding(vertical = 4.dp), padding = 14.dp, corner = 18.dp,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.checks[i] = !on
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape)
                            .background(if (on) c.copy(alpha = 0.2f) else Color.Transparent)
                            .border(2.dp, c, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Canvas(Modifier.size(12.dp)) {
                            val s = size.minDimension
                            val path = Path().apply { moveTo(0.1f * s, 0.5f * s); lineTo(0.4f * s, 0.8f * s); lineTo(0.9f * s, 0.2f * s) }
                            drawPath(path, c, style = Stroke(width = s * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(CHECKLIST[i], fontSize = 14.sp, lineHeight = 20.sp, color = if (on) RG.Sub else RG.Text)
                }
            }
        }
        item {
            Column(Modifier.padding(top = 8.dp)) {
                FindingCard(
                    Finding(
                        Level.DANGER, "의심 물건을 찾았다면",
                        "만지거나 떼지 말고 사진과 영상으로 위치를 남기세요. 그다음 숙소에 알리고 경찰(112)에 신고하세요. 지문·저장장치가 증거가 돼요.",
                    ),
                )
            }
        }
    }
}

val EMF_NAMES = listOf("안전", "보통", "의심", "위험", "매우 위험")
val EMF_COLORS = listOf(Color(0xFF22C55E), Color(0xFF9BD34A), Color(0xFFFFC24D), Color(0xFFFF8A3D), Color(0xFFFF4D6D))

/** 1~5단계. 기준을 안 잡았으면 절대값(µT), 잡았으면 기준 대비 변화량으로 판정 */
fun emfLevel(mag: Float, base: Float?): Int {
    if (base == null) return when {
        mag <= 50f -> 1
        mag <= 100f -> 2
        mag <= 150f -> 3
        mag <= 200f -> 4
        else -> 5
    }
    val d = abs(mag - base)
    return when {
        d <= 10f -> 1
        d <= 25f -> 2
        d <= 50f -> 3
        d <= 100f -> 4
        else -> 5
    }
}

/** Level 1~5 얼굴 표시 (웃음 → 찡그림) */
@Composable
fun EmfFaces(level: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val active = i == level
            val sc by animateFloatAsState(if (active) 1.18f else 0.86f, spring(dampingRatio = 0.55f), label = "face$i")
            val c = EMF_COLORS[i - 1]
            Canvas(
                Modifier.size(50.dp).graphicsLayer { scaleX = sc; scaleY = sc }
                    .semantics { contentDescription = "Level $i ${EMF_NAMES[i - 1]}" + if (active) " (현재)" else "" },
            ) {
                val s = size.minDimension
                val col = if (active) c else c.copy(alpha = 0.28f)
                if (active) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), center = center, radius = s * 0.62f), s * 0.62f, center)
                drawCircle(col, s * 0.46f, center)
                val ink = Color.White.copy(alpha = if (active) 1f else 0.55f)
                val st = Stroke(width = s * 0.055f, cap = StrokeCap.Round)
                drawCircle(ink, s * 0.36f, center, style = st)
                drawCircle(ink, s * 0.045f, Offset(s * 0.39f, s * 0.42f))
                drawCircle(ink, s * 0.045f, Offset(s * 0.61f, s * 0.42f))
                val mouth = Path()
                when (i) {
                    1 -> { mouth.moveTo(s * 0.35f, s * 0.58f); mouth.quadraticTo(s * 0.5f, s * 0.76f, s * 0.65f, s * 0.58f) }
                    2 -> { mouth.moveTo(s * 0.37f, s * 0.6f); mouth.quadraticTo(s * 0.5f, s * 0.7f, s * 0.63f, s * 0.6f) }
                    3 -> { mouth.moveTo(s * 0.38f, s * 0.63f); mouth.lineTo(s * 0.62f, s * 0.63f) }
                    4 -> { mouth.moveTo(s * 0.37f, s * 0.67f); mouth.quadraticTo(s * 0.5f, s * 0.57f, s * 0.63f, s * 0.67f) }
                    else -> { mouth.moveTo(s * 0.35f, s * 0.7f); mouth.quadraticTo(s * 0.5f, s * 0.52f, s * 0.65f, s * 0.7f) }
                }
                drawPath(mouth, ink, style = st)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Level 1", fontSize = 11.sp, color = RG.Sub, fontFamily = Mono)
        Canvas(Modifier.weight(1f).height(10.dp).padding(horizontal = 8.dp)) {
            val y = size.height / 2
            drawLine(Brush.horizontalGradient(EMF_COLORS), Offset(0f, y), Offset(size.width, y), 2.5f)
            drawLine(EMF_COLORS[4], Offset(size.width - 9f, y - 6f), Offset(size.width, y), 2.5f, cap = StrokeCap.Round)
            drawLine(EMF_COLORS[4], Offset(size.width - 9f, y + 6f), Offset(size.width, y), 2.5f, cap = StrokeCap.Round)
        }
        Text("Level 5", fontSize = 11.sp, color = RG.Sub, fontFamily = Mono)
    }
}

@Composable
fun MagnetCard() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var mag by remember { mutableFloatStateOf(0f) }
    var base by remember { mutableStateOf<Float?>(null) }
    var available by remember { mutableStateOf(true) }
    var showScale by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val s = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = e.values[0]; val y = e.values[1]; val z = e.values[2]
                val m = sqrt(x * x + y * y + z * z)
                mag = if (mag == 0f) m else mag * 0.8f + m * 0.2f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (s != null) sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI) else available = false
        onDispose { sm?.unregisterListener(l) }
    }
    val level = emfLevel(mag, base)
    val delta = base?.let { abs(mag - it) } ?: 0f
    val accent = EMF_COLORS[level - 1]
    LaunchedEffect(level) {
        if (level >= 3) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (level >= 4) vibrate(ctx)
    }
    GlassCard(Modifier.fillMaxWidth(), glow = if (level >= 4) accent else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.MAGNET, accent, 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("EMF · 전자기 탐지", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                "LEVEL $level · ${EMF_NAMES[level - 1]}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (!available) {
            Text("이 폰엔 자기장 센서가 없어요.", color = RG.Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        } else {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                Text("%.0f".format(mag), fontSize = 46.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp, style = LocalTextStyle.current.merge(NumStyle))
                Text(" µT", fontSize = 16.sp, color = RG.Sub, modifier = Modifier.padding(bottom = 9.dp))
                Spacer(Modifier.weight(1f))
                if (base != null) Text("기준 대비 Δ %.0f".format(delta), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.padding(bottom = 9.dp))
            }
            Spacer(Modifier.height(8.dp))
            EmfFaces(level)
            Text(
                if (base == null) "벽, 거울 뒤, 구멍처럼 의심스러운 곳에 폰 윗부분을 가까이 대 보세요. 보통 50µT 안팎(Level 1)이 나와요. 단계가 높을수록 안에 전자기기가 있을 가능성이 커요."
                else "기준 잡은 곳 대비 얼마나 튀는지로 판정해요. 충전기·스피커·자석도 반응하니, 전원이 없어야 할 물건에서 단계가 올라갈 때 의심하세요.",
                fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 12.dp),
            )
            if (showScale) {
                Column(Modifier.padding(top = 10.dp)) {
                    val ranges = if (base == null) listOf("~50", "51~100", "101~150", "151~200", "200~") else listOf("Δ ~10", "Δ 11~25", "Δ 26~50", "Δ 51~100", "Δ 100~")
                    for (i in 0 until 5) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(EMF_COLORS[i]))
                            Spacer(Modifier.width(8.dp))
                            Text("Level ${i + 1}", fontSize = 12.sp, fontFamily = Mono, modifier = Modifier.width(62.dp))
                            Text("${ranges[i]} µT", fontSize = 12.sp, color = RG.Sub, fontFamily = Mono, modifier = Modifier.weight(1f))
                            Text(EMF_NAMES[i], fontSize = 12.sp, color = EMF_COLORS[i], fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(if (base == null) "기준 잡기" else "기준 다시 잡기", Modifier.weight(1f), secondary = true) { base = mag }
                NeonButton(if (showScale) "단계표 닫기" else "단계표 보기", Modifier.weight(1f), secondary = true) { showScale = !showScale }
            }
        }
    }
}

// ── 초음파 스윕 (Glint식 음향 검사, 실험 기능) ─────────────────────────────

/** 제자리 radix-2 FFT */
fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j xor bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wr = cos(ang)
        val wi = sin(ang)
        val half = len / 2
        var i = 0
        while (i < n) {
            var cr = 1.0
            var ci = 0.0
            for (k in 0 until half) {
                val a = i + k
                val b = a + half
                val vr = re[b] * cr - im[b] * ci
                val vi = re[b] * ci + im[b] * cr
                re[b] = re[a] - vr; im[b] = im[a] - vi
                re[a] += vr; im[a] += vi
                val ncr = cr * wr - ci * wi
                ci = cr * wi + ci * wr
                cr = ncr
            }
            i += len
        }
        len = len shl 1
    }
}

class UltraFrame(val bands: FloatArray, val avgDb: Float, val peakHz: Int, val peakProm: Float)

@SuppressLint("MissingPermission")
@Composable
fun UltrasonicCard() {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ctx.hasPerm(Manifest.permission.RECORD_AUDIO)) }
    var running by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        if (it) running = true
    }
    var frame by remember { mutableStateOf<UltraFrame?>(null) }
    var base by remember { mutableStateOf<Float?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        err = null
        withContext(Dispatchers.Default) {
            val rate = 48000
            val n = 2048
            val am = ctx.getSystemService(AudioManager::class.java)
            val unprocessed = am?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            val source = if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = try {
                AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, n * 4))
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { err = "마이크를 열 수 없어요"; running = false }
                return@withContext
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                withContext(Dispatchers.Main) { err = "마이크를 열 수 없어요"; running = false }
                return@withContext
            }
            val buf = ShortArray(n)
            val re = DoubleArray(n)
            val im = DoubleArray(n)
            val win = DoubleArray(n) { 0.5 - 0.5 * cos(2.0 * PI * it / (n - 1)) }
            val binHz = rate.toDouble() / n
            val lo = (15000 / binHz).toInt()
            val hi = (23500 / binHz).toInt()
            val bandsN = 24
            try {
                rec.startRecording()
                while (isActive) {
                    var off = 0
                    while (off < n) {
                        val r = rec.read(buf, off, n - off)
                        if (r <= 0) break
                        off += r
                    }
                    for (i in 0 until n) { re[i] = buf[i] / 32768.0 * win[i]; im[i] = 0.0 }
                    fft(re, im)
                    val db = DoubleArray(hi - lo) { k ->
                        val b = lo + k
                        10.0 * log10((re[b] * re[b] + im[b] * im[b]) / n + 1e-14)
                    }
                    val per = db.size / bandsN
                    val bands = FloatArray(bandsN) { bi -> db.copyOfRange(bi * per, (bi + 1) * per).average().toFloat() }
                    val sortedDb = db.sorted()
                    val median = sortedDb[sortedDb.size / 2]
                    // 17kHz 이상에서 가장 튀는 좁은 피크 (전자기기 고주파음·초음파 비컨 후보)
                    val from = ((17000 / binHz).toInt() - lo).coerceAtLeast(0)
                    var pk = from
                    for (k in from until db.size) if (db[k] > db[pk]) pk = k
                    val f = UltraFrame(bands, db.average().toFloat(), ((lo + pk) * binHz).toInt(), (db[pk] - median).toFloat())
                    withContext(Dispatchers.Main) { frame = f }
                }
            } catch (_: Exception) {
            } finally {
                try { rec.stop() } catch (_: Exception) {}
                rec.release()
            }
        }
    }

    val f = frame
    val strongPeak = running && f != null && f.peakProm > 22f
    val lvl = when {
        !running || f == null -> null
        strongPeak -> Level.WARN
        base != null && f.avgDb - (base ?: 0f) > 10f -> Level.WARN
        else -> Level.OK
    }
    val accent = lvl?.color() ?: RG.Violet
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ULTRASONIC · 실험", fontSize = 11.sp, letterSpacing = 3.sp, color = accent, fontFamily = Mono, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (lvl != null) LevelChip(lvl)
        }
        Canvas(Modifier.fillMaxWidth().height(70.dp).padding(top = 10.dp)) {
            val bands = f?.bands
            val n = 24
            val bw = size.width / n
            for (i in 0 until n) {
                val v = if (bands != null && running) ((bands[i] + 110f) / 70f).coerceIn(0.03f, 1f) else 0.03f
                val h = size.height * v
                drawRoundRect(
                    Brush.verticalGradient(listOf(accent, RG.Cyan.copy(alpha = 0.4f)), startY = size.height - h, endY = size.height),
                    topLeft = Offset(i * bw + bw * 0.15f, size.height - h), size = GSize(bw * 0.7f, h),
                    cornerRadius = CornerRadius(3f),
                )
            }
        }
        Text("15kHz", fontSize = 10.sp, color = RG.Dim, fontFamily = Mono)
        Text(
            when {
                err != null -> err ?: ""
                !running -> "사람 귀에 안 들리는 고주파(17~23kHz)를 마이크로 훑어요. 일부 전자기기·도청기·초음파 비컨이 내는 소리를 찾는 보조 검사예요."
                strongPeak && f != null -> "약 ${"%.1f".format(f.peakHz / 1000f)}kHz에서 튀는 고주파음이 있어요. 소리가 커지는 쪽으로 폰을 옮겨 보세요. TV·충전기·형광등도 낼 수 있어요."
                else -> "특별히 튀는 고주파음은 없어요. 의심 물건 가까이 폰 아래쪽(마이크)을 대 보세요."
            },
            fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(if (running) "멈추기" else "듣기 시작", Modifier.weight(1f), secondary = running) {
                if (running) running = false
                else if (granted) running = true
                else launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
            NeonButton("기준 잡기", Modifier.weight(1f), enabled = running && f != null, secondary = true) { base = f?.avgDb }
        }
    }
}

// ── 6) 점검 기록 ─────────────────────────────────────────────────────────

@Composable
fun HistoryScreen(vm: RoomGuardViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                BackLink(onBack)
                ScreenHeader("HISTORY", "점검 기록", "점검이 끝날 때마다 숙소 와이파이 이름과 날짜, 점수가 이 폰에만 저장돼요. 공유로 리포트를 보낼 수 있어요.")
            }
        }
        if (vm.history.isEmpty()) {
            item { Text("아직 저장된 기록이 없어요. 홈에서 원스톱 점검을 해 보세요.", color = RG.Sub, fontSize = 14.sp) }
        }
        items(vm.history, key = { it.time }) { r ->
            var expanded by remember { mutableStateOf(false) }
            val c = when {
                r.score >= 85 -> Level.OK.color()
                r.score >= 60 -> Level.WARN.color()
                else -> Level.DANGER.color()
            }
            GlassCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), padding = 14.dp, onClick = { expanded = !expanded }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(c.copy(alpha = 0.14f)).border(2.dp, c, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("${r.score}", fontWeight = FontWeight.Black, fontSize = 17.sp, color = c) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.place, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(formatTime(r.time), fontSize = 12.sp, color = RG.Sub, fontFamily = Mono)
                    }
                    Text(if (expanded) "▴" else "▾", color = RG.Sub, fontSize = 16.sp)
                }
                if (expanded) {
                    r.lines.forEach { Text(it, fontSize = 13.sp, color = RG.Sub, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp)) }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallPill("리포트 공유", RG.Cyan) {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.shareText(r))
                            ctx.startActivity(Intent.createChooser(send, "리포트 공유"))
                        }
                        SmallPill("삭제", Level.DANGER.color()) { vm.deleteRecord(r) }
                    }
                }
            }
        }
    }
}

// ── 7) 설정 ─────────────────────────────────────────────────────────────

@Composable
fun BackLink(onBack: () -> Unit) {
    Text(
        "‹ 홈", fontSize = 15.sp, color = RG.Cyan, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onBack).padding(horizontal = 8.dp, vertical = 9.dp),
    )
}

@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(vm: RoomGuardViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(vm.geminiKey) }
    var model by remember { mutableStateOf(vm.geminiModel) }
    var showKey by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val wm = remember { ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager }
    var throttled by remember { mutableStateOf(if (Build.VERSION.SDK_INT >= 30) wm.isScanThrottleEnabled else true) }
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (_: Exception) { "" } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
        item {
            Column {
                BackLink(onBack)
                ScreenHeader("SETTINGS", "설정", "AI 분석, 와이파이 추적, 내 기기 목록을 관리해요. 여기 넣은 값은 이 폰에만 저장돼요.")
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth(), glow = if (vm.geminiKey.isBlank()) RG.Violet else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.SPARK, RG.Violet, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("GEMINI AI", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Violet, fontFamily = Mono, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    LevelChip(if (vm.geminiKey.isBlank()) Level.INFO else Level.OK)
                }
                Text("API 키", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; testMsg = null },
                    singleLine = true,
                    placeholder = { Text("AI Studio에서 받은 키 붙여넣기", color = RG.Dim, fontSize = 14.sp) },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = Mono, fontSize = 14.sp),
                    trailingIcon = {
                        Text(
                            if (showKey) "숨기기" else "보기", fontSize = 13.sp, color = RG.Cyan,
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showKey = !showKey }.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RG.Cyan,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        cursorColor = RG.Cyan,
                        focusedContainerColor = Color(0x0FFFFFFF),
                        unfocusedContainerColor = Color(0x0AFFFFFF),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("모델", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                GlassSegmented(
                    GEMINI_MODELS.map { it.second },
                    GEMINI_MODELS.indexOfFirst { it.first == model }.coerceAtLeast(0),
                    Modifier.fillMaxWidth(),
                ) { model = GEMINI_MODELS[it].first }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton("연결 테스트", Modifier.weight(1f), enabled = key.isNotBlank() && !testing, secondary = true) {
                        testing = true
                        testMsg = "확인하는 중…"
                        scope.launch {
                            testMsg = vm.testGemini(key, model)
                            testing = false
                        }
                    }
                    NeonButton("저장", Modifier.weight(1f), enabled = key.trim() != vm.geminiKey || model != vm.geminiModel) {
                        vm.saveGemini(key, model)
                        testMsg = "저장했어요"
                    }
                }
                testMsg?.let {
                    Text(
                        it, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = if (it.startsWith("연결 성공") || it == "저장했어요") Level.OK.color() else if (testing) RG.Sub else Level.WARN.color(),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                Text(
                    "AI 분석을 누를 때만 사진 한 장을 Gemini로 보내요. 요청할 때 store=false를 붙여 Google 쪽 기록 저장을 끄도록 요청해요. 키는 이 폰의 앱 저장소에만 있어요.",
                    fontSize = 12.sp, color = RG.Sub, lineHeight = 17.sp, modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    "키 발급: aistudio.google.com/apikey ›", fontSize = 13.sp, color = RG.Cyan, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).clickable {
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) } catch (_: Exception) {}
                    }.padding(vertical = 6.dp),
                )
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.WIFI, RG.Cyan, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("WI-FI TRACKING", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    LevelChip(if (throttled) Level.WARN else Level.OK)
                }
                Text(
                    if (throttled) "스캔 제한이 켜져 있어요" else "스캔 제한이 꺼져 있어요",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    if (throttled) "와이파이 위치 추적이 30초마다만 갱신돼요. 개발자 옵션에서 'Wi-Fi 검색 제한'을 끄면 약 3초마다 갱신돼요."
                    else "와이파이 위치 추적이 약 3초마다 갱신돼요. 점검이 끝나면 다시 켜 두는 게 배터리에 좋아요.",
                    fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeonButton("개발자 옵션 열기", Modifier.weight(1.4f), secondary = true) { openDevOptions(ctx) }
                    NeonButton("다시 확인", Modifier.weight(1f), secondary = true) {
                        throttled = if (Build.VERSION.SDK_INT >= 30) wm.isScanThrottleEnabled else true
                    }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("MY DEVICES", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                Text("내 기기 ${vm.myDevices.size}개", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Text("내 기기로 표시한 블루투스·같은 망 기기는 경고와 점수 계산에서 빠져요.", fontSize = 13.sp, color = RG.Sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                NeonButton("모두 해제", Modifier.fillMaxWidth(), enabled = vm.myDevices.isNotEmpty(), secondary = true) { vm.clearMine() }
            }
        }
        item {
            NeonButton("사용 방법 다시 보기", Modifier.fillMaxWidth().padding(top = 12.dp), secondary = true, icon = Glyph.HELP) { vm.openGuide() }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.HOME, RG.Dim, 22.dp)
                Text("룸가드 $version", fontSize = 13.sp, color = RG.Sub, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "Pretendard · JetBrains Mono (OFL)\nprivacy-scanner · AirGuard (Apache-2.0) 데이터 참고",
                    fontSize = 11.sp, color = RG.Dim, textAlign = TextAlign.Center, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** 앱 화면 뼈대 — 배경·상태바 여백·하단 메뉴 (스크린샷 테스트에서도 사용) */
@Composable
fun ScreenFrame(tab: Int, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        AuroraBackground()
        Box(Modifier.fillMaxSize().statusBarsPadding()) { content() }
        FloatingNav(if (tab > 5) 0 else tab, {}, Modifier.align(Alignment.BottomCenter))
    }
}

// ── 사용 방법 ────────────────────────────────────────────────────────────

class GuideItem(val g: Glyph, val color: Color, val title: String, val body: String)

val GUIDE = listOf(
    GuideItem(Glyph.LENS, Color(0xFF00E5FF), "렌즈 반사 탐지", "플래시를 껐다 켰다 하면서, 켤 때만 반짝이는 작은 점(카메라 렌즈)을 빨간 표적으로 자동 표시해요. 불을 끄고 가슴 높이에서 천천히 비추세요."),
    GuideItem(Glyph.IR, Color(0xFF7C4DFF), "적외선 탐지", "야간 촬영용 적외선 LED는 눈에 안 보이지만 카메라 화면엔 보라·흰빛으로 보여요. 어두운 곳에서 써 주세요. TV 리모컨으로 카메라가 적외선을 보는지 먼저 테스트할 수 있어요."),
    GuideItem(Glyph.MAGNET, Color(0xFF22C55E), "전자기 탐지", "전자기기 근처에선 자기장이 커져요. 벽, 거울 뒤, 구멍에 폰을 가까이 대면 Level 1~5로 보여줘요. 단계가 높을수록 안에 전자기기가 있을 가능성이 커요."),
    GuideItem(Glyph.WIFI, Color(0xFF00E5FF), "와이파이 탐지", "주변 와이파이 이름과 대략적인 거리를 보여주고, 이름을 숨긴 와이파이와 카메라가 띄운 핫스팟은 따로 강조해요. 연결한 와이파이가 해킹·변조됐는지도 검사해요."),
    GuideItem(Glyph.NET, Color(0xFFFFC24D), "같은 망 기기 탐지", "숙소 와이파이에 붙어 있는 IP 카메라를 카메라 포트, 영상 스트리밍 응답, 기기 이름으로 찾아요."),
    GuideItem(Glyph.BLE, Color(0xFF7AA2FF), "블루투스 탐지", "에어태그·스마트태그 같은 추적기와 수상한 기기를 찾고, 위치 추적으로 숨긴 곳까지 따라갈 수 있어요."),
    GuideItem(Glyph.SPARK, Color(0xFFB388FF), "AI 사진 분석", "방을 찍으면 Gemini가 몰카를 숨기기 쉬운 물건을 찾아 번호로 표시해요. 설정에서 API 키를 넣어야 써요."),
)

@Composable
fun GuideScreen(onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(RG.Bg.copy(alpha = 0.97f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        AuroraBackground()
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 140.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
                    GlyphIcon(Glyph.HELP, RG.Cyan, 22.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("HOW IT WORKS", fontSize = 11.sp, letterSpacing = 3.sp, color = RG.Cyan, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
                }
                Text("사용 방법", fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "룸가드는 ${GUIDE.size}가지 방법으로 불법 촬영기기와 추적기를 찾도록 도와드려요. 측정한 데이터는 숫자와 경고 메시지로 보여줘요.",
                    fontSize = 15.sp, color = RG.Sub, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
            }
            items(GUIDE.size) { i ->
                val it = GUIDE[i]
                GlassCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(it.color.copy(alpha = 0.14f))
                                .border(1.dp, it.color.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(it.g, it.color, 22.dp) }
                        Spacer(Modifier.width(12.dp))
                        Text("${i + 1}", fontSize = 13.sp, color = it.color, fontFamily = Mono, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(it.title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(it.body, fontSize = 14.sp, color = RG.Sub, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(top = 12.dp), glow = Level.DANGER.color(), padding = 18.dp) {
                    Text(
                        "앱에 표시된다고 해서 100% 몰래카메라가 있다는 뜻은 아니에요. 반대로 아무것도 안 나와도 완전히 안심할 수는 없어요.",
                        fontSize = 15.sp, lineHeight = 22.sp,
                    )
                    Text(
                        buildAnnotatedString {
                            append("의심되는 곳은 ")
                            withStyle(SpanStyle(color = Level.DANGER.color(), fontWeight = FontWeight.Black)) { append("“직접”") }
                            append(" 살펴보세요.")
                        },
                        fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, RG.Bg, RG.Bg)))
                .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = 16.dp),
        ) {
            NeonButton("시작하기", Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}
