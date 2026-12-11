package com.smartprocopy.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmartProCopyApp() }
    }
}

private enum class AppLanguage { AR, EN }
private enum class Tab { HOME, HISTORY, SETTINGS, PRO }
private data class CopyItem(val text: String, val source: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartProCopyApp() {
    val context = LocalContext.current
    var language by remember { mutableStateOf(AppLanguage.AR) }
    var tab by remember { mutableStateOf(Tab.HOME) }
    var dark by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var used by remember { mutableIntStateOf(0) }
    val history = remember {
        mutableStateListOf<CopyItem>().apply {
            val prefs = context.getSharedPreferences("smart_pro_copy", Context.MODE_PRIVATE)
            repeat(10) { index ->
                prefs.getString("history_$index", null)?.let {
                    add(CopyItem(it, if (ar) "من السجل المحفوظ" else "Saved history"))
                }
            }
        }
    }
    val ar = language == AppLanguage.AR

    MaterialTheme(
        colorScheme = if (dark)
            darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF8C80FF))
        else lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF5B4BFF))
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (ar)
                androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr
        ) {
            Scaffold(
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                if (ar) "الناسخ الذكي" else "Smart Pro Copy",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = tab == Tab.HOME,
                            onClick = { tab = Tab.HOME },
                            icon = { Icon(Icons.Default.Home, null) },
                            label = { Text(if (ar) "الرئيسية" else "Home") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.HISTORY,
                            onClick = { tab = Tab.HISTORY },
                            icon = { Icon(Icons.Default.History, null) },
                            label = { Text(if (ar) "السجل" else "History") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.PRO,
                            onClick = { tab = Tab.PRO },
                            icon = { Icon(Icons.Default.Star, null) },
                            label = { Text(if (ar) "برو" else "Pro") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.SETTINGS,
                            onClick = { tab = Tab.SETTINGS },
                            icon = { Icon(Icons.Default.Settings, null) },
                            label = { Text(if (ar) "الإعدادات" else "Settings") }
                        )
                    }
                }
            ) { padding ->
                when (tab) {
                    Tab.HOME -> HomeScreen(
                        ar, input, { input = it }, used, history, context,
                        { used++ }, padding
                    )
                    Tab.HISTORY -> HistoryScreen(ar, history, padding)
                    Tab.SETTINGS -> SettingsScreen(
                        ar, language, { language = it }, dark, { dark = it },
                        context, padding
                    )
                    Tab.PRO -> ProScreen(ar, padding)
                }
            }
        }
    }
}

private fun saveCopyHistory(context: Context, history: List<CopyItem>) {
    val prefs = context.getSharedPreferences("smart_pro_copy", Context.MODE_PRIVATE)
    prefs.edit().apply {
        (0 until 10).forEach { remove("history_$it") }
        history.take(10).forEachIndexed { index, item ->
            putString("history_$index", item.text)
        }
    }.apply()
}

