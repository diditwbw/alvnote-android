package com.alvnote.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alvnote.app.R
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.BillingGatewaysResponse
import com.alvnote.core.data.network.BillingTransactionDto
import com.alvnote.core.data.network.UpgradePlanResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale

private fun formatIdr(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
    return "Rp ${nf.format(amount)}"
}

private fun readImageBytes(context: Context, uri: Uri): Triple<String, String, ByteArray>? {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "image/jpeg"
    var fileName = "proof.jpg"
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
        }
    }
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    return Triple(fileName, mime, bytes)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingScreen(
    apiService: ApiService,
    accessToken: String,
    currentTier: String,
    onPlanUpdated: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val colors = AlvnoteTheme.colors

    var activeCycle by remember { mutableStateOf("monthly") }
    var selectedMethod by remember { mutableStateOf("qris_static") }
    var gatewaysState by remember { mutableStateOf(BillingGatewaysResponse()) }
    var qrisBytes by remember { mutableStateOf<ByteArray?>(null) }
    var transactions by remember { mutableStateOf<List<BillingTransactionDto>>(emptyList()) }
    var activeOrder by remember { mutableStateOf<UpgradePlanResponseDto?>(null) }

    var isLoading by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isUploadingProof by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun reloadAll() {
        isLoading = true
        errorMessage = null
        try {
            val gw = withContext(Dispatchers.IO) { apiService.getBillingGateways() }
            gatewaysState = gw
            val enabledIds = gw.gateways.filter { it.enabled }.map { it.id }
            if (selectedMethod !in enabledIds && enabledIds.isNotEmpty()) {
                selectedMethod = enabledIds.first()
            }
            qrisBytes = withContext(Dispatchers.IO) { apiService.getBillingQrisBytes() }
            transactions = withContext(Dispatchers.IO) { apiService.getBillingTransactions(accessToken) }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Gagal memuat data langganan"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(accessToken) {
        reloadAll()
    }

    val proofPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val order = activeOrder ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isUploadingProof = true
            errorMessage = null
            statusMessage = null
            try {
                val payload = withContext(Dispatchers.IO) { readImageBytes(context, uri) }
                if (payload == null) {
                    errorMessage = "Gagal membaca file gambar"
                } else if (payload.third.size > 5 * 1024 * 1024) {
                    errorMessage = "Ukuran file maksimal 5 MB"
                } else {
                    withContext(Dispatchers.IO) {
                        apiService.uploadBillingProof(
                            accessToken = accessToken,
                            txId = order.transactionId,
                            fileName = payload.first,
                            mimeType = payload.second,
                            bytes = payload.third,
                        )
                    }
                    statusMessage = "Bukti pembayaran berhasil diunggah dan menunggu verifikasi admin."
                    transactions = withContext(Dispatchers.IO) { apiService.getBillingTransactions(accessToken) }
                }
            } catch (e: Exception) {
                errorMessage = e.message ?: "Gagal mengunggah bukti pembayaran"
            } finally {
                isUploadingProof = false
            }
        }
    }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        statusMessage = "$label disalin ke clipboard"
    }

    fun createUpgradeOrder(planId: String) {
        scope.launch {
            isSubmitting = true
            errorMessage = null
            statusMessage = null
            try {
                val res = withContext(Dispatchers.IO) {
                    apiService.upgradeBillingPlan(accessToken, planId, activeCycle, selectedMethod)
                }
                activeOrder = res
                statusMessage = res.message
                transactions = withContext(Dispatchers.IO) { apiService.getBillingTransactions(accessToken) }
                onPlanUpdated()
                scrollState.animateScrollTo(0)
            } catch (e: Exception) {
                errorMessage = e.message ?: "Gagal membuat order"
            } finally {
                isSubmitting = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paket & Pembayaran") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Kembali",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            errorMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.danger.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            statusMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.success.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = colors.success,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Panel Pembayaran Aktif (QRIS / Transfer Bank + Unggah Bukti)
            activeOrder?.let { order ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (order.paymentMethod == "bank_transfer") {
                                "Menunggu Pembayaran Transfer Bank"
                            } else {
                                "Menunggu Pembayaran QRIS"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Invoice: ${order.invoiceNumber.ifBlank { order.transactionId }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )

                        if (order.paymentMethod == "bank_transfer") {
                            val bankGw = gatewaysState.gateways.find { it.id == "bank_transfer" }
                            val bankName = order.bankName.ifBlank { bankGw?.bankName ?: "Nama bank" }
                            val accNum = order.accountNumber.ifBlank { bankGw?.accountNumber ?: "0000 0000 00" }
                            val accHolder = order.accountHolder.ifBlank { bankGw?.accountHolder ?: "Nama pemilik rekening" }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.bgSurface)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Bank: $bankName", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("No. Rek: $accNum", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    OutlinedButton(onClick = { copyToClipboard("Nomor rekening", accNum) }) {
                                        Text("Salin")
                                    }
                                }
                                Text("Atas Nama: $accHolder", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                        } else {
                            val bmp = remember(qrisBytes) {
                                qrisBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                            }
                            if (bmp != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "QRIS Pembayaran",
                                        modifier = Modifier.size(210.dp),
                                    )
                                }
                            } else {
                                Text(
                                    text = "Gambar QRIS belum tersedia dari server.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Nominal Transfer Tepat:", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                Text(
                                    text = formatIdr(order.amountIdr),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.success,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            OutlinedButton(onClick = { copyToClipboard("Nominal", order.amountIdr.toString()) }) {
                                Text("Salin Nominal")
                            }
                        }

                        Button(
                            onClick = { proofPicker.launch("image/*") },
                            enabled = !isUploadingProof,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isUploadingProof) "Mengunggah Bukti..." else "Unggah Bukti Pembayaran (JPG/PNG)")
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(gatewaysState.adminTelegramUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Butuh bantuan? Hubungi Admin di Telegram")
                        }
                    }
                }
            }

            // Toggle Siklus Tagihan
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = activeCycle == "monthly",
                    onClick = { activeCycle = "monthly" },
                    label = { Text("Bulanan") },
                )
                FilterChip(
                    selected = activeCycle == "yearly",
                    onClick = { activeCycle = "yearly" },
                    label = { Text("Tahunan (Hemat 2 Bulan)") },
                )
            }

            // Pilihan Metode Pembayaran Dinamis dari /api/billing/gateways
            val activeGateways = gatewaysState.gateways.filter { it.enabled }
            if (activeGateways.isNotEmpty()) {
                Text("Metode Pembayaran:", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeGateways.forEach { gw ->
                        FilterChip(
                            selected = selectedMethod == gw.id,
                            onClick = { selectedMethod = gw.id },
                            label = { Text(gw.name) },
                        )
                    }
                }
            }

            // Kartu Paket
            PlanSummaryCard(
                title = "Free",
                price = "Rp 0 / bulan",
                subtitle = "Gratis selamanya",
                features = listOf(
                    "Kuota 10 MB • Maks. 2 MB/lampiran",
                    "1 Tema (Midnight Blue) • 3 warna penanda",
                    "Buku catatan: Maks. 5",
                    "Kunci aplikasi • Arsip catatan • Mode offline penuh",
                    "Ekspor teks biasa (cadangan terenkripsi penuh tetap tersedia)",
                ),
                isCurrent = currentTier.equals("free", ignoreCase = true),
                buttonLabel = "Paket Saat Ini",
                enabled = false,
                onSelect = {},
            )

            PlanSummaryCard(
                title = "Essential",
                price = if (activeCycle == "monthly") "Rp 50.000 / bulan" else "Rp 500.000 / tahun",
                subtitle = if (activeCycle == "monthly") "Tagihan bulanan" else "Setara Rp 41.667 / bulan (bayar 10 bulan)",
                features = listOf(
                    "Kuota 1 GB • Maks. 10 MB/lampiran",
                    "3 Tema (Midnight Blue, Soft Purple, Sage Green) • 5 warna penanda",
                    "Buku catatan: Maks. 10",
                    "Kunci aplikasi • Arsip catatan • Kunci catatan • Pengingat",
                    "Ekspor semua format • Mode offline penuh",
                ),
                isCurrent = currentTier.equals("essential", ignoreCase = true),
                buttonLabel = if (currentTier.equals("essential", ignoreCase = true)) "Paket Saat Ini" else "Pilih Essential",
                enabled = !currentTier.equals("essential", ignoreCase = true) && !isSubmitting,
                onSelect = { createUpgradeOrder("essential") },
            )

            PlanSummaryCard(
                title = "Pro",
                price = if (activeCycle == "monthly") "Rp 120.000 / bulan" else "Rp 1.200.000 / tahun",
                subtitle = if (activeCycle == "monthly") "Tagihan bulanan" else "Setara Rp 100.000 / bulan (bayar 10 bulan)",
                features = listOf(
                    "Kuota 5 GB • Maks. 20 MB/lampiran",
                    "Semua 9 tema warna • Warna penanda penuh",
                    "Buku catatan: Tak terbatas",
                    "Kunci aplikasi • Arsip • Kunci catatan • Pengingat",
                    "Riwayat versi catatan (Segera hadir) • Mode offline penuh",
                ),
                isCurrent = currentTier.equals("pro", ignoreCase = true),
                buttonLabel = if (currentTier.equals("pro", ignoreCase = true)) "Paket Saat Ini" else "Upgrade ke Pro",
                enabled = !currentTier.equals("pro", ignoreCase = true) && !isSubmitting,
                onSelect = { createUpgradeOrder("pro") },
            )

            // Informasi PPN, Aktivasi & Refund
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (gatewaysState.ppnEnabled) {
                            "• Pajak: Termasuk PPN ${gatewaysState.ppnRatePercent}%"
                        } else {
                            "• Pajak: Harga saat ini belum termasuk PPN"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "• Estimasi aktivasi: 5–30 menit (maks. 1×24 jam) setelah bukti diunggah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "• Kebijakan refund: Garansi pengembalian dana 7 hari pertama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }

            // Riwayat Transaksi
            if (transactions.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Riwayat Transaksi", style = MaterialTheme.typography.titleMedium)
                        transactions.forEachIndexed { idx, tx ->
                            if (idx > 0) HorizontalDivider(color = colors.border)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Alvnote ${tx.planId.uppercase()} • ${if (tx.billingCycle == "yearly") "1 Tahun" else "1 Bulan"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(formatIdr(tx.amountIdr), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                val statusText = when (tx.status) {
                                    "paid" -> "Disetujui"
                                    "pending" -> "Menunggu verifikasi"
                                    else -> "Ditolak"
                                }
                                val statusColor = when (tx.status) {
                                    "paid" -> colors.success
                                    "pending" -> colors.warning
                                    else -> colors.danger
                                }
                                Text(
                                    text = "${tx.invoiceNumber.ifBlank { tx.id }} • $statusText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColor,
                                )
                                if ((tx.status == "rejected" || tx.status == "cancelled") && tx.rejectReason.isNotBlank()) {
                                    Text(
                                        text = "Alasan: ${tx.rejectReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger,
                                    )
                                    OutlinedButton(onClick = {
                                        activeOrder = UpgradePlanResponseDto(
                                            message = "Silakan unggah ulang bukti pembayaran.",
                                            transactionId = tx.id,
                                            invoiceNumber = tx.invoiceNumber.ifBlank { tx.id },
                                            status = tx.status,
                                            amountIdr = tx.amountIdr,
                                            paymentMethod = tx.paymentMethod,
                                            bankName = tx.bankName,
                                            accountNumber = tx.accountNumber,
                                            accountHolder = tx.accountHolder,
                                        )
                                        scope.launch { scrollState.animateScrollTo(0) }
                                    }) {
                                        Text("Unggah Ulang Bukti")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PlanSummaryCard(
    title: String,
    price: String,
    subtitle: String,
    features: List<String>,
    isCurrent: Boolean,
    buttonLabel: String,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (isCurrent) {
                    Text(
                        text = "AKTIF",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.success,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(price, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            features.forEach { feat ->
                Text("✓ $feat", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onSelect,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(buttonLabel)
            }
        }
    }
}

