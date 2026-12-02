package com.apksignerpro

import android.content.Intent
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.documentfile.provider.DocumentFile
import com.apksignerpro.data.HistoryEntry
import com.apksignerpro.data.DeveloperConfig
import com.apksignerpro.data.KeystoreEntry
import com.apksignerpro.data.LocalRepository
import com.apksignerpro.data.Profile
import com.apksignerpro.signing.ApkSigningEngine
import com.apksignerpro.signing.SignResult
import com.apksignerpro.signing.VerifyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialDark = (getSharedPreferences("local_records", 0).getString("theme", "dark") ?: "dark") != "light"
        window.statusBarColor = if (initialDark) android.graphics.Color.rgb(9, 11, 18) else android.graphics.Color.rgb(245, 246, 250)
        window.navigationBarColor = window.statusBarColor
        setContent {
            val prefs = getSharedPreferences("local_records", 0)
            var theme by remember { mutableStateOf(prefs.getString("theme", "dark") ?: "dark") }
            var language by remember { mutableStateOf(prefs.getString("language", "ar") ?: "ar") }
            var showSplash by remember { mutableStateOf(true) }
            val systemDark = isSystemInDarkTheme()
            LaunchedEffect(Unit) { delay(1200); showSplash = false }
            SideEffect {
                val dark = when (theme) { "light" -> false; "system" -> systemDark; else -> true }
                val bars = if (dark) android.graphics.Color.rgb(9, 11, 18) else android.graphics.Color.rgb(245, 246, 250)
                window.statusBarColor = bars
                window.navigationBarColor = bars
                if (Build.VERSION.SDK_INT >= 26) window.decorView.systemUiVisibility = if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            CompositionLocalProvider(LocalEnglish provides (language == "en"), LocalLayoutDirection provides if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl) {
                SignerTheme(theme) {
                    if (showSplash) SignerSplash(language == "en") else SignerApp(theme, language, { next -> theme = next; prefs.edit().putString("theme", next).apply() }, { next -> language = next; prefs.edit().putString("language", next).apply() })
                }
            }
        }
    }
}

@Composable
private fun SignerSplash(isEnglish: Boolean) {
    val pulse = rememberInfiniteTransition(label = "splash-pulse")
    val scale by pulse.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "logo-pulse")
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = .18f), MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp), modifier = Modifier.padding(32.dp)) {
                Box(Modifier.size(104.dp).scale(scale).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(30.dp)).border(BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .42f)), RoundedCornerShape(30.dp)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher), contentDescription = "APK Signer Pro", modifier = Modifier.size(76.dp))
                }
                Text("APK Signer Pro", color = MaterialTheme.colorScheme.onBackground, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text(if (isEnglish) "Secure signing, right on your device" else "توقيع آمن، مباشرةً على جهازك", color = MaterialTheme.colorScheme.onBackground.copy(alpha = .68f), fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(Modifier.width(156.dp), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Text(if (isEnglish) "Preparing your workspace…" else "جارٍ تجهيز مساحة العمل…", color = MaterialTheme.colorScheme.onBackground.copy(alpha = .56f), fontSize = 12.sp)
            }
        }
    }
}

private enum class Screen(val title: String) {
    HOME("الرئيسية"), INSTALLED("التطبيقات المثبتة"), KEYSTORES("مدير keystore"), PROFILES("ملفات التوقيع"),
    BATCH("توقيع جماعي"), VERIFY("التحقق من APK"), HISTORY("السجل"), FILES("الملفات"), SETTINGS("الإعدادات"), ABOUT("حول التطبيق"), SUPPORT("الدعم")
}

private val LocalEnglish = compositionLocalOf { false }
private val englishText = mapOf(
    "الرئيسية" to "Home", "التطبيقات المثبتة" to "Installed apps", "مدير keystore" to "Keystore manager", "ملفات التوقيع" to "Signing profiles", "توقيع جماعي" to "Batch signing", "السجل" to "History", "الملفات" to "Files", "الإعدادات" to "Settings", "حول التطبيق" to "About", "الدعم" to "Support",
    "توقيع محلي آمن" to "Private on-device signing", "التوقيع التلقائي أو keystore خاص بك مع تحقق حقيقي بعد العملية." to "Sign with the automatic identity or your own keystore, then verify the result.", "اختر APK" to "Choose APK", "وقّع الآن" to "Sign now", "طريقة التوقيع" to "Signing method", "تلقائي" to "Automatic", "Keystore خاص" to "My keystores", "إنشاء جديد" to "Create new", "استيراد ملف" to "Import keystore", "ملفات التوقيع المحفوظة" to "Saved signing profiles",
    "مخططات التوقيع" to "Signature schemes", "تحقق من التوقيع" to "Verify signature", "التطبيقات" to "Apps", "ملفاتي" to "My files", "Keystores" to "Keystores", "الملفات الشخصية" to "Profiles", "توقيع جماعي" to "Batch", "تم التوقيع والتحقق بنجاح" to "Signed and verified", "تثبيت" to "Install", "مشاركة" to "Share", "إزالة" to "Remove", "ابحث باسم التطبيق أو الحزمة" to "Search apps or package name", "عرض تطبيقات النظام" to "Show system apps", "اختيار" to "Select", "دفعة" to "Add to batch", "Split" to "Split APK",
    "إنشاء" to "Create", "استيراد" to "Import", "لا توجد ملفات keystore محفوظة بعد" to "No saved keystores yet", "أمان التخزين" to "Storage security", "إضافة ملفات" to "Add files", "مسح القائمة" to "Clear list", "وقّع المجموعة" to "Sign batch", "مشاركة النتائج الناجحة" to "Share successful files", "إعادة محاولة الملفات الفاشلة" to "Retry failed files", "حفظ الإعداد الحالي كملف توقيع" to "Save current settings as a profile", "تصدير CSV" to "Export CSV", "مسح السجل" to "Clear history", "اختيار مجلد" to "Choose folder", "المظهر" to "Appearance", "الوضع الداكن أو الفاتح أو حسب النظام" to "Dark, light, or follow system", "داكن" to "Dark", "فاتح" to "Light", "النظام" to "System", "تحديد مجلد إخراج إضافي" to "Choose an additional output folder",
    "Auto Signer" to "Auto Signer", "استخدام الهوية والإعداد المحددين مع تأكيد الضغط" to "Use the selected signing identity after you tap Sign", "إعادة فحص الناتج" to "Recheck signed output", "الاهتزاز اللمسي" to "Haptic feedback", "إعادة تعيين الهوية التلقائية" to "Reset automatic identity", "إدارة keystores" to "Manage keystores", "سجل التوقيع" to "Signing history", "المطور والدعم" to "Developer and support", "مراسلة المطور" to "Contact developer", "موقع المطور" to "Developer website", "تيليجرام" to "Telegram", "الدعم الفني" to "Contact support", "حول التطبيق" to "About this app", "مركز الدعم" to "Support center", "إرسال بلاغ أو اقتراح" to "Report a problem or suggest a feature", "مشاركة التطبيق" to "Share this app",
    "إنشاء Keystore PKCS12" to "Create PKCS12 keystore", "اسم keystore" to "Keystore name", "كلمة المرور (6 أحرف فأكثر)" to "Password (at least 6 characters)", "الاسم الشائع" to "Common name", "المؤسسة" to "Organization", "الدولة ISO" to "Country (ISO)", "إنشاء وحفظ" to "Create and save", "إلغاء" to "Cancel", "استيراد Keystore" to "Import keystore", "اسم الملف" to "Name", "كلمة مرور keystore" to "Keystore password", "تحقق وحفظ" to "Validate and save", "حفظ ملف توقيع" to "Save signing profile", "اسم الملف الشخصي" to "Profile name", "حفظ" to "Save", "تصدير keystore" to "Export keystore", "أدخل كلمة المرور للتحقق" to "Enter password to unlock and export", "متابعة" to "Continue", "إعادة تسمية keystore" to "Rename keystore", "الاسم الجديد" to "New name", "تأكيد الحذف" to "Confirm deletion", "حذف" to "Delete", "استخدم للتوقيع" to "Use for signing", "إعادة تسمية" to "Rename", "تصدير" to "Export", "تطبيق" to "Apply", "جارٍ التنفيذ" to "Working", "إلغاء بعد الملف الجاري" to "Cancel after current file",
    "اللغة" to "Language", "العربية" to "Arabic", "الإصدار" to "Version", "الخصوصية" to "Privacy", "المطور" to "Developer", "الميزات" to "Features", "فارغ حالياً" to "Nothing here yet", "تفاصيل" to "Details", "APK Signer Pro" to "APK Signer Pro", "توقيع وإدارة محلية لملفات APK" to "On-device APK signing and management", "ملف APK غير صالح أو غير قابل للقراءة" to "Invalid or unreadable APK", "الملفات التي ستوقّع لاحقاً لن تكون قابلة كتحديث للملفات الموقعة بالهوية القديمة." to "Future APKs signed with a reset identity cannot update apps signed with the old identity.",
    "التحقق من APK" to "Verify APK", "اختر APK للتحقق" to "Choose APK to verify", "التحقق من التوقيع" to "Signature verification", "توقيع APK الآن" to "Sign APK", "التوقيع التلقائي" to "Automatic signing", "وقّع APK الآن" to "Sign APK now", "تنبيه" to "Notice", "التطبيقات المثبتة" to "Installed apps", "المطور والدعم" to "Developer and support", "إعادة تعيين الهوية التلقائية" to "Reset automatic identity", "اسم الملف الشخصي" to "Profile name", "تأكيد كلمة المرور" to "Confirm password", "إنشاء كلمة مرور قوية" to "Generate a strong password", "قوة كلمة المرور" to "Password strength", "إرفاق V4 .idsig" to "Attach V4 .idsig", "إيقاف مؤقت" to "Pause", "استئناف" to "Resume", "إلغاء بعد الملف الجاري" to "Cancel after current file", "تصدير تقرير المجموعة" to "Export batch report", "الكل" to "All", "ناجح" to "Succeeded", "فاشل" to "Failed", "ابحث في السجل" to "Search history", "ابحث في الملفات" to "Search files", "الأحدث" to "Newest", "الاسم" to "Name", "الحجم" to "Size", "تفاصيل الشهادة" to "Certificate details", "بيانات شهادة X.509" to "X.509 certificate details", "الشهادة" to "Certificate", "عرض" to "View", "إغلاق" to "Close", "إعادة تسمية APK" to "Rename APK", "قالب اسم الملف" to "Filename template", "استخدم {name} و {timestamp}" to "Use {name} and {timestamp}", "مسح الملفات المؤقتة" to "Clear temporary files", "استخدام التخزين" to "Storage usage",
    "تستخدم الهوية التلقائية شهادة منفصلة؛ لن تحافظ على هوية توقيع تطبيق آخر." to "Automatic signing uses a separate certificate and does not preserve another app's signing identity.", "تُحفظ نسخ keystore داخل مساحة التطبيق بعد تشفيرها بمفتاح AES-GCM محفوظ في Android Keystore. كلمة المرور لا تُحفظ؛ أدخلها عند التوقيع." to "Keystore copies are encrypted at rest with an AES-GCM key from Android Keystore. Passwords are not saved; enter one when signing.", "تعمل الملفات محلياً دون رفع APK أو keystore. الهوية الجديدة لا تطابق شهادة التطبيق الأصلي ولا تسمح عادةً بتحديثه." to "Files are processed locally. A new identity differs from the original app certificate and normally cannot update that app.", "نجاح التحقق يثبت سلامة التوقيع والهوية فقط، ولا يثبت أن التطبيق آمن." to "Verification confirms signature integrity and identity only; it does not establish that an app is safe.", "يمكن استخراج كل أجزاء التطبيق المقسّم وتوقيعها معاً؛ اختر ملف keystore الأصلي إذا أردت الحفاظ على قابلية التحديث." to "All installed split components can be extracted and signed together. Use the original keystore to preserve update compatibility."
)