@Composable
private fun HomeScreen(
    ar: Boolean,
    input: String,
    onInput: (String) -> Unit,
    used: Int,
    history: MutableList<CopyItem>,
    context: Context,
    onUsed: () -> Unit,
    padding: PaddingValues
) {
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val image = InputImage.fromFilePath(context, uri)
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    .process(image)
                    .addOnSuccessListener { result ->
                        onInput(result.text)
                        Toast.makeText(context, if (ar) "تم استخراج النص من الصورة" else "Text extracted from image", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(context, if (ar) "تعذر قراءة الصورة" else "Could not read image", Toast.LENGTH_LONG).show()
                    }
            }.onFailure {
                Toast.makeText(context, if (ar) "تعذر فتح الصورة" else "Could not open image", Toast.LENGTH_LONG).show()
            }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.ContentCopy, null,
                        Modifier.size(46.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (ar) "انسخ النصوص بذكاء" else "Copy text smarter",
                        fontSize = 21.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (ar) "الصق النص هنا لتنظيفه ونسخه بسهولة"
                        else "Paste text here to clean and copy it",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = onInput,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        label = { Text(if (ar) "النص" else "Text") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (input.isNotBlank()) {
                                    val cm = context.getSystemService(
                                        Context.CLIPBOARD_SERVICE
                                    ) as ClipboardManager
                                    cm.setPrimaryClip(
                                        ClipData.newPlainText("Smart Pro Copy", input)
                                    )
                                    history.add(
                                        0, CopyItem(
                                            input,
                                            if (ar) "من التطبيق" else "From app"
                                        )
                                    )
                                    while (history.size > 10)
                                        history.removeAt(history.lastIndex)
                                    saveCopyHistory(context, history)
                                    onUsed()
                                }
                            },
                            enabled = input.isNotBlank()
                        ) {
                            Text(if (ar) "نسخ النص" else "Copy text")
                        }
                        OutlinedButton(
                            onClick = {
                                onInput(
                                    input.replace(Regex("https?://\\S+"), "")
                                        .replace(Regex("\\s+"), " ")
                                        .trim()
                                )
                            },
                            enabled = input.isNotBlank()
                        ) {
                            Text(if (ar) "تنظيف" else "Clean")
                        }
                        OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                            Text(if (ar) "استخراج من صورة" else "OCR image")
                        }
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (ar) "النسخة المجانية" else "Free plan",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (ar) "استخدم النسخ الأساسي. الحد التجريبي: 10 عمليات في هذه النسخة الأولية."
                        else "Basic copying. Prototype limit: 10 copies in this starter build."
                    )
                    LinearProgressIndicator(
                        progress = { used.coerceAtMost(10) / 10f },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    )
                    Text("$used / 10", modifier = Modifier.align(Alignment.End))
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (ar) "الوصول إلى النصوص" else "Screen text access",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (ar) "فعّل خدمة إمكانية الوصول ليظهر زر النسخ العائم فوق التطبيقات. عند تحديد نص ثم الضغط على الزر يمكنك تنظيفه ونسخه."
                        else "Enable the accessibility service to show the floating copy bubble over other apps. Select text, tap the bubble, then clean or copy it."
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            )
                        }
                    ) {
                        Text(
                            if (ar) "فتح إعدادات إمكانية الوصول"
                            else "Open Accessibility settings"
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    ) {
                        Text(
                            if (ar) "إعداد الظهور فوق التطبيقات"
                            else "Overlay permission settings"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    ar: Boolean,
    history: List<CopyItem>,
    padding: PaddingValues
) {
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Text(
            if (ar) "آخر عمليات النسخ" else "Recent copies",
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        if (history.isEmpty()) {
            Text(if (ar) "لا يوجد سجل بعد." else "No history yet.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(item.text)
                        Text(
                            item.source,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    ar: Boolean,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    dark: Boolean,
    onDark: (Boolean) -> Unit,
    context: Context,
    padding: PaddingValues
) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            if (ar) "الإعدادات" else "Settings",
            fontSize = 22.sp, fontWeight = FontWeight.Bold
        )
        Text(
            if (ar) "لغة التطبيق" else "App language",
            fontWeight = FontWeight.SemiBold
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = language == AppLanguage.AR,
                onClick = { onLanguage(AppLanguage.AR) },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text("العربية") }
            SegmentedButton(
                selected = language == AppLanguage.EN,
                onClick = { onLanguage(AppLanguage.EN) },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) { Text("English") }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (ar) "الوضع الداكن" else "Dark mode")
            Switch(checked = dark, onCheckedChange = onDark)
        }
        OutlinedButton(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        ) {
            Text(
                if (ar) "إعدادات خدمة قراءة النصوص"
                else "Text access service settings"
            )
        }
    }
}

@Composable
private fun ProScreen(ar: Boolean, padding: PaddingValues) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Column(Modifier.padding(22.dp)) {
                Text(
                    "SMART PRO",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp
                )
                Text(
                    if (ar) "نسخ أكثر وأدوات ذكية إضافية"
                    else "More copying and extra smart tools",
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Text(
            if (ar) "ميزات الخطة المميزة" else "Pro features",
            fontWeight = FontWeight.Bold
        )
        listOf(
            if (ar) "حدود استخدام أعلى" else "Higher usage limits",
            if (ar) "أدوات تنظيف النصوص" else "Text cleaning tools",
            if (ar) "إدارة سجل النسخ" else "Clipboard history management"
        ).forEach { Text("✓  $it") }
        Text(
            if (ar) "الاشتراك والدفع غير مفعّلين في هذه النسخة الأولية."
            else "Subscriptions and payments are not enabled in this starter build.",
            color = MaterialTheme.colorScheme.error
        )
    }
}
