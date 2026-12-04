package com.offlinekit.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File

object Shared {
    var text by mutableStateOf("")
    var tab by mutableIntStateOf(0)
}

private val Dim = Color(0xFF9A9A9A)
private val Line = Color(0xFF2B2B2B)
private val CardC = Color(0xFF141414)
private val R = RoundedCornerShape(22.dp)
private val Rs = RoundedCornerShape(16.dp)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Color.White, onPrimary = Color.Black, background = Color.Black, surface = Color.Black,
        onSurface = Color.White, surfaceVariant = CardC, onSurfaceVariant = Dim, outline = Line,
        secondaryContainer = Color(0xFF242424), onSecondaryContainer = Color.White
    ),
    shapes = Shapes(
        small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)
    ),
    content = content
)

@Composable
fun App() = AppTheme {
    val items = listOf("مسح OCR" to Icons.Outlined.DocumentScanner, "ترجمة" to Icons.Outlined.Translate, "صوت" to Icons.Outlined.RecordVoiceOver)
    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A0A0A)) {
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = Shared.tab == i, onClick = { Shared.tab = i },
                        icon = { Icon(icon, null) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = Color.White, selectedIconColor = Color.Black, selectedTextColor = Color.White,
                            unselectedIconColor = Dim, unselectedTextColor = Dim
                        )
                    )
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Bolt, null, tint = Color.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Offline Kit", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("يعمل بدون إنترنت · وبالإنترنت لكل اللغات", fontSize = 11.sp, color = Dim)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (Shared.tab) { 0 -> OcrScreen(); 1 -> TranslateScreen(); else -> VoiceScreen() }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

// ---------- shared components ----------
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(R).background(CardC).border(1.dp, Line, R).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content
)

@Composable
fun Pill(text: String, icon: ImageVector, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    if (filled) Button(onClick, modifier.height(50.dp), enabled = enabled, shape = Rs) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text, fontWeight = FontWeight.SemiBold)
    } else OutlinedButton(onClick, modifier.height(50.dp), enabled = enabled, shape = Rs, border = BorderStroke(1.dp, Line)) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text)
    }
}

@Composable
fun ModeChips(mode: Int, onMode: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("تلقائي", "أوفلاين", "أونلاين").forEachIndexed { i, s ->
        FilterChip(
            selected = mode == i, onClick = { onMode(i) }, label = { Text(s) }, shape = RoundedCornerShape(14.dp),
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.White, selectedLabelColor = Color.Black),
            border = FilterChipDefaults.filterChipBorder(enabled = true, selected = mode == i, borderColor = Line)
        )
    }
}

@Composable
fun LangPicker(label: String, value: Lang?, auto: Boolean, modifier: Modifier = Modifier, onPick: (Lang?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, shape = Rs, border = BorderStroke(1.dp, Line),
            modifier = Modifier.fillMaxWidth().height(54.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 10.sp, color = Dim)
                Text(value?.name ?: "تلقائي · Auto", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 380.dp)) {
            if (auto) DropdownMenuItem({ Text("تلقائي · Auto") }, { onPick(null); open = false })
            LANGS.distinctBy { it.tag }.forEach { l -> DropdownMenuItem({ Text(l.name) }, { onPick(l); open = false }) }
        }
    }
}

@Composable
fun Status(s: String) { if (s.isNotEmpty()) Text(s, fontSize = 12.sp, color = Dim) }

