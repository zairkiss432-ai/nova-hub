package com.novahub.app.features

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.navigation.NavController
import com.novahub.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- Lector PDF
@Composable
fun PdfScreen(nav: NavController) {
    val ctx = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { uri = it; error = null } }

    val opened = remember(uri) {
        val u = uri
        if (u == null) null else try {
            val pfd = ctx.contentResolver.openFileDescriptor(u, "r")!!
            Pair(pfd, PdfRenderer(pfd))
        } catch (e: Exception) { error = "No se pudo abrir el PDF (¿está protegido o dañado?)"; null }
    }
    DisposableEffect(opened) { onDispose { runCatching { opened?.second?.close(); opened?.first?.close() } } }

    ScreenScaffold("Lector PDF", { nav.popBackStack() }, actions = {
        if (opened != null) {
            TextButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f) }) { Text("➖") }
            TextButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(3f) }) { Text("➕") }
        }
        TextButton(onClick = { pick.launch(arrayOf("application/pdf")) }) { Text("📂 Abrir") }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (opened == null) {
                Column {
                    error?.let { ErrorBox(it) }
                    Centered("📕", "Lector PDF", "Abre cualquier PDF de tu dispositivo.", "Abrir PDF") { pick.launch(arrayOf("application/pdf")) }
                }
            } else {
                val renderer = opened.second
                val screenW = LocalConfiguration.current.screenWidthDp
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    LazyColumn(Modifier.width((screenW * zoom).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(renderer.pageCount) { i ->
                            var bmp by remember(i, zoom) { mutableStateOf<Bitmap?>(null) }
                            LaunchedEffect(i, zoom) {
                                bmp = withContext(Dispatchers.IO) {
                                    synchronized(renderer) {
                                        runCatching {
                                            renderer.openPage(i).use { p ->
                                                val w = (1080 * zoom).toInt()
                                                val h = (w.toFloat() * p.height / p.width).toInt()
                                                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                                b.eraseColor(Color.WHITE)
                                                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                b
                                            }
                                        }.getOrNull()
                                    }
                                }
                            }
                            val b = bmp
                            if (b != null) Image(b.asImageBitmap(), "Página ${i + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                            else Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Escáner
private fun decodeUpright(file: File): Bitmap? {
    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
    val raw = BitmapFactory.decodeFile(file.path, opts) ?: return null
    val rot = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (rot == 0f) return raw
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot) }, true)
}

/** Filtro tipo "documento": escala de grises con contraste alto. */
private fun docFilter(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val cm = ColorMatrix().apply { setSaturation(0f) }
    val c = 1.6f; val t = (-0.5f * c + 0.5f) * 255f - 20f
    cm.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    android.graphics.Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
    return out
}

@Composable
fun ScannerScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember { mutableStateListOf<Bitmap>() }
    var bw by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    val tmp = remember { File(ctx.cacheDir, "scan_tmp.jpg") }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) st.launch(scope) {
            val b = withContext(Dispatchers.IO) { decodeUpright(tmp)?.let { if (bw) docFilter(it) else it } }
                ?: throw Exception("No se pudo leer la foto")
            pages.add(b)
        }
    }
    fun capture() = takePicture.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", tmp))

    fun export() = st.launch(scope) {
        val name = "Escaneo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".pdf"
        withContext(Dispatchers.IO) {
            val doc = PdfDocument()
            pages.forEachIndexed { i, b ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(b.width, b.height, i + 1).create())
                page.canvas.drawBitmap(b, 0f, 0f, null)
                doc.finishPage(page)
            }
            val dir = File(ctx.filesDir, "scans").apply { mkdirs() }
            File(dir, name).outputStream().use { doc.writeTo(it) }
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NOVA HUB")
            }
            ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)?.let { u ->
                ctx.contentResolver.openOutputStream(u)?.use { doc.writeTo(it) }
            }
            doc.close()
        }
        ctx.toast("PDF guardado en Descargas/NOVA HUB")
        pages.clear()
    }

    ScreenScaffold("Escáner de documentos", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(bw, { bw = it }); Spacer(Modifier.width(8.dp)); Text("Filtro de documento (blanco y negro)")
            }
            Button(onClick = { capture() }, enabled = !st.loading, modifier = Modifier.fillMaxWidth()) { Text("📷 Escanear página ${pages.size + 1}") }
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) }
            pages.forEachIndexed { i, b ->
                NeonCard(Modifier.fillMaxWidth()) {
                    Image(b.asImageBitmap(), "Página ${i + 1}", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Página ${i + 1}", fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f))
                        TextButton(onClick = { pages.removeAt(i) }) { Text("Quitar") }
                    }
                }
            }
            if (pages.isNotEmpty()) {
                Button(onClick = { export() }, enabled = !st.loading, modifier = Modifier.fillMaxWidth()) { Text("💾 Exportar a PDF (${pages.size} pág.)") }
                OutlinedButton(onClick = {
                    st.launch(scope) { text = pages.toList().map { DocText.ocr(it) }.joinToString("\n\n") }
                }, enabled = !st.loading, modifier = Modifier.fillMaxWidth()) { Text("🔤 Extraer texto (OCR)") }
            }
            if (text.isNotBlank()) NeonCard(Modifier.fillMaxWidth()) {
                SelectionText(text)
                OutlinedButton(onClick = { ctx.copyText(text) }) { Text("📋 Copiar texto") }
            }
        }
    }
}