@Composable
private fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE
) {
    val english = LocalEnglish.current
    val translated = if (english) localizeDynamic(text) else text
    androidx.compose.material3.Text(text = translated, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        letterSpacing = letterSpacing, lineHeight = lineHeight, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

private fun localizeDynamic(text: String): String = englishText[text] ?: when {
    text.startsWith("جارٍ توقيع ") -> "Signing ${text.removePrefix("جارٍ توقيع ")}"
    text.startsWith("تم اختيار ") -> "Selected ${text.removePrefix("تم اختيار ")}"
    text.startsWith("تم نسخ APK من ") -> "Copied APK from ${text.removePrefix("تم نسخ APK من ")}"
    text.startsWith("تعذر قراءة APK:") -> "Could not read APK: ${text.substringAfter(':')}"
    text.startsWith("تعذر التحقق:") -> "Could not verify: ${text.substringAfter(':')}"
    text.startsWith("فشل التوقيع:") -> "Signing failed: ${text.substringAfter(':')}"
    text.startsWith("التقدم ") -> "Progress ${text.removePrefix("التقدم ")}"
    text.startsWith("الانتهاء:") -> "Finished:${text.substringAfter(':')}"
    else -> text
}

private data class InstalledApp(val info: ApplicationInfo, val label: String, val version: String, val size: Long, val split: Boolean)
private data class ApkPart(val file: File, val packageName: String, val splitName: String?, val versionCode: Long)

@Composable
private fun SignerTheme(themeName: String, content: @Composable () -> Unit) {
    val isDark = when (themeName) { "light" -> false; "system" -> isSystemInDarkTheme(); else -> true }
    val scheme = if (isDark) darkColorScheme(primary = Color(0xFF98A5FF), secondary = Color(0xFF70E1D0), background = Color(0xFF090B12), surface = Color(0xFF141824), surfaceVariant = Color(0xFF202638))
        else lightColorScheme(primary = Color(0xFF4657B8), secondary = Color(0xFF006B5E), background = Color(0xFFF5F6FA), onBackground = Color(0xFF171A22), surface = Color(0xFF141824), onSurface = Color.White, surfaceVariant = Color(0xFF202638), onSurfaceVariant = Color(0xFFD0D6E2))
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignerApp(themeName: String, language: String, onThemeChange: (String) -> Unit, onLanguageChange: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var screen by remember { mutableStateOf(Screen.HOME) }
    var navigationHistory by remember { mutableStateOf(emptyList<Screen>()) }
    var lastScreen by remember { mutableStateOf(Screen.HOME) }
    BackHandler(enabled = screen != Screen.HOME) {
        val previous = navigationHistory.lastOrNull() ?: Screen.HOME
        navigationHistory = navigationHistory.dropLast(1)
        lastScreen = previous
        screen = previous
    }
    LaunchedEffect(screen) {
        if (screen != lastScreen) {
            navigationHistory = navigationHistory + lastScreen
            lastScreen = screen
        }
    }
    var selectedFiles = remember { mutableStateListOf<File>() }
    var splitInputs by remember { mutableStateOf(emptyList<File>()) }
    var splitLabel by remember { mutableStateOf("") }
    var splitOutputs by remember { mutableStateOf(emptyList<File>()) }
    var batchOutputs by remember { mutableStateOf(listOf<File>()) }
    var batchFailures by remember { mutableStateOf(listOf<File>()) }
    var batchSucceeded by remember { mutableIntStateOf(0) }
    var cancelBatch by remember { mutableStateOf(false) }
    var pauseBatch by remember { mutableStateOf(false) }
    var batchDurationMs by remember { mutableLongStateOf(0L) }
    var selected by remember { mutableStateOf<File?>(null) }
    var signed by remember { mutableStateOf<SignResult?>(null) }
    var verified by remember { mutableStateOf<VerifyResult?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("auto") }
    var stores by remember { mutableStateOf(LocalRepository.keystores(context)) }
    var profiles by remember { mutableStateOf(LocalRepository.profiles(context)) }
    var history by remember { mutableStateOf(LocalRepository.history(context)) }
    var currentStore by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var v1 by remember { mutableStateOf(LocalRepository.setting(context, "scheme_v1", true)) }; var v2 by remember { mutableStateOf(LocalRepository.setting(context, "scheme_v2", true)) }; var v3 by remember { mutableStateOf(LocalRepository.setting(context, "scheme_v3", true)) }; var v4 by remember { mutableStateOf(LocalRepository.setting(context, "scheme_v4", false)) }
    var showImport by remember { mutableStateOf(false) }; var importName by remember { mutableStateOf("") }; var importPassword by remember { mutableStateOf("") }
    var pendingStore by remember { mutableStateOf<ByteArray?>(null) }; var pendingName by remember { mutableStateOf("") }; var pendingType by remember { mutableStateOf("PKCS12") }
    var showCreate by remember { mutableStateOf(false) }; var createName by remember { mutableStateOf("") }; var createAlias by remember { mutableStateOf("release") }
    var createPass by remember { mutableStateOf("") }; var createPassConfirm by remember { mutableStateOf("") }; var showCreatePassword by remember { mutableStateOf(false) }; var createCn by remember { mutableStateOf("") }; var createOrg by remember { mutableStateOf("") }; var createCountry by remember { mutableStateOf("US") }
    var showProfile by remember { mutableStateOf(false) }; var profileName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showExportPassword by remember { mutableStateOf(false) }; var exportId by remember { mutableStateOf("") }; var exportPassword by remember { mutableStateOf("") }; var exportBytes by remember { mutableStateOf<ByteArray?>(null) }; var exportFilename by remember { mutableStateOf("keystore.p12") }
    var renameTarget by remember { mutableStateOf("") }; var renameValue by remember { mutableStateOf("") }
    var renameFileTarget by remember { mutableStateOf<File?>(null) }; var renameFileValue by remember { mutableStateOf("") }
    var certificateStore by remember { mutableStateOf<KeystoreEntry?>(null) }; var certificateAlias by remember { mutableStateOf("") }; var certificatePassword by remember { mutableStateOf("") }; var certificateInfo by remember { mutableStateOf<com.apksignerpro.signing.CertificateDetails?>(null) }
    var autoSigner by remember { mutableStateOf(LocalRepository.setting(context, "auto_signer", true)) }
    var autoVerify by remember { mutableStateOf(LocalRepository.setting(context, "auto_verify", true)) }
    var haptics by remember { mutableStateOf(LocalRepository.setting(context, "haptics", true)) }
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }
    var historySearch by remember { mutableStateOf("") }
    var historyFilter by remember { mutableStateOf("all") }
    var fileSearch by remember { mutableStateOf("") }
    var fileSort by remember { mutableStateOf("date") }
    var outputTemplate by remember { mutableStateOf(context.getSharedPreferences("local_records", 0).getString("output_template", "{name}-signed-{timestamp}.apk") ?: "{name}-signed-{timestamp}.apk") }
    var showSystem by remember { mutableStateOf(false) }

    fun refreshData() { stores = LocalRepository.keystores(context); profiles = LocalRepository.profiles(context); history = LocalRepository.history(context) }
    suspend fun copyUri(uri: Uri, suggested: String): File = withContext(Dispatchers.IO) {
        val safe = suggested.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "input.apk" }
        File(context.cacheDir, "${System.currentTimeMillis()}-$safe").also { dest ->
            context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().buffered().use { input.copyTo(it) } }
                ?: error("تعذر فتح الملف المحدد")
        }
    }

    suspend fun copyInstalledSet(app: InstalledApp): List<File> = withContext(Dispatchers.IO) {
        val sourceFiles = listOf(File(app.info.sourceDir)) + app.info.splitSourceDirs.orEmpty().map(::File)
        require(sourceFiles.size > 1) { "هذا التطبيق لا يحتوي على split APKs." }
        require(sourceFiles.all { it.isFile && it.canRead() }) { "تعذر قراءة أحد ملفات التطبيق المثبت." }
        val root = File(context.cacheDir, "split-${app.info.packageName}-${System.currentTimeMillis()}").apply { mkdirs() }
        sourceFiles.mapIndexed { index, source ->
            val destination = File(root, if (index == 0) "base.apk" else source.name)
            source.inputStream().buffered().use { input -> destination.outputStream().buffered().use(input::copyTo) }
            destination
        }
    }

    suspend fun selectInstalledSplit(app: InstalledApp) {
        busy = true
        runCatching { withContext(Dispatchers.IO) { validateSplitFiles(context, copyInstalledSet(app)) } }
            .onSuccess { parts -> splitInputs = parts.map { it.file }; splitLabel = app.label; splitOutputs = emptyList(); selected = null; screen = Screen.HOME; message = "تم تجهيز ${parts.size} أجزاء من ${app.label} للتوقيع معاً." }
            .onFailure { message = "تعذر تجهيز مجموعة التطبيق: ${it.localizedMessage}" }
        busy = false
    }

    suspend fun signSplitSet(inputs: List<File>, label: String): List<File> {
        require(inputs.size >= 2) { "اختر ملف base وجزء split واحداً على الأقل." }
        require(mode != "auto" || autoSigner) { "Auto Signer متوقف. فعّله من الإعدادات أو اختر keystore مخصصاً." }
        val parts = withContext(Dispatchers.IO) { validateSplitFiles(context, inputs) }
        val engine = ApkSigningEngine(context)
        val material = if (mode == "auto") null else withContext(Dispatchers.IO) { LocalRepository.signingMaterial(context, currentStore, alias, password.toCharArray()) }
        val identityName = if (mode == "auto") "التوقيع التلقائي" else stores.firstOrNull { it.id == currentStore }?.name ?: "Keystore"
        val stamp = System.currentTimeMillis().toString()
        val safeGroup = label.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "split-app" }
        val signedRoot = File(context.getExternalFilesDir(null), "Signed").apply { mkdirs() }
        val groupDir = File(signedRoot, "$safeGroup-$stamp").apply { mkdirs() }
        val outputs = mutableListOf<File>()
        try {
            for ((index, part) in parts.withIndex()) {
                progress = "توقيع جزء ${index + 1}/${parts.size}: ${part.file.name}"
                val output = File(groupDir, part.file.name)
                val result = withContext(Dispatchers.IO) { engine.sign(part.file, output, material, v1, v2, v3, v4) }
                check(result.verified && (!autoVerify || withContext(Dispatchers.IO) { engine.verify(output).verified })) { "فشل التحقق من الجزء ${part.file.name}" }
                outputs.add(output)
            }
        } catch (failure: Exception) {
            withContext(Dispatchers.IO) { groupDir.deleteRecursively() }
            throw failure
        }
        outputs.forEachIndexed { index, output ->
            val relativePath = output.relativeTo(signedRoot).path
            val part = parts[index]
            LocalRepository.addHistory(context, HistoryEntry(UUID.randomUUID().toString(), "${label} • ${part.splitName ?: "base"}", relativePath, System.currentTimeMillis(), identityName, true, "Split set • V1=$v1, V2=$v2, V3=$v3, V4=$v4"))
        }
        runCatching { withContext(Dispatchers.IO) { copySplitSetToSelectedTree(context, groupDir.name, outputs) } }
            .onFailure { message = "تم حفظ المجموعة والتحقق منها؛ تعذر نسخها للمجلد الخارجي: ${it.localizedMessage}" }
        refreshData()
        return outputs
    }

    suspend fun signFile(file: File, identityLabel: String = if (mode == "auto") "التوقيع التلقائي" else stores.firstOrNull { it.id == currentStore }?.name ?: "Keystore") : SignResult {
        require(mode != "auto" || autoSigner) { "Auto Signer متوقف. فعّله من الإعدادات أو اختر keystore مخصصاً." }
        val engine = ApkSigningEngine(context)
        val material = if (mode == "auto") null else withContext(Dispatchers.IO) { LocalRepository.signingMaterial(context, currentStore, alias, password.toCharArray()) }
        val outDir = File(context.getExternalFilesDir(null), "Signed").apply { mkdirs() }
        val stamp = System.currentTimeMillis().toString()
        val chosenName = outputTemplate.replace("{name}", file.nameWithoutExtension).replace("{timestamp}", stamp).replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "signed-$stamp.apk" }
        val output = File(outDir, if (chosenName.endsWith(".apk", true)) chosenName else "$chosenName.apk")
        val result = withContext(Dispatchers.IO) { engine.sign(file, output, material, v1, v2, v3, v4) }
        if (autoVerify) check(withContext(Dispatchers.IO) { engine.verify(output).verified }) { "تم إنشاء الملف لكن فشل التحقق من التوقيع الناتج" }
        withContext(Dispatchers.IO) { copyToSelectedTree(context, output); result.idsigFile?.takeIf { it.isFile }?.let { copyToSelectedTree(context, it) } }
        LocalRepository.addHistory(context, HistoryEntry(UUID.randomUUID().toString(), file.name, output.name, System.currentTimeMillis(), identityLabel, true, "V1=$v1, V2=$v2, V3=$v3, V4=$v4"))
        refreshData(); return result
    }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            runCatching { copyUri(uri, "selected.apk") }.onSuccess { selected = it; signed = null; verified = null; message = "تم اختيار ${it.name}" }
                .onFailure { message = "تعذر قراءة APK: ${it.localizedMessage}" }
            busy = false
        }
    }
    val multiplePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val imported = mutableListOf<File>()
            uris.forEachIndexed { i, uri -> runCatching { copyUri(uri, "batch-${i + 1}.apk") }.onSuccess(imported::add) }
            selectedFiles.clear(); selectedFiles.addAll(imported); screen = Screen.BATCH
            message = "تمت إضافة ${imported.size} ملفات إلى قائمة التوقيع الجماعي"; busy = false
        }
    }
    val splitPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            runCatching {
                val copied = uris.mapIndexed { index, uri ->
                    val originalName = DocumentFile.fromSingleUri(context, uri)?.name ?: "split-$index.apk"
                    copyUri(uri, originalName)
                }
                withContext(Dispatchers.IO) { validateSplitFiles(context, copied) }
            }.onSuccess { parts ->
                splitInputs = parts.map { it.file }
                val first = parts.first()
                val archive = context.packageManager.getPackageArchiveInfo(first.file.absolutePath, 0)
                splitLabel = archive?.applicationInfo?.let { info -> info.sourceDir = first.file.absolutePath; info.publicSourceDir = first.file.absolutePath; context.packageManager.getApplicationLabel(info).toString() } ?: archive?.packageName ?: "APK split set"
                splitOutputs = emptyList()
                message = "تم فحص المجموعة: ${parts.size} ملفات لنفس التطبيق، وتتضمن base وsplit."
            }.onFailure { message = "مجموعة split غير مكتملة أو غير متوافقة: ${it.localizedMessage}" }
            busy = false
        }
    }
    val storePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "imported-keystore"
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذر فتح الملف") }
                pendingStore = bytes; pendingName = name.substringBeforeLast('.', name); pendingType = when (name.substringAfterLast('.', "").lowercase()) { "jks" -> "JKS"; else -> "PKCS12" }
                importName = pendingName; showImport = true
            }.onFailure { message = "تعذر قراءة keystore: ${it.localizedMessage}" }
        }
    }
    val v4Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val apk = selected
        if (uri != null && apk != null) scope.launch { runCatching { val temp = copyUri(uri, "selected.idsig"); temp.copyTo(File(apk.absolutePath + ".idsig"), true); temp.delete() }.onSuccess { message = "تم ربط ملف V4 المساعد بهذا APK." }.onFailure { message = "تعذر قراءة idsig: ${it.localizedMessage}" } }
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION); context.getSharedPreferences("local_records", 0).edit().putString("output_tree", uri.toString()).apply(); message = "سيُنسخ كل ناتج موقع إلى المجلد المحدد، مع الاحتفاظ بنسخة داخل مجلد التطبيق." }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val data = exportBytes
        if (uri != null && data != null) scope.launch { runCatching { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(data) } ?: error("تعذر إنشاء ملف التصدير") } }.onSuccess { message = "تم تصدير keystore إلى الموقع المحدد" }.onFailure { message = "تعذر تصدير keystore: ${it.localizedMessage}" }; data.fill(0); exportBytes = null }
        else { data?.fill(0); exportBytes = null }
    }

    LaunchedEffect(screen, showSystem) {
        if (screen == Screen.INSTALLED && installed.isEmpty()) installed = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getInstalledPackages(0).mapNotNull { p ->
                    val ai = p.applicationInfo ?: return@mapNotNull null
                    val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    if (!showSystem && isSystem) return@mapNotNull null
                    InstalledApp(ai, context.packageManager.getApplicationLabel(ai).toString(), p.versionName ?: "—", File(ai.sourceDir).length(), !ai.splitSourceDirs.isNullOrEmpty())
                }.sortedBy { it.label.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        NavigationBar(containerColor = Color(0xFF111521)) {
            listOf(Screen.HOME to Icons.Rounded.Home, Screen.INSTALLED to Icons.Rounded.Apps, Screen.BATCH to Icons.Rounded.SelectAll, Screen.SETTINGS to Icons.Rounded.Settings).forEach { (item, icon) ->
                NavigationBarItem(selected = screen == item, onClick = { screen = item }, icon = { Icon(icon, null) }, label = { Text(item.title, fontSize = 10.sp) })
            }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Header(screen.title) { screen = Screen.SETTINGS } }
            when (screen) {
                Screen.HOME -> {
                    item { HeroCard(onSelect = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, onSign = {
                        if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val file = selected
                        if (file == null) { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }
                        else scope.launch { busy = true; message = "جارٍ توقيع ${file.name}"; runCatching { signFile(file) }.onSuccess { signed = it; message = "نجح التوقيع والتحقق" }.onFailure { message = "فشل التوقيع: ${it.localizedMessage}" }; busy = false }
                    }) }
                    selected?.let { file -> item { ApkCard(context, file, onRemove = { selected = null }, onV4 = { v4Picker.launch(arrayOf("application/octet-stream")) }, onVerify = {
                        scope.launch { busy = true; runCatching { withContext(Dispatchers.IO) { ApkSigningEngine(context).verify(file) } }.onSuccess { verified = it; message = if (it.verified) "توقيع صالح" else "لم يتم التحقق من توقيع صالح" }.onFailure { message = "تعذر التحقق: ${it.localizedMessage}" }; busy = false }
                    }) } }
                    item { SchemeCard(v1, v2, v3, v4, { v1 = it; LocalRepository.setSetting(context, "scheme_v1", it) }, { v2 = it; LocalRepository.setSetting(context, "scheme_v2", it) }, { v3 = it; LocalRepository.setSetting(context, "scheme_v3", it) }, { v4 = it; LocalRepository.setSetting(context, "scheme_v4", it) }) }
                    item { IdentityCard(mode, { mode = it }, stores, currentStore, { entry -> currentStore = entry.id; alias = entry.aliases.firstOrNull().orEmpty(); mode = "store" }, alias, { alias = it }, password, { password = it }, onCreate = { showCreate = true }, onImport = { storePicker.launch(arrayOf("application/octet-stream", "application/x-pkcs12", "application/x-java-keystore")) }, profiles, onProfile = { profile -> currentStore = profile.keystoreId; alias = profile.alias; v1 = profile.v1; v2 = profile.v2; v3 = profile.v3; v4 = profile.v4; mode = if (profile.keystoreId == "auto") "auto" else "store"; message = "تم تطبيق الملف الشخصي ${profile.name}" }) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { QuickAction("التطبيقات", Icons.Rounded.Apps) { screen = Screen.INSTALLED }; QuickAction("Keystores", Icons.Rounded.Key) { screen = Screen.KEYSTORES }; QuickAction("ملفاتي", Icons.Rounded.Folder) { screen = Screen.FILES } } }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { QuickAction("السجل", Icons.Rounded.History) { screen = Screen.HISTORY }; QuickAction("الملفات الشخصية", Icons.Rounded.Bookmarks) { screen = Screen.PROFILES }; QuickAction("توقيع جماعي", Icons.Rounded.SelectAll) { screen = Screen.BATCH } } }
                    item { QuickAction("التحقق من APK", Icons.Rounded.FactCheck) { screen = Screen.VERIFY } }
                    item { OutlinedButton(onClick = { splitPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.SelectAll, null); Spacer(Modifier.width(8.dp)); Text("اختيار مجموعة Split APK") } }
                    if (splitInputs.isNotEmpty()) item {
                        SplitSetCard(splitLabel, splitInputs, enabled = !busy, onClear = { splitInputs = emptyList(); splitLabel = ""; splitOutputs = emptyList() }, onSign = {
                            scope.launch {
                                busy = true; message = "توقيع جميع أجزاء $splitLabel"; splitOutputs = emptyList()
                                runCatching { signSplitSet(splitInputs, splitLabel) }.onSuccess { splitOutputs = it; message = "اكتمل توقيع المجموعة والتحقق من ${it.size} ملفات." }.onFailure { message = "فشل توقيع مجموعة split: ${it.localizedMessage}" }
                                progress = ""; busy = false
                            }
                        })
                    }
                    if (splitOutputs.isNotEmpty()) item { SplitOutputCard(splitOutputs, enabled = !busy, onInstall = {
                        scope.launch {
                            busy = true
                            runCatching { withContext(Dispatchers.IO) { installSplitSet(context, splitOutputs) } }
                                .onSuccess { message = "تم إرسال المجموعة إلى مثبت Android؛ أكّد الطلب الظاهر على الشاشة." }
                                .onFailure { message = "تعذر بدء تثبيت المجموعة: ${it.localizedMessage}" }
                            busy = false
                        }
                    }, onShare = { shareFiles(context, splitOutputs) }) }
                    signed?.let { item { ResultCard(it, onShare = { shareFile(context, it.file) }, onInstall = { installFile(context, it.file) }) } }
                    verified?.let { item { InfoCard(if (it.verified) "APK سليم وموقّع" else "تعذر التحقق من التوقيع", "V1 ${it.v1} • V2 ${it.v2} • V3 ${it.v3} • V4 ${it.v4}\n${it.certificates.joinToString("\n") { cert -> certificateSummary(cert) }}\n${it.errors.take(2).joinToString()} ") } }
                }
                Screen.INSTALLED -> {
                    item { OutlinedTextField(appSearch, { appSearch = it }, Modifier.fillMaxWidth(), label = { Text("ابحث باسم التطبيق أو الحزمة") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }) }
                    item { Row(verticalAlignment = Alignment.CenterVertically) { Switch(showSystem, { showSystem = it; installed = emptyList() }); Text("عرض تطبيقات النظام", Modifier.padding(start = 8.dp)) } }
                    item { Text("يمكن استخراج التطبيق كاملاً: عند اختيار تطبيق split تُنسخ base وجميع أجزائه، ثم توقّع وتثبّت أو تشارك المجموعة معاً.", color = Color(0xFFADB7C9), fontSize = 12.sp) }
                    items(installed.filter { it.label.contains(appSearch, true) || it.info.packageName.contains(appSearch, true) }) { app -> InstalledRow(app, onSelect = {
                        if (app.split) scope.launch { selectInstalledSplit(app) }
                        else scope.launch { busy = true; runCatching { withContext(Dispatchers.IO) { File(context.cacheDir, "installed-${app.info.packageName}.apk").also { File(app.info.sourceDir).copyTo(it, true) } } }.onSuccess { selected = it; screen = Screen.HOME; message = "تم نسخ APK من ${app.label}" }.onFailure { message = "تعذر استخراج APK: ${it.localizedMessage}" }; busy = false }
                    }, onBatch = {
                        if (app.split) scope.launch { selectInstalledSplit(app) }
                        else scope.launch { runCatching { withContext(Dispatchers.IO) { File(context.cacheDir, "installed-${app.info.packageName}.apk").also { File(app.info.sourceDir).copyTo(it, true) } } }.onSuccess { file -> if (selectedFiles.none { it.name == file.name }) selectedFiles.add(file); screen = Screen.BATCH; message = "أضيف ${app.label} إلى الدفعة" }.onFailure { message = "تعذر نسخ التطبيق: ${it.localizedMessage}" } }
                    }) }
                }
                Screen.KEYSTORES -> {
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { showCreate = true }) { Icon(Icons.Rounded.Add, null); Text("إنشاء") }; OutlinedButton(onClick = { storePicker.launch(arrayOf("application/octet-stream", "application/x-pkcs12", "application/x-java-keystore")) }) { Icon(Icons.Rounded.FileOpen, null); Text("استيراد") } } }
                    if (stores.isEmpty()) item { EmptyCard("لا توجد ملفات keystore محفوظة بعد") }
                    items(stores) { entry -> KeystoreCard(entry, onUse = { currentStore = entry.id; alias = entry.aliases.firstOrNull().orEmpty(); mode = "store"; screen = Screen.HOME }, onDelete = { confirmDelete = entry.id to entry.name }, onRename = { renameTarget = entry.id; renameValue = entry.name }, onExport = { exportId = entry.id; exportFilename = entry.name + if (entry.type == "JKS") ".jks" else ".p12"; showExportPassword = true }, onDetails = { certificateStore = entry; certificateAlias = entry.aliases.firstOrNull().orEmpty() }) }
                    item { InfoCard("أمان التخزين", "تُحفظ نسخ keystore داخل مساحة التطبيق بعد تشفيرها بمفتاح AES-GCM محفوظ في Android Keystore. كلمة المرور لا تُحفظ؛ أدخلها عند التوقيع.") }
                }
                Screen.BATCH -> {
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { multiplePicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }) { Icon(Icons.Rounded.Add, null); Text("إضافة ملفات") }; OutlinedButton(onClick = { selectedFiles.clear() }) { Text("مسح القائمة") } } }
                    item { Text("${selectedFiles.size} بانتظار المعالجة • نجح $batchSucceeded • فشل ${batchFailures.size} • ${batchDurationMs / 1000}s", color = Color(0xFFADB7C9)) }
                    items(selectedFiles.toList()) { file -> FileRow(file, onRemove = { selectedFiles.remove(file) }, onShare = null, onInstall = null) }
                    if (selectedFiles.isNotEmpty()) item {
                        Button(enabled = !busy, onClick = { scope.launch {
                            busy = true; cancelBatch = false; pauseBatch = false; val batchStarted = System.currentTimeMillis(); var ok = 0; val failedItems = mutableListOf<File>(); val successfulItems = mutableListOf<File>()
                            batchOutputs = emptyList(); batchFailures = emptyList(); batchSucceeded = 0
                            for ((i, file) in selectedFiles.toList().withIndex()) {
                                while (pauseBatch && !cancelBatch) delay(150)
                                if (cancelBatch) break
                                progress = "جارٍ توقيع ${i + 1}/${selectedFiles.size}: ${file.name}"
                                runCatching { signFile(file) }.onSuccess { ok++; successfulItems.add(it.file) }.onFailure { failedItems.add(file); LocalRepository.addHistory(context, HistoryEntry(UUID.randomUUID().toString(), file.name, "", System.currentTimeMillis(), if (mode == "auto") "التلقائي" else alias, false, it.localizedMessage ?: "فشل التوقيع")) }
                                batchSucceeded = ok; batchFailures = failedItems.toList(); batchOutputs = successfulItems.toList()
                                message = "التقدم ${i + 1}/${selectedFiles.size}: نجح $ok • فشل ${failedItems.size}"
                            }
                            batchDurationMs = System.currentTimeMillis() - batchStarted
                            refreshData(); progress = ""; if (cancelBatch) message = "أُلغي ما تبقى من الدفعة بعد انتهاء الملف الجاري."; busy = false
                        } }, modifier = Modifier.fillMaxWidth().height(54.dp)) { if (busy) CircularProgressIndicator(Modifier.size(18.dp)) else Icon(Icons.Rounded.Draw, null); Spacer(Modifier.width(8.dp)); Text(if (busy) progress else "وقّع المجموعة") }
                    }
                    items(batchOutputs) { output -> FileRow(output, onRemove = { output.delete(); File(output.absolutePath + ".idsig").delete(); batchOutputs = batchOutputs - output }, onShare = { shareFile(context, output) }, onInstall = { installFile(context, output) }) }
                    if (batchOutputs.isNotEmpty()) item { OutlinedButton(onClick = { shareFiles(context, batchOutputs) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Share, null); Text("مشاركة ${batchOutputs.size} ملفات ناجحة") } }
                    if (batchOutputs.isNotEmpty()) item { TextButton(onClick = { val report = buildString { appendLine("source,output,result"); batchOutputs.forEach { appendLine("${it.nameWithoutExtension},${it.name},success") }; batchFailures.forEach { appendLine("${it.name},,failed") } }; shareFile(context, File(context.cacheDir, "batch-report.csv").apply { writeText(report) }, "text/csv") }) { Text("تصدير تقرير المجموعة") } }
                    if (batchFailures.isNotEmpty()) item { OutlinedButton(enabled = !busy, onClick = { selectedFiles.clear(); selectedFiles.addAll(batchFailures); message = "أصبحت الملفات الفاشلة جاهزة لإعادة المحاولة" }) { Icon(Icons.Rounded.Refresh, null); Text("إعادة محاولة الملفات الفاشلة") } }
                }
                Screen.VERIFY -> {
                    item { Button(onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.FolderOpen, null); Text("اختر APK للتحقق") } }
                    selected?.let { file -> item { ApkCard(context, file, onRemove = { selected = null; verified = null }, onV4 = { v4Picker.launch(arrayOf("application/octet-stream")) }, onVerify = { scope.launch { busy = true; runCatching { withContext(Dispatchers.IO) { ApkSigningEngine(context).verify(file) } }.onSuccess { verified = it }.onFailure { message = "تعذر التحقق: ${it.localizedMessage}" }; busy = false } }) } }
                    verified?.let { result -> item { InfoCard(if (result.verified) "APK سليم وموقّع" else "تعذر التحقق من التوقيع", "V1 ${result.v1} • V2 ${result.v2} • V3 ${result.v3} • V4 ${result.v4}\n${result.certificates.joinToString("\n") { certificateSummary(it) }}\n${result.errors.take(3).joinToString()} ") } }
                    item { InfoCard("تنبيه", "نجاح التحقق يثبت سلامة التوقيع والهوية فقط، ولا يثبت أن التطبيق آمن.") }
                }
                Screen.PROFILES -> {
                    item { Button(onClick = { showProfile = true }) { Icon(Icons.Rounded.Add, null); Text("حفظ الإعداد الحالي كملف توقيع") } }
                    if (profiles.isEmpty()) item { EmptyCard("أنشئ ملفاً لتطبيق keystore ومخططات التوقيع بنقرة") }
                    items(profiles) { profile -> ProfileRow(profile, onUse = { mode = if (profile.keystoreId == "auto") "auto" else "store"; currentStore = profile.keystoreId; alias = profile.alias; v1 = profile.v1; v2 = profile.v2; v3 = profile.v3; v4 = profile.v4; screen = Screen.HOME }, onDelete = { profiles = profiles.filterNot { it.name == profile.name }; context.getSharedPreferences("local_records", 0).edit().putString("profiles", org.json.JSONArray().apply { profiles.forEach { put(org.json.JSONObject().put("name", it.name).put("keystoreId", it.keystoreId).put("alias", it.alias).put("v1", it.v1).put("v2", it.v2).put("v3", it.v3).put("v4", it.v4)) } }.toString()).apply() }) }
                }
                Screen.HISTORY -> {
                    item { OutlinedTextField(historySearch, { historySearch = it }, Modifier.fillMaxWidth(), label = { Text("ابحث في السجل") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("all" to "الكل", "success" to "ناجح", "failed" to "فاشل").forEach { (key, title) -> FilterChip(historyFilter == key, { historyFilter = key }, label = { Text(title) }) } } }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { val csv = buildString { appendLine("input,output,date,identity,result"); history.forEach { appendLine("${it.input},${it.output},${it.timestamp},${it.identity},${it.success}") } }; val file = File(context.cacheDir, "signing-history.csv").apply { writeText(csv) }; shareFile(context, file, "text/csv") }) { Icon(Icons.Rounded.Share, null); Text("تصدير CSV") }; TextButton(onClick = { confirmDelete = "history" to "السجل" }) { Text("مسح السجل") } } }
                    if (history.isEmpty()) item { EmptyCard("لا توجد عمليات توقيع حتى الآن") }
                    items(history.filter { (historyFilter == "all" || (historyFilter == "success") == it.success) && (it.input.contains(historySearch, true) || it.output.contains(historySearch, true) || it.identity.contains(historySearch, true)) }) { entry ->
                        val historyFile = File(context.getExternalFilesDir(null), "Signed/${entry.output}")
                        val splitGroupFiles = if (entry.detail.startsWith("Split set")) historyFile.parentFile?.listFiles()?.filter { it.extension.equals("apk", true) }.orEmpty() else emptyList()
                        HistoryRow(entry, onShare = { if (splitGroupFiles.isNotEmpty()) shareFiles(context, splitGroupFiles) else historyFile.takeIf(File::exists)?.let { shareFile(context, it) } }, onInstall = {
                            if (splitGroupFiles.isNotEmpty()) scope.launch { runCatching { withContext(Dispatchers.IO) { installSplitSet(context, splitGroupFiles) } }.onSuccess { message = "أكّد تثبيت مجموعة APK في نافذة Android." }.onFailure { message = "تعذر تثبيت المجموعة: ${it.localizedMessage}" } }
                            else historyFile.takeIf(File::exists)?.let { installFile(context, it) }
                        }, onDelete = { history = history.filterNot { it.id == entry.id }; context.getSharedPreferences("local_records", 0).edit().putString("history", org.json.JSONArray().apply { history.forEach { put(org.json.JSONObject().put("id", it.id).put("input", it.input).put("output", it.output).put("timestamp", it.timestamp).put("identity", it.identity).put("success", it.success).put("detail", it.detail)) } }.toString()).apply() })
                    }
                }
                Screen.FILES -> {
                    item { OutlinedTextField(fileSearch, { fileSearch = it }, Modifier.fillMaxWidth(), label = { Text("ابحث في الملفات") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("date" to "الأحدث", "name" to "الاسم", "size" to "الحجم").forEach { (key, title) -> FilterChip(fileSort == key, { fileSort = key }, label = { Text(title) }) } } }
                    val signedRoot = File(context.getExternalFilesDir(null), "Signed")
                    val groups = signedRoot.listFiles()?.filter { it.isDirectory && it.listFiles()?.any { child -> child.extension.equals("apk", true) } == true && it.name.contains(fileSearch, true) }.orEmpty()
                    val unsortedFiles = signedRoot.listFiles()?.filter { it.isFile && it.extension.equals("apk", true) && it.name.contains(fileSearch, true) }.orEmpty()
                    val files = when (fileSort) { "name" -> unsortedFiles.sortedBy { it.name.lowercase() }; "size" -> unsortedFiles.sortedByDescending { it.length() }; else -> unsortedFiles.sortedByDescending { it.lastModified() } }
                    item { Text("${files.size} APK مفرد • ${groups.size} مجموعة split • ${(files.sumOf { it.length() } + groups.sumOf { group -> group.walkTopDown().filter { it.isFile }.sumOf { it.length() } }) / 1024 / 1024} MB", color = Color(0xFFADB7C9)) }
                    groups.forEach { group -> item(key = "split-${group.absolutePath}") { SplitFolderRow(group, onDelete = { confirmDelete = group.absolutePath to group.name }, onShare = { group.listFiles()?.filter { it.extension.equals("apk", true) }?.let { shareFiles(context, it) } }, onInstall = { scope.launch { val apks = group.listFiles()?.filter { it.extension.equals("apk", true) }.orEmpty(); runCatching { withContext(Dispatchers.IO) { installSplitSet(context, apks) } }.onSuccess { message = "أكّد تثبيت المجموعة في Android." }.onFailure { message = "تعذر التثبيت: ${it.localizedMessage}" } } }) } }
                    if (files.isEmpty() && groups.isEmpty()) item { EmptyCard("ستظهر هنا ملفات APK التي تم توقيعها") }
                    items(files) { file -> FileRow(file, onRemove = { confirmDelete = file.absolutePath to file.name }, onShare = { shareFile(context, file) }, onInstall = { installFile(context, file) }, onRename = { renameFileTarget = file; renameFileValue = file.nameWithoutExtension }) }
                    item { OutlinedButton(onClick = { treePicker.launch(null) }) { Icon(Icons.Rounded.FolderOpen, null); Text("اختيار مجلد") } }
                }
                Screen.SETTINGS -> {
                    item { Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(15.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("اللغة", color = Color.White); Text("Arabic / English", color = Color(0xFF9EA7BC), fontSize = 11.sp) }; TextButton(onClick = { onLanguageChange(if (language == "ar") "en" else "ar") }) { Text(if (language == "ar") "العربية" else "English") } } } }
                    item { Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(15.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("المظهر", color = Color.White); Text("الوضع الداكن أو الفاتح أو حسب النظام", color = Color(0xFF9EA7BC), fontSize = 11.sp) }; TextButton(onClick = { onThemeChange(when (themeName) { "dark" -> "light"; "light" -> "system"; else -> "dark" }) }) { Text(when (themeName) { "dark" -> "داكن"; "light" -> "فاتح"; else -> "النظام" }) } } } }
                    item { SettingSwitch("Auto Signer", "استخدام الهوية والإعداد المحددين مع تأكيد الضغط", autoSigner) { autoSigner = it; LocalRepository.setSetting(context, "auto_signer", it) } }
                    item { SettingSwitch("إعادة فحص الناتج", "محرك التوقيع يتحقق دائماً قبل إعلان النجاح؛ هذا يطلب فحصاً مستقلاً إضافياً", autoVerify) { autoVerify = it; LocalRepository.setSetting(context, "auto_verify", it) } }
                    item { SettingSwitch("الاهتزاز اللمسي", "تفضيل واجهة المستخدم", haptics) { haptics = it; LocalRepository.setSetting(context, "haptics", it) } }
                    item { OutlinedTextField(outputTemplate, { outputTemplate = it; context.getSharedPreferences("local_records", 0).edit().putString("output_template", it).apply() }, Modifier.fillMaxWidth(), label = { Text("قالب اسم الملف") }, supportingText = { Text("استخدم {name} و {timestamp}") }) }
                    item { OutlinedButton(onClick = { treePicker.launch(null) }) { Icon(Icons.Rounded.FolderOpen, null); Text("تحديد مجلد إخراج إضافي") } }
                    item { OutlinedButton(onClick = { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }; selected = null; selectedFiles.clear(); splitInputs = emptyList(); splitLabel = ""; message = "تم مسح ملفات العمل المؤقتة." }) { Icon(Icons.Rounded.DeleteSweep, null); Text("مسح الملفات المؤقتة") } }
                    item { val signedFolder = File(context.getExternalFilesDir(null), "Signed"); InfoCard("استخدام التخزين", "الملفات الموقعة: ${signedFolder.walkTopDown().filter { it.isFile }.sumOf { it.length() }.div(1024 * 1024)} MB\nالمجلد الافتراضي: ${signedFolder.absolutePath}") }
                    item { SettingSwitch("V1 / JAR", "توافق مع إصدارات Android الأقدم", v1) { v1 = it; LocalRepository.setSetting(context, "scheme_v1", it) } }; item { SettingSwitch("V2", "مخطط توقيع Android الحديث", v2) { v2 = it; LocalRepository.setSetting(context, "scheme_v2", it) } }; item { SettingSwitch("V3", "دعم تدوير مفاتيح Android", v3) { v3 = it; LocalRepository.setSetting(context, "scheme_v3", it) } }; item { SettingSwitch("V4", "ينشئ ملف .idsig ويتطلب تفعيل V2 أو V3", v4) { v4 = it; LocalRepository.setSetting(context, "scheme_v4", it) } }
                    item { OutlinedButton(onClick = { confirmDelete = "auto" to "هوية التوقيع التلقائي" }) { Icon(Icons.Rounded.Warning, null); Text("إعادة تعيين الهوية التلقائية") } }
                    item { InfoCard("الخصوصية", "تعمل الملفات محلياً دون رفع APK أو keystore. الهوية الجديدة لا تطابق شهادة التطبيق الأصلي ولا تسمح عادةً بتحديثه.") }
                    item { QuickAction("إدارة keystores", Icons.Rounded.Key) { screen = Screen.KEYSTORES } }; item { QuickAction("سجل التوقيع", Icons.Rounded.History) { screen = Screen.HISTORY } }
                    item { DeveloperSection(onAbout = { screen = Screen.ABOUT }, onSupport = { screen = Screen.SUPPORT }, onShare = { shareApp(context) }) }
                }
                Screen.ABOUT -> item { AboutCard(onShare = { shareApp(context) }, onSupport = { screen = Screen.SUPPORT }) }
                Screen.SUPPORT -> item { SupportCard() }
            }
            if (message.isNotBlank()) item { InfoCard(if (busy) progress.ifBlank { "جارٍ العمل" } else "الحالة", message, warning = message.contains("فشل") || message.contains("تعذر")) }
        }
    }

    if (busy) AlertDialog(onDismissRequest = {}, title = { Text("جارٍ التنفيذ") }, text = { Column { Text(progress.ifBlank { message }); Spacer(Modifier.height(12.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) } }, confirmButton = { if (screen == Screen.BATCH) Row { TextButton(onClick = { pauseBatch = !pauseBatch }) { Text(if (pauseBatch) "استئناف" else "إيقاف مؤقت") }; TextButton(onClick = { cancelBatch = true; pauseBatch = false }) { Text("إلغاء بعد الملف الجاري") } } })

    if (showImport) AlertDialog(onDismissRequest = { showImport = false; pendingStore = null }, title = { Text("استيراد Keystore") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(importName, { importName = it }, label = { Text("اسم الملف") })
            OutlinedTextField(importPassword, { importPassword = it }, label = { Text("كلمة مرور keystore") }, visualTransformation = PasswordVisualTransformation())
            Text("النوع: $pendingType • كلمة المرور لا تُحفظ.", fontSize = 12.sp)
        }
    }, confirmButton = { TextButton(onClick = {
        val data = pendingStore
        if (data != null) runCatching { LocalRepository.importKeystore(context, importName, data, importPassword.toCharArray(), pendingType) }
            .onSuccess { refreshData(); currentStore = it.id; alias = it.aliases.first(); mode = "store"; message = "تم التحقق من keystore وحفظه مشفراً"; showImport = false; pendingStore = null }
            .onFailure { message = it.localizedMessage ?: "فشل استيراد keystore" }
    }) { Text("تحقق وحفظ") } }, dismissButton = { TextButton(onClick = { showImport = false }) { Text("إلغاء") } })

    if (showCreate) AlertDialog(onDismissRequest = { showCreate = false }, title = { Text("إنشاء Keystore PKCS12") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(createName, { createName = it }, label = { Text("اسم keystore") })
            OutlinedTextField(createAlias, { createAlias = it }, label = { Text("Alias") })
            OutlinedTextField(createPass, { createPass = it }, label = { Text("كلمة المرور (6 أحرف فأكثر)") }, visualTransformation = if (showCreatePassword) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton(onClick = { showCreatePassword = !showCreatePassword }) { Icon(if (showCreatePassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) } })
            OutlinedTextField(createPassConfirm, { createPassConfirm = it }, label = { Text("تأكيد كلمة المرور") }, visualTransformation = if (showCreatePassword) VisualTransformation.None else PasswordVisualTransformation())
            val strength = ((if (createPass.length >= 12) 1 else 0) + (if (createPass.any(Char::isUpperCase) && createPass.any(Char::isLowerCase)) 1 else 0) + (if (createPass.any(Char::isDigit)) 1 else 0) + (if (createPass.any { !it.isLetterOrDigit() }) 1 else 0)) / 4f
            Text("قوة كلمة المرور", fontSize = 11.sp); LinearProgressIndicator(strength, Modifier.fillMaxWidth(), color = when { strength < .5f -> Color(0xFFFF7676); strength < 1f -> Color(0xFFFFC65E); else -> Color(0xFF70E1D0) })
            TextButton(onClick = { val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#%+-_"; val random = java.security.SecureRandom(); val generated = (1..20).map { alphabet[random.nextInt(alphabet.length)] }.joinToString(""); createPass = generated; createPassConfirm = generated; showCreatePassword = true }) { Icon(Icons.Rounded.AutoAwesome, null); Text("إنشاء كلمة مرور قوية") }
            OutlinedTextField(createCn, { createCn = it }, label = { Text("الاسم الشائع") })
            OutlinedTextField(createOrg, { createOrg = it }, label = { Text("المؤسسة") })
            OutlinedTextField(createCountry, { createCountry = it }, label = { Text("الدولة ISO") })
            Text("مفتاح RSA 3072 بت • شهادة X.509 صالحة 10 سنوات", fontSize = 12.sp)
        }
    }, confirmButton = { TextButton(onClick = { if (createPass != createPassConfirm) { message = "كلمتا المرور غير متطابقتين." } else scope.launch {
        runCatching { withContext(Dispatchers.IO) { ApkSigningEngine(context).createPkcs12(createAlias, createCn, createOrg, createCountry, createPass.toCharArray()) } }
            .onSuccess { (bytes, _) -> runCatching { LocalRepository.saveGeneratedKeystore(context, createName.ifBlank { createAlias }, bytes, createPass.toCharArray()) }.onSuccess { entry -> refreshData(); mode = "store"; currentStore = entry.id; alias = entry.aliases.firstOrNull().orEmpty(); password = createPass; message = "تم إنشاء keystore واختياره للتوقيع"; showCreate = false }.onFailure { message = it.localizedMessage ?: "تعذر حفظ keystore" } }
            .onFailure { message = it.localizedMessage ?: "تعذر إنشاء keystore" }
    } }) { Text("إنشاء وحفظ") } }, dismissButton = { TextButton(onClick = { showCreate = false }) { Text("إلغاء") } })

    if (showProfile) AlertDialog(onDismissRequest = { showProfile = false }, title = { Text("حفظ ملف توقيع") }, text = { OutlinedTextField(profileName, { profileName = it }, label = { Text("اسم الملف الشخصي") }) }, confirmButton = { TextButton(onClick = {
        LocalRepository.saveProfile(context, Profile(profileName.ifBlank { "Profile ${profiles.size + 1}" }, if (mode == "auto") "auto" else currentStore, alias, v1, v2, v3, v4)); refreshData(); showProfile = false; message = "تم حفظ الملف الشخصي"
    }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = { showProfile = false }) { Text("إلغاء") } })

    if (showExportPassword) AlertDialog(onDismissRequest = { showExportPassword = false; exportPassword = "" }, title = { Text("تصدير keystore") }, text = { OutlinedTextField(exportPassword, { exportPassword = it }, label = { Text("أدخل كلمة المرور للتحقق") }, visualTransformation = PasswordVisualTransformation()) }, confirmButton = { TextButton(onClick = {
        runCatching { LocalRepository.exportKeystore(context, exportId, exportPassword.toCharArray()) }.onSuccess { exportBytes = it; showExportPassword = false; exportPicker.launch(exportFilename) }.onFailure { message = "تعذر فتح keystore: ${it.localizedMessage}" }
    }) { Text("متابعة") } }, dismissButton = { TextButton(onClick = { showExportPassword = false }) { Text("إلغاء") } })

    if (renameTarget.isNotBlank()) AlertDialog(onDismissRequest = { renameTarget = "" }, title = { Text("إعادة تسمية keystore") }, text = { OutlinedTextField(renameValue, { renameValue = it }, label = { Text("الاسم الجديد") }) }, confirmButton = { TextButton(onClick = { LocalRepository.renameKeystore(context, renameTarget, renameValue.ifBlank { "Keystore" }); refreshData(); renameTarget = "" }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = { renameTarget = "" }) { Text("إلغاء") } })

    renameFileTarget?.let { old -> AlertDialog(onDismissRequest = { renameFileTarget = null }, title = { Text("إعادة تسمية APK") }, text = { OutlinedTextField(renameFileValue, { renameFileValue = it }, label = { Text("اسم الملف") }) }, confirmButton = { TextButton(onClick = {
        val safe = renameFileValue.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { old.nameWithoutExtension } + ".apk"
        val target = File(old.parentFile, safe)
        if (target.exists()) message = "يوجد ملف بهذا الاسم بالفعل."
        else if (old.renameTo(target)) {
            val oldIdsig = File(old.absolutePath + ".idsig"); if (oldIdsig.exists()) oldIdsig.renameTo(File(target.absolutePath + ".idsig"))
            LocalRepository.renameHistoryOutput(context, old.name, target.name); refreshData(); renameFileTarget = null
        } else message = "تعذرت إعادة تسمية الملف."
    }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = { renameFileTarget = null }) { Text("إلغاء") } }) }

    certificateStore?.let { entry -> AlertDialog(onDismissRequest = { certificateStore = null; certificatePassword = "" }, title = { Text("تفاصيل الشهادة") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedAliasSelector(entry.aliases, certificateAlias) { certificateAlias = it }
        OutlinedTextField(certificatePassword, { certificatePassword = it }, label = { Text("كلمة مرور keystore") }, visualTransformation = PasswordVisualTransformation())
        Text("كلمة المرور تستخدم لقراءة الشهادة الآن ولا تُحفظ.", fontSize = 11.sp)
    } }, confirmButton = { TextButton(onClick = { scope.launch { runCatching { withContext(Dispatchers.IO) { LocalRepository.certificateDetails(context, entry.id, certificateAlias, certificatePassword.toCharArray()) } }.onSuccess { certificateInfo = it; certificateStore = null; certificatePassword = "" }.onFailure { message = "تعذر قراءة الشهادة: ${it.localizedMessage}" } } }) { Text("عرض") } }, dismissButton = { TextButton(onClick = { certificateStore = null; certificatePassword = "" }) { Text("إلغاء") } }) }

    certificateInfo?.let { cert -> AlertDialog(onDismissRequest = { certificateInfo = null }, title = { Text("بيانات شهادة X.509") }, text = { Text(certificateSummary(cert)) }, confirmButton = { TextButton(onClick = { certificateInfo = null }) { Text("إغلاق") } }) }

    confirmDelete?.let { (id, name) -> AlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text("تأكيد الحذف") }, text = { Text(if (id == "auto") "إعادة إنشاء الهوية تعني أن الملفات الموقعة لاحقاً لن تكون قابلة كتحديث للملفات الموقعة بالهوية القديمة. حذف $name؟" else "هل تريد حذف $name؟") }, confirmButton = { TextButton(onClick = {
        when (id) {
                        "history" -> { LocalRepository.clearHistory(context); refreshData() }
            "auto" -> { runCatching { ApkSigningEngine(context).resetAutomaticIdentity() }; message = "تم حذف الهوية. التوقيعات الجديدة لن تكون قابلة كتحديث عن القديمة." }
            else -> if (id.startsWith("/")) { val file = File(id); if (file.isDirectory) file.deleteRecursively() else file.delete(); File(file.absolutePath + ".idsig").delete() } else LocalRepository.deleteKeystore(context, id)
        }
        refreshData(); confirmDelete = null
    }) { Text("حذف") } }, dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("إلغاء") } }) }
}