@Composable
fun ModelsPanel(
    title: String, subtitle: String, items: List<Lang>, installed: (Lang) -> Boolean,
    progress: (Lang) -> Float?, onDownload: (Lang) -> Unit, onDelete: (Lang) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Download, null); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, fontSize = 11.sp, color = Dim) }
            IconButton({ open = !open }) { Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null) }
        }
        if (open) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, shape = Rs,
                placeholder = { Text("بحث عن لغة…") }, leadingIcon = { Icon(Icons.Outlined.Search, null) })
            items.filter { q.isBlank() || it.name.contains(q, true) }.forEach { l ->
                val p = progress(l); val ok = installed(l)
                Row(Modifier.fillMaxWidth().clip(Rs).border(1.dp, Line, Rs).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p != null) LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(4.dp)))
                        else Text(if (ok) "محمّل ✓" else "غير محمّل", fontSize = 11.sp, color = Dim)
                    }
                    if (ok) IconButton({ onDelete(l) }) { Icon(Icons.Outlined.Delete, null) }
                    else IconButton({ onDownload(l) }, enabled = p == null) { Icon(Icons.Outlined.CloudDownload, null) }
                }
            }
        }
    }
}

fun copy(ctx: Context, s: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("t", s))
}

// ---------- OCR ----------
@Composable
fun OcrScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var lang by remember { mutableStateOf(LANGS[0]) }
    var mode by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val installed = remember { mutableStateMapOf<String, Boolean>() }
    val prog = remember { mutableStateMapOf<String, Float>() }
    LaunchedEffect(Unit) { LANGS.forEach { installed[it.tess] = Engine.hasOcr(it.tess) } }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> u?.let { bmp = Engine.loadBitmap(it) } }
    val camFile = remember { File(ctx.cacheDir, "cam.jpg") }
    val camUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.fp", camFile) }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) bmp = Engine.loadBitmap(camUri) }

    Panel {
        Text("مسح النص من صورة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Box(Modifier.fillMaxWidth().height(200.dp).clip(R).background(Color.Black).border(1.dp, Line, R), contentAlignment = Alignment.Center) {
            val b = bmp
            if (b == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Image, null, Modifier.size(40.dp), tint = Dim); Text("اختر صورة أو التقطها", color = Dim, fontSize = 12.sp)
            } else Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("المعرض", Icons.Outlined.PhotoLibrary, Modifier.weight(1f), filled = false) { gallery.launch("image/*") }
            Pill("الكاميرا", Icons.Outlined.PhotoCamera, Modifier.weight(1f), filled = false) { cam.launch(camUri) }
        }
        LangPicker("لغة النص في الصورة", lang, false) { lang = it ?: lang }
        ModeChips(mode) { mode = it }
        Pill(if (busy) "جارٍ المسح…" else "ابدأ المسح", Icons.Outlined.DocumentScanner, Modifier.fillMaxWidth(), enabled = bmp != null && !busy) {
            scope.launch {
                busy = true; status = ""
                try { val r = Engine.ocr(bmp!!, lang, mode); Shared.text = r.first; status = r.second }
                catch (e: Exception) { status = "خطأ: ${e.message}" }
                busy = false
            }
        }
        Status(status)
    }
    Panel {
        Text("النتيجة", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(Shared.text, { Shared.text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp), shape = Rs)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("نسخ", Icons.Outlined.ContentCopy, Modifier.weight(1f), filled = false) { copy(ctx, Shared.text) }
            Pill("ترجم", Icons.Outlined.Translate, Modifier.weight(1f), filled = false) { Shared.tab = 1 }
            Pill("انطق", Icons.Outlined.VolumeUp, Modifier.weight(1f), filled = false) { Shared.tab = 2 }
        }
    }
    ModelsPanel("نماذج OCR", "حمّل اللغات لتعمل بدون إنترنت (العربية والإنجليزية مضمّنة)", LANGS,
        { installed[it.tess] == true }, { prog[it.tess] },
        { l ->
            scope.launch {
                try { prog[l.tess] = 0f; Engine.downloadOcr(l.tess) { p -> prog[l.tess] = p }; installed[l.tess] = true }
                catch (e: Exception) { status = "فشل التحميل: ${e.message}" }
                prog.remove(l.tess)
            }
        }, { l -> Engine.deleteOcr(l.tess); installed[l.tess] = false })
}