@Composable
private fun SelectionText(t: String) {
    androidx.compose.foundation.text.selection.SelectionContainer { Text(t) }
}

// ---------------------------------------------------------------- Administrador de archivos
interface FsNode {
    val name: String
    val isDir: Boolean
    val size: Long
    val modified: Long
    fun uri(ctx: Context): Uri
    fun children(): List<FsNode>
    fun delete(): Boolean
    fun rename(newName: String): Boolean
}

class FileNode(val f: File) : FsNode {
    override val name get() = f.name
    override val isDir get() = f.isDirectory
    override val size get() = f.length()
    override val modified get() = f.lastModified()
    override fun uri(ctx: Context): Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    override fun children(): List<FsNode> = (f.listFiles() ?: emptyArray()).map { FileNode(it) }
    override fun delete() = f.deleteRecursively()
    override fun rename(newName: String) = f.renameTo(File(f.parentFile, newName))
}

class DocNode(val d: DocumentFile) : FsNode {
    override val name get() = d.name ?: "?"
    override val isDir get() = d.isDirectory
    override val size get() = d.length()
    override val modified get() = d.lastModified()
    override fun uri(ctx: Context): Uri = d.uri
    override fun children(): List<FsNode> = d.listFiles().map { DocNode(it) }
    override fun delete() = d.delete()
    override fun rename(newName: String) = d.renameTo(newName)
}

private fun humanSize(b: Long): String = when {
    b < 1024 -> "$b B"; b < 1048576 -> "%.1f KB".format(b / 1024.0)
    b < 1073741824 -> "%.1f MB".format(b / 1048576.0); else -> "%.2f GB".format(b / 1073741824.0)
}