@Composable private fun Header(title: String, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column { Text("APK SIGNER PRO", color = Color(0xFF9BAAFF), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp); Text(title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold) }
        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "الإعدادات", tint = Color(0xFF82E4CF)) }
    }
}

@Composable private fun HeroCard(onSelect: () -> Unit, onSign: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF222E59), Color(0xFF171C2C), Color(0xFF132B32)))).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF9BAAFF)); Spacer(Modifier.width(9.dp)); Text("توقيع محلي آمن", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        Spacer(Modifier.height(7.dp)); Text("التوقيع التلقائي أو keystore خاص بك مع تحقق حقيقي بعد العملية.", color = Color(0xFFCCD1E0), lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onSelect, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.FolderOpen, null); Text("اختر APK") }
            Button(onClick = onSign, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.Draw, null); Text("وقّع الآن") }
        }
    }
}

@Composable private fun IdentityCard(mode: String, onMode: (String) -> Unit, stores: List<KeystoreEntry>, selectedId: String, onStore: (KeystoreEntry) -> Unit,
                                      alias: String, onAlias: (String) -> Unit, password: String, onPassword: (String) -> Unit,
                                      onCreate: () -> Unit, onImport: () -> Unit, profiles: List<Profile>, onProfile: (Profile) -> Unit) {
    var showPassword by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("طريقة التوقيع", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("auto" to "تلقائي", "store" to "Keystore خاص").forEach { (value, label) -> FilterChip(mode == value, { onMode(value) }, label = { Text(label) }, leadingIcon = { Icon(if (value == "auto") Icons.Rounded.AutoAwesome else Icons.Rounded.Key, null) }) } }
        if (mode == "store") {
            if (stores.isEmpty()) Text("أنشئ أو استورد keystore لاستخدام هذا الوضع.", color = Color(0xFFFFD27A))
            stores.forEach { entry -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { RadioButton(selectedId == entry.id, { onStore(entry) }); Column(Modifier.weight(1f)) { Text(entry.name, color = Color.White); Text("${entry.type} • ${entry.aliases.joinToString()}", color = Color(0xFFABB4C6), fontSize = 11.sp) } } }
            if (selectedId.isNotBlank()) {
                val entry = stores.firstOrNull { it.id == selectedId }
                entry?.let { ExposedAliasSelector(it.aliases, alias, onAlias) }
                OutlinedTextField(password, onPassword, Modifier.fillMaxWidth(), label = { Text("كلمة مرور keystore") }, visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton(onClick = { showPassword = !showPassword }) { Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { TextButton(onClick = onCreate) { Text("إنشاء جديد") }; TextButton(onClick = onImport) { Text("استيراد ملف") } }
        }
        if (profiles.isNotEmpty()) {
            Text("ملفات التوقيع المحفوظة", color = Color(0xFFAFB9CB), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { profiles.forEach { AssistChip(onClick = { onProfile(it) }, label = { Text(it.name) }, leadingIcon = { Icon(Icons.Rounded.Bookmark, null) }) } }
        }
        if (mode == "auto") Text("تستخدم الهوية التلقائية شهادة منفصلة؛ لن تحافظ على هوية توقيع تطبيق آخر.", color = Color(0xFFFFD27A), fontSize = 12.sp)
    }
}

@Composable private fun ExposedAliasSelector(aliases: List<String>, selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { expanded = true }) { Text("Alias: ${selected.ifBlank { "اختر" }}"); Icon(Icons.Rounded.ArrowDropDown, null) }; DropdownMenu(expanded, { expanded = false }) { aliases.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { onSelected(it); expanded = false }) } } }
}

