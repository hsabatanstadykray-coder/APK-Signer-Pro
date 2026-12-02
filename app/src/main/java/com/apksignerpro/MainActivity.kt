package com.apksignerpro

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apksignerpro.signing.ApkSigningEngine
import com.apksignerpro.signing.SignResult
import com.apksignerpro.signing.VerifyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LegacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SignerTheme { SignerHome() } }
    }
}

@Composable
private fun SignerTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(primary = Color(0xFF8B9CFF), secondary = Color(0xFF70E1D0),
        background = Color(0xFF090B12), surface = Color(0xFF141824), surfaceVariant = Color(0xFF202638))
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignerHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<SignResult?>(null) }
    var verify by remember { mutableStateOf<VerifyResult?>(null) }
    var history by remember { mutableStateOf(listOf<String>()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true
            runCatching { withContext(Dispatchers.IO) {
                val file = File(context.cacheDir, "input-${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)!!.use { source -> file.outputStream().use(source::copyTo) }
                file
            } }.onSuccess { selected = it; result = null; verify = null; message = "تم تحميل ${it.name}" }
                .onFailure { message = "تعذر قراءة الملف: ${it.localizedMessage}" }
            busy = false
        }
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("APK SIGNER PRO", color = Color(0xFF9BAAFF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("توقيعك، محلياً وآمناً", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.Rounded.Security, null, tint = Color(0xFF82E4CF), modifier = Modifier.size(30.dp))
                }
            }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF222E59), Color(0xFF171C2C), Color(0xFF132B32)))).padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF9BAAFF), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp)); Text("التوقيع التلقائي", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("وقّع باستخدام هوية محلية تُنشأ مرة واحدة وتُحفظ مشفّرة على جهازك.", color = Color(0xFFCCD1E0), lineHeight = 22.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(if (selected == null) "اختر ملف APK" else "استبدال الملف", fontWeight = FontWeight.Bold)
                    }
                }
            }
            selected?.let { file ->
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(20.dp)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Android, null, tint = Color(0xFF72DDBF), modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
                                Text(file.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("${file.length() / 1024} KB • نسخة عمل مؤقتة", color = Color(0xFF9EA7BC), fontSize = 12.sp)
                            }
                            IconButton(onClick = { selected = null; result = null; verify = null }) { Icon(Icons.Rounded.Close, "إزالة", tint = Color.LightGray) }
                        }
                    }
                }
                item {
                    Button(onClick = {
                        scope.launch {
                            busy = true; message = "جارٍ التوقيع ثم التحقق…"; result = null
                            runCatching { withContext(Dispatchers.IO) {
                                val outDir = File(context.getExternalFilesDir(null), "Signed").apply { mkdirs() }
                                ApkSigningEngine(context).sign(file, File(outDir, "${file.nameWithoutExtension}-signed.apk"))
                            } }.onSuccess { result = it; history = listOf(it.file.name) + history; message = "اكتمل التوقيع والتحقق بنجاح" }
                                .onFailure { message = "لم يكتمل التوقيع: ${it.localizedMessage ?: "خطأ غير معروف"}" }
                            busy = false
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(18.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.Draw, null)
                        Spacer(Modifier.width(10.dp)); Text("وقّع APK الآن", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    OutlinedButton(onClick = {
                        scope.launch {
                            busy = true
                            runCatching { withContext(Dispatchers.IO) { ApkSigningEngine(context).verify(file) } }
                                .onSuccess { verify = it; message = if (it.verified) "التوقيع صالح" else "لم يتم التحقق من توقيع صالح" }
                                .onFailure { message = "تعذر فحص الملف: ${it.localizedMessage}" }
                            busy = false
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Rounded.FactCheck, null); Spacer(Modifier.width(8.dp)); Text("التحقق من APK")
                    }
                }
            }
            if (busy || message.isNotBlank()) item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(if (result?.verified == true || verify?.verified == true) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null, tint = if (result?.verified == true || verify?.verified == true) Color(0xFF70E1D0) else Color(0xFFFFC66D))
                        Spacer(Modifier.width(10.dp)); Text(message, color = Color.White)
                    }
                }
            }
            result?.let { signed -> item {
                InfoCard("تم التوقيع والتحقق", "${signed.file.name}\nV1: ${signed.v1}  •  V2: ${signed.v2}  •  V3: ${signed.v3}\nالموقع: مساحة التطبيق / Signed")
            } }
            verify?.let { v -> item { InfoCard(if (v.verified) "APK صالح وموقّع" else "تعذر التحقق", "V1: ${v.v1}  •  V2: ${v.v2}  •  V3: ${v.v3}${if (v.errors.isNotEmpty()) "\n${v.errors.take(2).joinToString()}" else ""}") } }
            item {
                Text("الأدوات", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmallFeature(Icons.Rounded.VerifiedUser, "تحقق محلي", Modifier.weight(1f))
                    SmallFeature(Icons.Rounded.Key, "هوية مشفرة", Modifier.weight(1f))
                    SmallFeature(Icons.Rounded.WifiOff, "بدون اتصال", Modifier.weight(1f))
                }
            }
            item {
                Surface(color = Color(0xFF1B202D), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("تنبيه حول الهوية التلقائية", color = Color(0xFFFFD27A), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("التوقيع التلقائي يستخدم شهادة جديدة خاصة بالتطبيق. لا يمكن عادةً تثبيت APK الناتج كتحديث لتطبيق موقّع بشهادة مختلفة. استخدم keystore الأصلي للحفاظ على هوية المطوّر.", color = Color(0xFFC2C8D6), fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            if (history.isNotEmpty()) item {
                Text("آخر الملفات الموقّعة", color = Color.White, fontWeight = FontWeight.Bold)
                history.take(5).forEach { Text("•  $it", color = Color(0xFFB7C0D1), modifier = Modifier.padding(top = 5.dp)) }
            }
            item {
                Text("المعالجة تتم على جهازك. لا تُرفع ملفات APK أو مفاتيح التوقيع إلى أي خادم.", color = Color(0xFF747F95), fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Surface(color = Color(0xFF142A2A), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, color = Color(0xFF85E2CE), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp)); Text(body, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun SmallFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(7.dp)); Text(label, color = Color(0xFFBFC7D8), fontSize = 11.sp)
        }
    }
}