@Composable
fun FilesScreen(nav: NavController) {
    val ctx = LocalContext.current
    val stack = remember { mutableStateListOf<FsNode>() }
    var entries by remember { mutableStateOf<List<FsNode>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<FsNode?>(null) }
    var renaming by remember { mutableStateOf<FsNode?>(null) }
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<FsNode?>(null) }

    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            DocumentFile.fromTreeUri(ctx, u)?.let { stack.clear(); stack.add(DocNode(it)) }
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        val cur = stack.lastOrNull()
        if (u != null && cur is FileNode) {
            val name = ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && i >= 0) c.getString(i) else null
            } ?: "archivo"
            runCatching {
                ctx.contentResolver.openInputStream(u)!!.use { inp -> File(cur.f, name).outputStream().use { inp.copyTo(it) } }
                refresh++
            }.onFailure { ctx.toast("No se pudo importar") }
        }
    }

    LaunchedEffect(stack.lastOrNull(), refresh) {
        val cur = stack.lastOrNull()
        entries = if (cur == null) emptyList() else withContext(Dispatchers.IO) {
            cur.children().sortedWith(compareByDescending<FsNode> { it.isDir }.thenBy { it.name.lowercase() })
        }
    }
    BackHandler(stack.size > 1) { stack.removeAt(stack.lastIndex) }

    fun openFile(n: FsNode) {
        val ext = MimeTypeMap.getFileExtensionFromUrl(n.name.replace(" ", "_"))
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "*/*"
        try {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(n.uri(ctx), mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), n.name))
        } catch (e: Exception) { ctx.toast("No hay una app para abrir este archivo") }
    }
    fun share(n: FsNode) {
        val ext = MimeTypeMap.getFileExtensionFromUrl(n.name.replace(" ", "_"))
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "*/*"
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, n.uri(ctx)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir"))
    }

    ScreenScaffold("Archivos", { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (stack.size == 1) stack.clear() else nav.popBackStack() },
        actions = { if (stack.lastOrNull() is FileNode) TextButton(onClick = { importFile.launch(arrayOf("*/*")) }) { Text("⬇ Importar") } }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (stack.isEmpty()) {
                NeonCard(Modifier.fillMaxWidth(), onClick = { stack.add(FileNode(ctx.filesDir)) }) {
                    Text("📦 Almacenamiento de NOVA HUB", fontWeight = FontWeight.Bold)
                    Text("Escaneos, descargas e importaciones de la app", fontSize = 13.sp)
                }
                NeonCard(Modifier.fillMaxWidth(), onClick = { pickTree.launch(null) }) {
                    Text("📂 Elegir carpeta del dispositivo", fontWeight = FontWeight.Bold)
                    Text("Descargas, Documentos… (tú decides a qué carpeta das acceso)", fontSize = 13.sp)
                }
            } else {
                Text(stack.joinToString(" › ") { if (it is FileNode && it.f == ctx.filesDir) "NOVA HUB" else it.name }, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entries.isEmpty()) Text("Carpeta vacía", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(entries) { n ->
                        NeonCard(Modifier.fillMaxWidth(), onClick = { if (n.isDir) stack.add(n) else openFile(n) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (n.isDir) "📁" else "📄", fontSize = 24.sp); Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(n.name, maxLines = 1)
                                    Text((if (n.isDir) "Carpeta" else humanSize(n.size)) + " · " +
                                        SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()).format(Date(n.modified)),
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box {
                                    TextButton(onClick = { menuFor = n }) { Text("⋮", fontSize = 20.sp) }
                                    DropdownMenu(menuFor == n, { menuFor = null }) {
                                        if (!n.isDir) DropdownMenuItem(text = { Text("Compartir") }, onClick = { menuFor = null; share(n) })
                                        DropdownMenuItem(text = { Text("Renombrar") }, onClick = { menuFor = null; renaming = n; newName = n.name })
                                        DropdownMenuItem(text = { Text("Eliminar") }, onClick = { menuFor = null; confirmDelete = n })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    renaming?.let { n ->
        AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Renombrar") },
            text = { OutlinedTextField(newName, { newName = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                if (newName.isNotBlank() && !newName.contains('/') && n.rename(newName.trim())) refresh++ else ctx.toast("No se pudo renombrar")
                renaming = null
            }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } })
    }
    confirmDelete?.let { n ->
        AlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text("¿Eliminar?") },
            text = { Text("“${n.name}” se eliminará de forma permanente.") },
            confirmButton = { TextButton(onClick = { if (n.delete()) refresh++ else ctx.toast("No se pudo eliminar"); confirmDelete = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } })
    }
}