@Composable private fun SchemeCard(v1: Boolean, v2: Boolean, v3: Boolean, v4: Boolean, onV1: (Boolean) -> Unit, onV2: (Boolean) -> Unit, onV3: (Boolean) -> Unit, onV4: (Boolean) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) { Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text("مخططات التوقيع", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("V1" to v1, "V2" to v2, "V3" to v3, "V4" to v4).forEach { (label, checked) -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked, when (label) { "V1" -> onV1; "V2" -> onV2; "V3" -> onV3; else -> onV4 }); Text(label, color = Color.White) } } }
        Text("V4 يتطلب V2 أو V3 ويُنتج ملف .idsig جانبياً.", color = Color(0xFFADB7C9), fontSize = 11.sp)
    } }
}

@Composable private fun ApkCard(context: android.content.Context, file: File, onRemove: () -> Unit, onV4: () -> Unit, onVerify: () -> Unit) {
    val packageInfo = remember(file.absolutePath) { runCatching { context.packageManager.getPackageArchiveInfo(file.absolutePath, if (Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES) }.getOrNull() }
    val apkLabel = remember(packageInfo) { packageInfo?.applicationInfo?.let { it.sourceDir = file.absolutePath; it.publicSourceDir = file.absolutePath; context.packageManager.getApplicationLabel(it).toString() } }
    val certificate = remember(packageInfo) { runCatching { val signer = if (Build.VERSION.SDK_INT >= 28) packageInfo?.signingInfo?.apkContentsSigners?.firstOrNull() else packageInfo?.signatures?.firstOrNull(); signer?.toByteArray()?.let { bytes -> java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { b -> "%02X".format(b) } } }.getOrNull() }
    val appIcon by produceState<android.graphics.Bitmap?>(null, packageInfo) { value = withContext(Dispatchers.IO) { runCatching { packageInfo?.applicationInfo?.let { it.loadIcon(context.packageManager).toBitmap() } }.getOrNull() } }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (appIcon != null) Image(appIcon!!.asImageBitmap(), null, Modifier.size(34.dp)) else Icon(Icons.Rounded.Android, null, tint = Color(0xFF72DDBF)); Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Text(apkLabel ?: file.name, color = Color.White, fontWeight = FontWeight.SemiBold); Text(file.name, color = Color(0xFF9EA7BC), fontSize = 11.sp); Text("${file.length() / 1024} KB • ${packageInfo?.versionName ?: "ملف APK غير صالح أو غير قابل للقراءة"}", color = Color(0xFF9EA7BC), fontSize = 11.sp); packageInfo?.let { Text("${it.packageName} • code ${if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode}", color = Color(0xFF8793A9), fontSize = 10.sp) }; certificate?.let { Text("SHA-256: ${it.take(35)}…", color = Color(0xFF8793A9), fontSize = 10.sp) } }; IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, null) } }
        Row { TextButton(onClick = onVerify) { Icon(Icons.Rounded.FactCheck, null); Text("تحقق من التوقيع") }; TextButton(onClick = onV4) { Icon(Icons.Rounded.AttachFile, null); Text("إرفاق V4 .idsig") } }
    } }
}

