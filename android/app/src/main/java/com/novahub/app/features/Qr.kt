package com.novahub.app.features

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.novahub.app.G
import com.novahub.app.ui.*
import java.io.File

private fun makeQr(text: String, size: Int = 800): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) AColor.BLACK else AColor.WHITE }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
fun QrScreen(nav: NavController) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var kind by remember { mutableStateOf("Texto o enlace") }
    var text by remember { mutableStateOf("") }
    var ssid by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var scanned by remember { mutableStateOf<String?>(null) }

    fun payload(): String = if (kind == "Wi-Fi") {
        fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
        "WIFI:T:WPA;S:${esc(ssid)};P:${esc(pass)};;"
    } else text.trim()

    ScreenScaffold("Códigos QR", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            TabRow(selectedTabIndex = tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Crear QR") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Escanear") })
            }
            if (tab == 0) {
                ChipRow(listOf("Texto o enlace", "Wi-Fi"), kind) { kind = it; bmp = null }
                if (kind == "Wi-Fi") {
                    OutlinedTextField(ssid, { ssid = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre de la red") })
                    OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Contraseña") })
                } else {
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Escribe el texto o pega el enlace") })
                }
                val ready = if (kind == "Wi-Fi") ssid.isNotBlank() else text.isNotBlank()
                Button(enabled = ready, modifier = Modifier.fillMaxWidth(), onClick = {
                    bmp = runCatching { makeQr(payload()) }.getOrElse { ctx.toast("Texto demasiado largo para un QR"); null }
                }) { Text("Generar QR") }
                bmp?.let { b ->
                    Image(b.asImageBitmap(), "Código QR", Modifier.size(280.dp))
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val f = File(ctx.cacheDir, "qr.png")
                        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir QR"))
                    }) { Text("📤 Compartir imagen") }
                }
            } else {
                Text("Apunta la cámara a un código QR o de barras", fontSize = 14.sp)
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    val opts = GmsBarcodeScannerOptions.Builder().enableAutoZoom().build()
                    GmsBarcodeScanning.getClient(ctx, opts).startScan()
                        .addOnSuccessListener { b: Barcode -> scanned = b.rawValue }
                        .addOnFailureListener { ctx.toast("No se pudo abrir el escáner. Necesitas Google Play Services.") }
                }) { Text("📷 Escanear") }
                scanned?.let { r ->
                    NeonCard(Modifier.fillMaxWidth()) {
                        Text("Resultado", fontWeight = FontWeight.Bold)
                        Text(r)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { ctx.copyText(r) }) { Text("Copiar") }
                            if (r.startsWith("http://") || r.startsWith("https://")) {
                                Button(onClick = { G.browserQuery = r; nav.navigate("browser") }) { Text("Abrir enlace") }
                            }
                        }
                    }
                }
            }
        }
    }
}
