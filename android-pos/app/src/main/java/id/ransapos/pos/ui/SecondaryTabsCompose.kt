package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.ransapos.pos.CloseShiftContextData
import id.ransapos.pos.CloseShiftPaymentStat
import id.ransapos.pos.PosUiKit
import id.ransapos.pos.ShiftSalesTypeStat
import java.util.Locale

internal const val PACKAGING_TAB = 6

@Composable
fun HistoryComposeTab(state: PosUiStateHolder, actions: PosUiActions) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Canvas)
            .padding(16.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            item {
                OutlinedButton(onClick = actions::onPickHistoryDateFrom, shape = RoundedCornerShape(10.dp)) {
                    Text("Dari: ${state.historyDateFrom}", fontSize = 12.sp)
                }
            }
            item {
                OutlinedButton(onClick = actions::onPickHistoryDateTo, shape = RoundedCornerShape(10.dp)) {
                    Text("Sampai: ${state.historyDateTo}", fontSize = 12.sp)
                }
            }
            item {
                OutlinedTextField(
                    value = state.historySearchQuery,
                    onValueChange = actions::onHistorySearch,
                    placeholder = { Text("No Invoice / Nama...", fontSize = 12.sp, color = PosColors.TextSubtle) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PosColors.PureWhite,
                        unfocusedContainerColor = PosColors.SurfaceSoft
                    ),
                    modifier = Modifier.width(190.dp)
                )
            }
            item {
                Button(
                    onClick = actions::onPrintThermalRecap,
                    colors = ButtonDefaults.buttonColors(containerColor = PosColors.Navy, contentColor = PosColors.OnNavy),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(46.dp)
                ) { Text("Cetak Rekap Thermal", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }

        Spacer(Modifier.height(12.dp))
        // 4 KPI Summary Cards
        val s = state.historySummary
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiMiniCard("Transaksi", "${s.transactions}", PosColors.TextPrimary, Modifier.weight(1f))
            KpiMiniCard("Omzet", PosUiKit.formatRupiah(s.grossSales), PosColors.JadeGreen, Modifier.weight(1.3f))
            KpiMiniCard("Rata-rata", PosUiKit.formatRupiah(s.avgTicket), PosColors.Brand, Modifier.weight(1.2f))
            KpiMiniCard("Void", "${s.voidTransactions}", PosColors.Crimson, Modifier.weight(0.8f))
        }

        Spacer(Modifier.height(12.dp))
        if (state.historySales.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    state.historyFailed -> Button(onClick = actions::onLoadHistoryPage) { Text("Gagal memuat. Coba lagi") }
                    state.historyLoading -> Text("Memuat riwayat…")
                    else -> Text("Tidak ada transaksi yang cocok.", color = PosColors.TextMuted)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(state.historySales, key = { it.id }) { sale ->
                    val isVoid = sale.status != "completed"
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (isVoid) PosColors.CrimsonSoft else PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${sale.invoiceNumber} • ${sale.customerName ?: "Tamu"}", style = MaterialTheme.typography.titleMedium, color = PosColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${sale.createdAt ?: "-"} • ${sale.payments.joinToString(", ") { it.methodName }.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(PosUiKit.formatRupiah(sale.totalAmount), style = MaterialTheme.typography.titleMedium, color = if (isVoid) PosColors.Crimson else PosColors.TextPrimary, fontWeight = FontWeight.Bold)
                                    Surface(
                                        color = if (isVoid) PosColors.CrimsonSoft else PosColors.JadeSoft,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            if (isVoid) "VOID" else "SELESAI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isVoid) Color(0xFF991B1B) else Color(0xFF065F46),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (sale.items.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    sale.items.joinToString(", ") { "${it.productName} x${PosUiKit.formatQty(it.quantity)}" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PosColors.TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { actions.onReprintSaleReceipt(sale) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(38.dp)) {
                                    Text("Cetak Struk", fontSize = 12.sp)
                                }
                                if (!isVoid) {
                                    OutlinedButton(
                                        onClick = { actions.onVoidSale(sale) },
                                        border = BorderStroke(1.dp, PosColors.Crimson),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.Crimson),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(38.dp)
                                    ) { Text("Void", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
                item(key = "history-footer") {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        when {
                            state.historyFailed -> Button(onClick = actions::onLoadHistoryPage) {
                                Text("Gagal memuat transaksi berikutnya. Coba lagi")
                            }
                            state.historyCursor.isNotEmpty() -> {
                                LaunchedEffect(state.historyCursor) { actions.onLoadHistoryPage() }
                                Text("Memuat transaksi berikutnya…")
                            }
                            !state.historyLoading -> Text("Semua ${state.historySales.size} transaksi ditampilkan", color = PosColors.TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShiftComposeTab(state: PosUiStateHolder, actions: PosUiActions) {
    val session = state.catalog?.activeSession
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Canvas)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Shift Kasir & Laci Kas", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                OutlinedButton(onClick = actions::onRefreshShift, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Segarkan")
                }
            }
        }

        if (session == null) {
            item {
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Belum Ada Shift Aktif", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("Buka shift kasir untuk mulai menerima transaksi dan mencatat kas laci.", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = actions::onOpenShiftDialog,
                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Brand, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) { Text("Buka Shift Kasir Sekarang", fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = actions::onPrintLastShift, shape = RoundedCornerShape(12.dp)) {
                            Text("Cetak Laporan Shift Terakhir", fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(session.sessionNumber, style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                                Text("Dibuka: ${session.openedAt ?: "-"}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                            }
                            Surface(color = PosColors.JadeSoft, shape = RoundedCornerShape(999.dp)) {
                                Text("SHIFT AKTIF", style = MaterialTheme.typography.labelSmall, color = Color(0xFF065F46), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiMiniCard("Kas Awal", PosUiKit.formatRupiah(session.openingBalance), PosColors.TextPrimary, Modifier.weight(1f))
                            KpiMiniCard("Tunai", PosUiKit.formatRupiah(session.totalCash), PosColors.JadeGreen, Modifier.weight(1f))
                            KpiMiniCard("Non-Tunai", PosUiKit.formatRupiah(session.totalNonCash), PosColors.Brand, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiMiniCard("Kas Masuk", PosUiKit.formatRupiah(session.totalCashIn), PosColors.JadeGreen, Modifier.weight(1f))
                            KpiMiniCard("Keluar Kios", PosUiKit.formatRupiah(session.totalCashExpense), PosColors.Crimson, Modifier.weight(1f))
                            KpiMiniCard("Expected", PosUiKit.formatRupiah(session.expectedBalance), PosColors.Navy, Modifier.weight(1f))
                        }
                        if (state.catalog?.drawerEnabled == true) {
                            val estDeposit = (session.expectedBalance - session.openingBalance).coerceAtLeast(0.0)
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = PosColors.JadeSoft,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, PosColors.JadeGreen),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "ESTIMASI SETORAN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF065F46),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        PosUiKit.formatRupiah(estDeposit),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF064E3B)
                                    )
                                    Text(
                                        "Saldo seharusnya − modal awal disisakan (${PosUiKit.formatRupiah(session.openingBalance)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF047857)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { actions.onPrintInterimShift(session.id) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Cetak Sementara", fontSize = 12.sp) }
                            Button(
                                onClick = actions::onCloseShiftDialog,
                                colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Tutup Shift Kasir", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            state.shiftSummary?.takeIf { it.session.id == session.id }?.let { summary ->
                item { ShiftSalesCard(summary) }
            }

            item {
                // Di layar sempit teks boleh dua baris; kedua tombol tetap sama tinggi.
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = actions::onAddCashExpense,
                        colors = ButtonDefaults.buttonColors(containerColor = PosColors.Navy, contentColor = PosColors.OnNavy),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).fillMaxHeight()
                    ) { Text("+ Catat Pengeluaran Kios", fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
                    OutlinedButton(
                        onClick = actions::onAddCashIn,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).fillMaxHeight()
                    ) { Text("+ Kas Masuk Laci", fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }

            if (state.catalog?.packagingItems.orEmpty().isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { actions.onSwitchTab(PACKAGING_TAB) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text("Adjustment Packaging (Masuk / Keluar)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            items(state.drawerExpenses, key = { it.id }) { exp ->
                val isVoid = exp.status != "posted" && exp.status != "active"
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(exp.description.ifBlank { exp.coaName ?: "Mutasi Kas" }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp), color = PosColors.TextPrimary)
                            Text("${exp.direction.uppercase(Locale.US)} • ${exp.recipientName.ifBlank { "-" }} • ${exp.createdAt ?: "-"}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                        }
                        Text(
                            PosUiKit.formatRupiah(exp.amount),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (exp.direction == "in") PosColors.JadeGreen else PosColors.Crimson
                        )
                        if (!isVoid) {
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { actions.onVoidDrawerExpense(exp) },
                                border = BorderStroke(1.dp, PosColors.Crimson),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.Crimson),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("Void", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }
}

/** Penjualan shift berjalan, supaya kasir tidak perlu membuka Tutup Shift untuk melihatnya. */
@Composable
private fun ShiftSalesCard(summary: CloseShiftContextData) {
    Surface(
        color = PosColors.PureWhite,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, PosColors.Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Grand Total Penjualan", style = MaterialTheme.typography.titleMedium, color = PosColors.TextPrimary)
                    Text(
                        "${summary.transactionsCount} transaksi di shift ini",
                        style = MaterialTheme.typography.labelSmall,
                        color = PosColors.TextMuted
                    )
                }
                Text(
                    PosUiKit.formatRupiah(summary.session.totalSales),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PosColors.Brand
                )
            }

            if (summary.transactionsCount > 0) {
                Spacer(Modifier.height(12.dp))
                ShiftSalesTable(summary.salesTypeStats)
            }
        }
    }
}

/** Jenis penjualan sebaris dengan metode bayarnya; di layar sempit metodenya turun ke bawah. */
@Composable
private fun ShiftSalesTable(types: List<ShiftSalesTypeStat>) {
    BoxWithConstraints {
        val sideBySide = maxWidth >= 600.dp
        Column {
            if (sideBySide) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    SalesHeading("Jenis Penjualan", Modifier.weight(1f))
                    Spacer(Modifier.width(33.dp))
                    SalesHeading("Metode Pembayaran", Modifier.weight(1f))
                }
            }
            types.forEach { type ->
                HorizontalDivider(color = PosColors.Line)
                if (sideBySide) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            SalesLine(type.name, type.count, type.total, bold = true)
                        }
                        Spacer(Modifier.width(16.dp))
                        VerticalDivider(color = PosColors.Line)
                        Spacer(Modifier.width(16.dp))
                        PaymentLines(type.payments, Modifier.weight(1f).padding(vertical = 8.dp))
                    }
                } else {
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SalesLine(type.name, type.count, type.total, bold = true)
                        PaymentLines(type.payments, Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SalesHeading(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
private fun PaymentLines(payments: List<CloseShiftPaymentStat>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        payments.forEach { SalesLine(it.name, it.count, it.total, bold = false) }
    }
}

@Composable
private fun SalesLine(label: String, count: Int, amount: Double, bold: Boolean) {
    val color = if (bold) PosColors.TextPrimary else PosColors.TextMuted
    val weight = if (bold) FontWeight.Bold else FontWeight.Medium
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label ($count trx)", fontSize = 13.sp, fontWeight = weight, color = color, modifier = Modifier.weight(1f))
        Text(PosUiKit.formatRupiah(amount), fontSize = 13.sp, fontWeight = weight, color = color)
    }
}

@Composable
fun AttendanceComposeTab(state: PosUiStateHolder, actions: PosUiActions) {
    val q = state.attendanceSearchQuery.trim().lowercase(Locale.US)
    val filtered = state.attendanceEmployees.filter {
        q.isEmpty() || it.name.lowercase(Locale.US).contains(q) || it.roleName.lowercase(Locale.US).contains(q)
    }
    val shown = (filtered + state.crossOutletEmployees).distinctBy { it.id }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Canvas)
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.attendanceSearchQuery,
                onValueChange = actions::onAttendanceSearch,
                placeholder = { Text("Cari nama karyawan...", color = PosColors.TextSubtle, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PosColors.PureWhite,
                    unfocusedContainerColor = PosColors.SurfaceSoft
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = actions::onRefreshAttendance, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(50.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (state.crossOutletFailed) {
            OutlinedButton(
                onClick = actions::onSearchOtherOutlets,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) { Text("Outlet lain gagal dicari. Ketuk untuk coba lagi", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.height(12.dp))
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        state.crossOutletFailed -> "Tidak ada yang cocok di outlet ini."
                        state.crossOutletSearched ->
                            "Tidak ditemukan di semua outlet. Minta admin memastikan akunnya aktif dan sudah punya PIN absensi."
                        q.length >= 3 -> "Mencari di outlet lain..."
                        else -> "Tidak ada karyawan yang cocok. Ketik minimal 3 huruf untuk mencari di outlet lain."
                    },
                    color = PosColors.TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(shown, key = { it.id }) { emp ->
                    val active = emp.activeAttendance != null
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (active) PosColors.JadeGreen else PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(emp.name, style = MaterialTheme.typography.titleMedium, color = PosColors.TextPrimary)
                                val sub = buildString {
                                    append(emp.roleName)
                                    if (emp.isCrossOutlet) append(" • Dari ${emp.outletName ?: "outlet lain"}")
                                    emp.activeAttendance?.let { append(" • Masuk ${it.clockIn ?: "-"}") }
                                    emp.completedAttendance?.let { append(" • Selesai (${it.duration ?: "-"})") }
                                }
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                            }
                            if (active) {
                                Button(
                                    onClick = { actions.onClockOut(emp) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(40.dp)
                                ) { Text("Clock Out", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            } else {
                                Button(
                                    onClick = { actions.onClockIn(emp) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PosColors.JadeGreen, contentColor = Color.White),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(40.dp)
                                ) { Text("Clock In", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        color = PosColors.SurfaceSoft,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PosColors.Line),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PackagingComposeTab(state: PosUiStateHolder, actions: PosUiActions) {
    val session = state.catalog?.activeSession
    val items = state.packagingAdjustmentItems.ifEmpty { state.catalog?.packagingItems.orEmpty() }
    val reasons = state.packagingAdjustmentReasons.ifEmpty {
        listOf("Tambahan dari gudang", "Rusak", "Hilang", "Dipakai event", "Lainnya")
    }

    var adjType by rememberSaveable { mutableStateOf("in") }
    var selectedReason by rememberSaveable { mutableStateOf(reasons.first()) }
    var noteText by rememberSaveable { mutableStateOf("") }
    val qtyInputs = remember { mutableStateMapOf<Int, String>() }

    LaunchedEffect(state.packagingFormResetKey) {
        if (state.packagingFormResetKey > 0) {
            qtyInputs.clear()
            noteText = ""
            adjType = "in"
            selectedReason = reasons.first()
        }
    }

    if (selectedReason !in reasons && reasons.isNotEmpty()) {
        selectedReason = reasons.first()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Canvas)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Adjustment Packaging", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                    Text(
                        "Catat packaging masuk/keluar saat shift berjalan. Perlu approval backoffice.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PosColors.TextMuted
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = actions::onRefreshPackagingAdjustments,
                    enabled = !state.packagingAdjustmentsLoading,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Muat Ulang")
                }
            }
        }

        state.packagingAdjustmentsError?.takeIf { it.isNotBlank() }?.let { err ->
            item {
                Surface(
                    color = PosColors.CrimsonSoft,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PosColors.Crimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (session == null) {
            item {
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Tidak Ada Shift Aktif", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Buka shift terlebih dahulu untuk membuat adjustment packaging.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PosColors.TextMuted
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { actions.onSwitchTab(3) },
                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Brand, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(44.dp)
                        ) { Text("Ke Shift & Kas", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Form Adjustment (${session.sessionNumber})", style = MaterialTheme.typography.titleMedium, color = PosColors.TextPrimary)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("TIPE", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val isIn = adjType == "in"
                                Surface(
                                    color = if (isIn) PosColors.JadeSoft else PosColors.SurfaceSoft,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isIn) PosColors.JadeGreen else PosColors.Line),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clickable { adjType = "in" }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "Masuk",
                                            fontWeight = FontWeight.Bold,
                                            color = if (isIn) Color(0xFF065F46) else PosColors.TextMuted
                                        )
                                    }
                                }
                                val isOut = adjType == "out"
                                Surface(
                                    color = if (isOut) PosColors.CrimsonSoft else PosColors.SurfaceSoft,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isOut) PosColors.Crimson else PosColors.Line),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clickable { adjType = "out" }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "Keluar",
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOut) Color(0xFF991B1B) else PosColors.TextMuted
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ITEM & JUMLAH (isi yang perlu saja)", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                            if (items.isEmpty()) {
                                Text("Belum ada master item packaging aktif.", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(item.name, style = MaterialTheme.typography.bodyMedium, color = PosColors.TextPrimary, fontWeight = FontWeight.Medium)
                                                Text(item.unit, style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                                            }
                                            OutlinedTextField(
                                                value = qtyInputs[item.id] ?: "",
                                                onValueChange = { raw ->
                                                    val filtered = raw.filter { it.isDigit() || it == '.' }
                                                    qtyInputs[item.id] = filtered
                                                },
                                                placeholder = { Text("0", color = PosColors.TextSubtle) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = PosColors.PureWhite,
                                                    unfocusedContainerColor = PosColors.SurfaceSoft
                                                ),
                                                modifier = Modifier.width(110.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ALASAN", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(reasons) { reason ->
                                    val selected = selectedReason == reason
                                    Surface(
                                        color = if (selected) PosColors.Navy else PosColors.SurfaceSoft,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, if (selected) PosColors.Navy else PosColors.Line),
                                        modifier = Modifier.clickable { selectedReason = reason }
                                    ) {
                                        Text(
                                            reason,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) PosColors.OnNavy else PosColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Catatan (Opsional)") },
                            placeholder = { Text("Keterangan tambahan...", color = PosColors.TextSubtle) },
                            maxLines = 3,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = PosColors.PureWhite,
                                unfocusedContainerColor = PosColors.SurfaceSoft
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                val parsed = qtyInputs.mapNotNull { (id, txt) ->
                                    val v = txt.trim().toDoubleOrNull()
                                    if (v != null && v > 0.0) id to v else null
                                }.toMap()
                                actions.onSubmitPackagingAdjustment(adjType, selectedReason, noteText.trim(), parsed)
                            },
                            enabled = items.isNotEmpty() && !state.packagingAdjustmentsLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Navy, contentColor = PosColors.OnNavy),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Kirim untuk Approval", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Text(
                    "Riwayat Shift Ini (${state.packagingAdjustments.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = PosColors.TextPrimary
                )
            }

            if (state.packagingAdjustments.isEmpty()) {
                item {
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                            Text("Belum ada adjustment pada shift ini.", color = PosColors.TextMuted)
                        }
                    }
                }
            } else {
                items(state.packagingAdjustments, key = { it.id }) { adj ->
                    val isIn = adj.type == "in"
                    val (statusBg, statusFg, statusLabel) = when (adj.status.lowercase(Locale.US)) {
                        "approved" -> Triple(PosColors.JadeSoft, Color(0xFF065F46), "Approved")
                        "rejected" -> Triple(PosColors.CrimsonSoft, Color(0xFF991B1B), "Rejected")
                        else -> Triple(PosColors.AmberSoft, Color(0xFF92400E), "Pending")
                    }
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(adj.packagingItemName, style = MaterialTheme.typography.titleMedium, color = PosColors.TextPrimary)
                                    Text(
                                        "${adj.createdAt ?: "-"} • ${adj.reason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PosColors.TextMuted
                                    )
                                }
                                Surface(color = statusBg, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isIn) PosColors.JadeSoft else PosColors.CrimsonSoft,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        if (isIn) "Masuk" else "Keluar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isIn) Color(0xFF065F46) else Color(0xFF991B1B),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    "${PosUiKit.formatQty(adj.qty)} ${adj.unit}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PosColors.TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            adj.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Text("Catatan: $note", style = MaterialTheme.typography.bodySmall, color = PosColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}