@Composable private fun SchemePlaceholder() {}
@Composable private fun QuickAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.weightSafe(), contentPadding = PaddingValues(6.dp)) { Icon(icon, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(label, fontSize = 11.sp, maxLines = 1) }
}
private fun Modifier.weightSafe() = this.fillMaxWidth(0.33f)

@Composable private fun ResultCard(result: SignResult, onShare: () -> Unit, onInstall: () -> Unit) {
    Surface(color = Color(0xFF142A2A), shape = RoundedCornerShape(18.dp)) { Column(Modifier.fillMaxWidth().padding(15.dp)) {
        Text("تم التوقيع والتحقق بنجاح", color = Color(0xFF85E2CE), fontWeight = FontWeight.Bold); Text("${result.file.name}\nV1 ${result.v1} • V2 ${result.v2} • V3 ${result.v3} • V4 ${result.v4}", color = Color.White, fontSize = 13.sp); if (result.v4) Text("ملف V4 المساعد: ${result.idsigFile?.name}", color = Color(0xFFADB7C9), fontSize = 11.sp)
        result.certificates.forEach { Text(certificateSummary(it), color = Color(0xFFADB7C9), fontSize = 11.sp) }
        Row { TextButton(onClick = onInstall) { Icon(Icons.Rounded.InstallMobile, null); Text("تثبيت") }; TextButton(onClick = onShare) { Icon(Icons.Rounded.Share, null); Text("مشاركة") } }
    } }
}