// ---------- Translate ----------
@Composable
fun TranslateScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var src by remember { mutableStateOf<Lang?>(null) }
    var tgt by remember { mutableStateOf(LANGS.first { it.tag == "ar" }) }
    var out by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val installed = remember { mutableStateMapOf<String, Boolean>() }
    val prog = remember { mutableStateMapOf<String, Float>() }
    val mlLangs = remember { LANGS.filter { Engine.mlOk(it) }.distinctBy { it.ml } }
    LaunchedEffect(Unit) { mlLangs.forEach { installed[it.ml] = Engine.modelOn(it) } }

    Panel {
        Text("الترجمة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        LangPicker("من", src, true) { src = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            IconButton({ val s = src; if (s != null) { src = tgt; tgt = s } }) { Icon(Icons.Outlined.SwapVert, null) }
        }
        LangPicker("إلى", tgt, false) { tgt = it ?: tgt }
        OutlinedTextField(Shared.text, { Shared.text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), shape = Rs, placeholder = { Text("اكتب النص هنا…") })
        ModeChips(mode) { mode = it }
        Pill(if (busy) "جارٍ الترجمة…" else "ترجم", Icons.Outlined.Translate, Modifier.fillMaxWidth(), enabled = !busy && Shared.text.isNotBlank()) {
            scope.launch {
                busy = true; status = ""
                try { val r = Engine.translate(Shared.text, src, tgt, mode); out = r.first; status = r.second }
                catch (e: Exception) { status = "خطأ: ${e.message}" }
                busy = false
            }
        }
        Status(status)
    }
    Panel {
        Text("الترجمة", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(out, { out = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), shape = Rs)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("نسخ", Icons.Outlined.ContentCopy, Modifier.weight(1f), filled = false) { copy(ctx, out) }
            Pill("انطق", Icons.Outlined.VolumeUp, Modifier.weight(1f), filled = false) { status = Engine.speak(out, tgt, 0) }
        }
    }
    ModelsPanel("نماذج الترجمة", "حمّل لغتين (والإنجليزية تُحمّل معهم) للترجمة بدون إنترنت", mlLangs,
        { installed[it.ml] == true }, { prog[it.ml] },
        { l ->
            scope.launch {
                prog[l.ml] = 0.5f
                try { Engine.downloadModel(l); installed[l.ml] = true; installed["en"] = true }
                catch (e: Exception) { status = "فشل التحميل: ${e.message}" }
                prog.remove(l.ml)
            }
        }, { l -> scope.launch { try { Engine.deleteModel(l); installed[l.ml] = false } catch (_: Exception) {} } })
}

// ---------- Voice ----------
@Composable
fun VoiceScreen() {
    val ctx = LocalContext.current
    var lang by remember { mutableStateOf(LANGS.first { it.tag == "ar" }) }
    var mode by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    Panel {
        Text("توليد الصوت", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        LangPicker("لغة النطق", lang, false) { lang = it ?: lang }
        OutlinedTextField(Shared.text, { Shared.text = it }, Modifier.fillMaxWidth().heightIn(min = 150.dp), shape = Rs, placeholder = { Text("اكتب النص الذي تريد نطقه…") })
        ModeChips(mode) { mode = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("انطق", Icons.Outlined.PlayArrow, Modifier.weight(1f), enabled = Shared.text.isNotBlank() && Engine.ttsReady) {
                status = Engine.speak(Shared.text, lang, mode)
            }
            Pill("إيقاف", Icons.Outlined.Stop, Modifier.weight(1f), filled = false) { Engine.stop() }
        }
        Status(status)
    }
    key(refresh) {
        ModelsPanel("نماذج الصوت", "الأصوات الأوفلاين تُثبَّت من محرك النطق بالجهاز", LANGS.distinctBy { it.tag },
            { Engine.ttsReady && Engine.offlineVoice(it) }, { null },
            { _ ->
                try { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                catch (_: Exception) { try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {} }
                refresh++
            }, { _ -> try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {} })
    }
}