private fun certificateSummary(cert: com.apksignerpro.signing.CertificateDetails): String {
    val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    return "Subject: ${cert.subject}\nIssuer: ${cert.issuer}\nValid: ${date.format(java.util.Date(cert.validFrom))} – ${date.format(java.util.Date(cert.validUntil))}\nKey: ${cert.keyAlgorithm}\nSHA-256: ${cert.sha256}"
}

private fun validateSplitFiles(context: Context, files: List<File>): List<ApkPart> {
    require(files.size >= 2) { "اختر base APK وجزء split واحداً على الأقل." }
    val parts = files.map { file ->
        require(file.isFile && file.length() > 0) { "ملف APK مفقود أو فارغ: ${file.name}" }
        val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            ?: error("تعذر قراءة manifest داخل ${file.name}.")
        ApkPart(file, info.packageName, info.splitNames?.singleOrNull(), if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong())
    }
    require(parts.map { it.packageName }.distinct().size == 1) { "كل الأجزاء يجب أن تنتمي إلى package name واحد." }
    require(parts.map { it.versionCode }.distinct().size == 1) { "إصدارات APK في المجموعة غير متطابقة." }
    val bases = parts.filter { it.splitName.isNullOrBlank() }
    require(bases.size == 1) { "يجب أن تحتوي المجموعة على base APK واحد فقط." }
    val splits = parts.filterNot { it.splitName.isNullOrBlank() }
    require(splits.isNotEmpty()) { "لم يتم العثور على أجزاء split في الملفات المحددة." }
    require(splits.mapNotNull { it.splitName }.distinct().size == splits.size) { "تحتوي المجموعة على split مكرر." }
    return bases + splits.sortedBy { it.splitName }
}

@Composable private fun InstalledRow(app: InstalledApp, onSelect: () -> Unit, onBatch: () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<android.graphics.Bitmap?>(null, app.info) { value = withContext(Dispatchers.IO) { runCatching { app.info.loadIcon(context.packageManager).toBitmap() }.getOrNull() } }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Image(icon!!.asImageBitmap(), null, Modifier.size(32.dp)) else Icon(Icons.Rounded.Android, null, tint = Color(0xFF75DEBD), modifier = Modifier.size(28.dp)); Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Text(app.label, color = Color.White, fontWeight = FontWeight.Medium); Text(app.info.packageName, color = Color(0xFF9EA7BC), fontSize = 11.sp); Text("${app.version} • ${app.size / 1024} KB${if (app.split) " • Split (${1 + (app.info.splitSourceDirs?.size ?: 0)} APKs)" else ""}", color = Color(0xFF7F899C), fontSize = 11.sp) }; Column { TextButton(onClick = onSelect) { Text(if (app.split) "المجموعة" else "اختيار") }; TextButton(onClick = onBatch) { Text(if (app.split) "توقيعها" else "دفعة") } }
    } }
}

@Composable private fun SplitSetCard(label: String, files: List<File>, enabled: Boolean, onClear: () -> Unit, onSign: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(19.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.ViewModule, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f).padding(horizontal = 9.dp)) { Text("مجموعة Split APK", color = Color.White, fontWeight = FontWeight.Bold); Text("$label • ${files.size} أجزاء", color = Color(0xFFADB7C9), fontSize = 12.sp) }; IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "إزالة المجموعة") } }
            files.forEach { file -> Text("• ${file.name}  (${file.length() / 1024} KB)", color = Color(0xFFADB7C9), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Button(onClick = onSign, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Draw, null); Spacer(Modifier.width(8.dp)); Text("وقّع جميع الأجزاء وتحقق منها") }
        }
    }
}

@Composable private fun SplitOutputCard(files: List<File>, enabled: Boolean, onInstall: () -> Unit, onShare: () -> Unit) {
    Surface(color = Color(0xFF142A2A), shape = RoundedCornerShape(19.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("اكتمل توقيع المجموعة والتحقق من كل جزء", color = Color(0xFF85E2CE), fontWeight = FontWeight.Bold)
            Text("${files.size} APKs • تحفظ معاً داخل مجلد المجموعة. يلزم تثبيتها كمجموعة واحدة.", color = Color.White, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onInstall, enabled = enabled, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.InstallMobile, null); Text("تثبيت المجموعة") }
                OutlinedButton(onClick = onShare, enabled = enabled, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Share, null); Text("مشاركة المجموعة") }
            }
        }
    }
}

@Composable private fun SplitFolderRow(folder: File, onDelete: () -> Unit, onShare: () -> Unit, onInstall: () -> Unit) {
    val apks = folder.listFiles()?.filter { it.extension.equals("apk", true) }.orEmpty()
    val total = apks.sumOf { it.length() }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ViewModule, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                Text(folder.name, color = Color.White, fontWeight = FontWeight.Medium)
                Text("Split set • ${apks.size} APKs • ${total / 1024 / 1024} MB", color = Color(0xFFADB7C9), fontSize = 11.sp)
            }
            IconButton(onClick = onInstall) { Icon(Icons.Rounded.InstallMobile, "تثبيت المجموعة") }
            IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "مشاركة المجموعة") }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "حذف المجموعة") }
        }
    }
}

@Composable private fun KeystoreCard(entry: KeystoreEntry, onUse: () -> Unit, onDelete: () -> Unit, onRename: () -> Unit, onExport: () -> Unit, onDetails: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(17.dp)) { Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f).padding(horizontal = 9.dp)) { Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold); Text("${entry.type} • ${entry.aliases.joinToString()}", color = Color(0xFFADB7C9), fontSize = 12.sp) }; IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "حذف", tint = Color(0xFFFF8989)) } }
        Row { TextButton(onClick = onUse) { Text("استخدم للتوقيع") }; TextButton(onClick = onDetails) { Text("الشهادة") }; TextButton(onClick = onRename) { Text("إعادة تسمية") }; TextButton(onClick = onExport) { Text("تصدير") } }
    } }
}

@Composable private fun ProfileRow(profile: Profile, onUse: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Bookmarks, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f).padding(horizontal = 8.dp)) { Text(profile.name, color = Color.White); Text("${profile.alias} • V1 ${profile.v1} V2 ${profile.v2} V3 ${profile.v3} V4 ${profile.v4}", color = Color(0xFFADB7C9), fontSize = 11.sp) }; TextButton(onClick = onUse) { Text("تطبيق") }; IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, null) } } }
}

@Composable private fun HistoryRow(entry: HistoryEntry, onShare: () -> Unit, onInstall: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) { Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (entry.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (entry.success) Color(0xFF70E1D0) else Color(0xFFFF8A8A)); Column(Modifier.weight(1f).padding(horizontal = 9.dp)) { Text(entry.output.ifBlank { entry.input }, color = Color.White, fontWeight = FontWeight.Medium); Text("${entry.input} • ${entry.identity} • ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.timestamp))}", color = Color(0xFF9EA7BC), fontSize = 11.sp) }; IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, null) } }
        if (entry.success) Row { TextButton(onClick = onInstall) { Text("تثبيت") }; TextButton(onClick = onShare) { Text("مشاركة") } } else Text(entry.detail, color = Color(0xFFFFAAAA), fontSize = 12.sp)
    } }
}

@Composable private fun FileRow(file: File, onRemove: () -> Unit, onShare: (() -> Unit)?, onInstall: (() -> Unit)?, onRename: (() -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) { Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f).padding(horizontal = 8.dp)) { Text(file.name, color = Color.White); Text("${file.length() / 1024} KB", color = Color(0xFF9EA7BC), fontSize = 11.sp) }
        onShare?.let { IconButton(onClick = it) { Icon(Icons.Rounded.Share, null) } }; onInstall?.let { IconButton(onClick = it) { Icon(Icons.Rounded.InstallMobile, null) } }; onRename?.let { IconButton(onClick = it) { Icon(Icons.Rounded.Edit, null) } }; IconButton(onClick = onRemove) { Icon(Icons.Rounded.Delete, null) }
    } }
}

@Composable private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(15.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontWeight = FontWeight.Medium); Text(subtitle, color = Color(0xFF9EA7BC), fontSize = 11.sp) }; Switch(checked, onChange) } }
}

@Composable private fun DeveloperSection(onAbout: () -> Unit, onSupport: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("المطور والدعم", color = Color.White, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { openUrlOrEmail(context, "mailto:${DeveloperConfig.email}") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Email, null); Text("مراسلة المطور") }
        OutlinedButton(onClick = { openUrlOrEmail(context, DeveloperConfig.website) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Language, null); Text("موقع المطور") }
        OutlinedButton(onClick = { openUrlOrEmail(context, DeveloperConfig.telegram) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Send, null); Text("تيليجرام") }
        OutlinedButton(onClick = onSupport, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.SupportAgent, null); Text("الدعم الفني") }
        OutlinedButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Info, null); Text("حول التطبيق") }
        OutlinedButton(onClick = onShare, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Share, null); Text("مشاركة التطبيق") }
    }
}

@Composable private fun AboutCard(onShare: () -> Unit, onSupport: () -> Unit) {
    val context = LocalContext.current
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).let { "${it.versionName} (${if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode})" } }.getOrDefault("غير معروف")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(25.dp)) { Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_launcher), contentDescription = "APK Signer Pro", modifier = Modifier.size(64.dp)); Text("APK Signer Pro", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("توقيع وإدارة محلية لملفات APK", color = Color(0xFFBAC3D4)); Text("الإصدار $version • Android ${Build.VERSION.RELEASE}", color = Color(0xFF8E9AAF), fontSize = 12.sp)
        } }
        InfoCard("الميزات", "توقيع APK وملفات split معاً بهوية واحدة، استخراج التطبيقات المثبتة، التثبيت والمشاركة كمجموعة، استيراد JKS وPKCS12، التوقيع الجماعي، إنشاء ملفات توقيع، التحقق، السجل والملفات المحلية.")
        InfoCard("المطور", "${DeveloperConfig.developerName}\nالتوقيع يحدد هوية الموقّع وسلامة الملف ولا يثبت أن التطبيق آمن.")
        OutlinedButton(onClick = { openUrlOrEmail(context, "mailto:${DeveloperConfig.email}") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Email, null); Spacer(Modifier.width(8.dp)); Text(DeveloperConfig.email) }
        OutlinedButton(onClick = { openUrlOrEmail(context, DeveloperConfig.website) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Language, null); Spacer(Modifier.width(8.dp)); Text(DeveloperConfig.website, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        OutlinedButton(onClick = onSupport, modifier = Modifier.fillMaxWidth()) { Text("الدعم الفني") }
        Button(onClick = onShare, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Share, null); Text("مشاركة التطبيق") }
    }
}

@Composable private fun SupportCard() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoCard("مركز الدعم", "عند التواصل لن يتم إرفاق APK أو keystore أو كلمات مرور. راجع رسالتك قبل الإرسال.")
        OutlinedButton(onClick = { openUrlOrEmail(context, "mailto:${DeveloperConfig.supportEmail}?subject=APK%20Signer%20Pro%20Support&body=App%20version%3A%20${BuildConfig.VERSION_NAME}%0AAndroid%3A%20${Build.VERSION.RELEASE}%0ADevice%3A%20${Build.MANUFACTURER}%20${Build.MODEL}%0A%0ADetails%3A%20") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.BugReport, null); Text("إرسال بلاغ أو اقتراح") }
        OutlinedButton(onClick = { openUrlOrEmail(context, DeveloperConfig.telegram) }, modifier = Modifier.fillMaxWidth()) { Text("دعم Telegram") }
    }
}

@Composable private fun InfoCard(title: String, body: String, warning: Boolean = false) {
    Surface(color = if (warning) Color(0xFF392526) else Color(0xFF172029), shape = RoundedCornerShape(17.dp)) { Column(Modifier.fillMaxWidth().padding(14.dp)) { Text(title, color = if (warning) Color(0xFFFFAB9E) else Color(0xFF85E2CE), fontWeight = FontWeight.Bold); Spacer(Modifier.height(6.dp)); Text(body, color = Color(0xFFD0D6E2), fontSize = 13.sp, lineHeight = 19.sp) } }
}
@Composable private fun EmptyCard(text: String) = InfoCard("فارغ حالياً", text)

private fun shareFile(context: android.content.Context, file: File, mime: String = "application/vnd.android.package-archive") {
    runCatching {
        if (mime == "application/vnd.android.package-archive" && File(file.absolutePath + ".idsig").isFile) {
            shareFiles(context, listOf(file)); return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "مشاركة الملف"))
    }
}
private fun shareFiles(context: android.content.Context, files: List<File>) {
    runCatching {
        val expanded = files.flatMap { file -> listOf(file) + listOf(File(file.absolutePath + ".idsig")).filter { it.isFile } }
        val uris = ArrayList(expanded.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
        val clipData = android.content.ClipData.newUri(context.contentResolver, "APK split set", uris.first())
        uris.drop(1).forEach { clipData.addItem(android.content.ClipData.Item(it)) }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/vnd.android.package-archive")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = clipData
        context.startActivity(Intent.createChooser(intent, "مشاركة ملفات APK"))
    }.onFailure { android.widget.Toast.makeText(context, "تعذرت مشاركة بعض الملفات", android.widget.Toast.LENGTH_SHORT).show() }
}
private fun copyToSelectedTree(context: android.content.Context, file: File) {
    val raw = context.getSharedPreferences("local_records", 0).getString("output_tree", null) ?: return
    val directory = DocumentFile.fromTreeUri(context, Uri.parse(raw)) ?: return
    val mime = if (file.name.endsWith(".idsig")) "application/octet-stream" else "application/vnd.android.package-archive"
    val destination = directory.createFile(mime, file.name) ?: error("تعذر إنشاء الناتج في المجلد المحدد")
    context.contentResolver.openOutputStream(destination.uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("تعذر الكتابة إلى المجلد المحدد")
}
private fun copySplitSetToSelectedTree(context: Context, folderName: String, files: List<File>) {
    val raw = context.getSharedPreferences("local_records", 0).getString("output_tree", null) ?: return
    val root = DocumentFile.fromTreeUri(context, Uri.parse(raw)) ?: error("تعذر فتح مجلد الإخراج المحدد")
    val folder = root.createDirectory(folderName) ?: error("تعذر إنشاء مجلد لمجموعة split")
    files.flatMap { file -> listOf(file) + listOf(File(file.absolutePath + ".idsig")).filter { it.isFile } }.forEach { file ->
        val type = if (file.extension.equals("apk", true)) "application/vnd.android.package-archive" else "application/octet-stream"
        val target = folder.createFile(type, file.name) ?: error("تعذر نسخ ${file.name} إلى مجلد الإخراج")
        context.contentResolver.openOutputStream(target.uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("تعذرت الكتابة إلى مجلد الإخراج")
    }
}
private fun installFile(context: android.content.Context, file: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

private fun installSplitSet(context: Context, files: List<File>) {
    val parts = validateSplitFiles(context, files)
    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    val sessionId = installer.createSession(params)
    try {
        installer.openSession(sessionId).use { session ->
            for ((index, part) in parts.withIndex()) {
                val name = if (part.splitName.isNullOrBlank()) "base.apk" else "split-$index-${part.splitName}.apk"
                part.file.inputStream().buffered().use { input ->
                    session.openWrite(name, 0, part.file.length()).use { output -> input.copyTo(output); session.fsync(output) }
                }
            }
            val callback = Intent(context, ApkInstallStatusReceiver::class.java).setAction("com.apksignerpro.INSTALL_$sessionId")
            val pending = PendingIntent.getBroadcast(context, sessionId, callback, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pending.intentSender)
        }
    } catch (failure: Exception) {
        runCatching { installer.abandonSession(sessionId) }
        throw failure
    }
}

class ApkInstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else @Suppress("DEPRECATION") (intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent)
                confirmation?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> android.widget.Toast.makeText(context, "اكتمل تثبيت مجموعة APK", android.widget.Toast.LENGTH_LONG).show()
            else -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                android.widget.Toast.makeText(context, "تعذر تثبيت المجموعة: $detail", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}
private fun shareApp(context: android.content.Context) {
    val info = context.packageManager.getApplicationInfo(context.packageName, 0)
    runCatching {
        val sources = listOf(File(info.sourceDir)) + info.splitSourceDirs.orEmpty().map(::File)
        if (sources.size > 1) {
            val directory = File(context.cacheDir, "share-apk-signer-pro").apply { mkdirs() }
            val copied = sources.mapIndexed { index, source ->
                val target = File(directory, if (index == 0) "base.apk" else source.name)
                source.inputStream().use { input -> target.outputStream().use(input::copyTo) }
                target
            }
            shareFiles(context, copied)
        } else {
            val copied = File(context.cacheDir, "APKSignerPro-installed.apk")
            sources.first().inputStream().use { input -> copied.outputStream().use(input::copyTo) }
            shareFile(context, copied)
        }
    }
}
private fun openUrlOrEmail(context: android.content.Context, target: String) {
    runCatching {
        val intent = if (target.startsWith("mailto:")) Intent(Intent.ACTION_SENDTO, Uri.parse(target)) else Intent(Intent.ACTION_VIEW, Uri.parse(target))
        context.startActivity(intent)
    }.onFailure { android.widget.Toast.makeText(context, "تعذر فتح الرابط أو لا يوجد تطبيق مناسب", android.widget.Toast.LENGTH_SHORT).show() }
}
