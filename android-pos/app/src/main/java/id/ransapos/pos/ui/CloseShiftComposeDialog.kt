package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.ransapos.pos.CloseShiftContextData
import id.ransapos.pos.PosUiKit
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseShiftComposeDialog(
    data: CloseShiftContextData,
    actions: PosUiActions
) {
    val session = data.session
    val hasBlockers = data.pendingClockOuts.isNotEmpty()

    var actualDigits by remember(session.id, session.expectedBalance) {
        mutableStateOf(session.expectedBalance.roundToLong().coerceAtLeast(0L).toString())
    }
    var retainedDigits by remember(session.id, session.openingBalance) {
        mutableStateOf(session.openingBalance.roundToLong().coerceAtLeast(0L).toString())
    }
    var notesText by remember(session.id) { mutableStateOf("") }
    var showCashInDetails by remember { mutableStateOf(false) }
    var showExpenseDetails by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showFinalConfirm by remember { mutableStateOf(false) }

    val pkgInputs = remember(session.id, data.packagingRows) {
        mutableStateMapOf<Int, String>().apply {
            for (row in data.packagingRows) {
                put(row.itemId, PosUiKit.formatQty(row.defaultPhysical))
            }
        }
    }

    val actualAmount = actualDigits.toDoubleOrNull() ?: 0.0
    val retainedAmount = retainedDigits.toDoubleOrNull() ?: 0.0
    val difference = actualAmount - session.expectedBalance
    val retainedExceedsActual = data.drawerEnabled && actualDigits.isNotEmpty() && retainedAmount > actualAmount
    val depositAmount = if (data.drawerEnabled && actualDigits.isNotEmpty() && !retainedExceedsActual) {
        (actualAmount - retainedAmount).coerceAtLeast(0.0)
    } else {
        0.0
    }
    val canSubmitClose = !hasBlockers && actualDigits.isNotEmpty() && !retainedExceedsActual

    val attemptCloseShift: () -> Unit = {
        if (actualDigits.isEmpty()) {
            validationError = "Hitung Fisik wajib diisi."
        } else if (retainedExceedsActual) {
            validationError = "Modal disisakan melebihi uang fisik (${PosUiKit.formatRupiah(actualAmount)})."
        } else if (data.differenceTolerance > 0.0 && abs(difference) > data.differenceTolerance && notesText.trim().isEmpty()) {
            validationError = "Selisih ${PosUiKit.formatRupiah(abs(difference))} melebihi batas toleransi ${PosUiKit.formatRupiah(data.differenceTolerance)}. Isi catatan penjelasan terlebih dahulu."
        } else {
            showFinalConfirm = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(enabled = true, onClick = {})
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = PosColors.Canvas,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = PosColors.Navy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Tutup Shift Kasir",
                                style = MaterialTheme.typography.titleMedium,
                                color = PosColors.OnNavy,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${session.sessionNumber} • Kasir: ${session.userName ?: "-"} • Buka: ${session.openedAt ?: "-"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PosColors.OnNavy.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { actions.onPrintInterimShift(session.id) },
                            border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(36.dp)
                        ) { Text("Cetak Sementara", fontSize = 11.sp, color = PosColors.OnNavy) }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = attemptCloseShift,
                            enabled = canSubmitClose,
                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("TUTUP SHIFT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = actions::onDismissCloseShiftModal) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = PosColors.OnNavy)
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Blockers
                    if (data.pendingClockOuts.isNotEmpty()) {
                        Surface(
                            color = PosColors.AmberSoft,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PosColors.Amber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Shift belum bisa ditutup: masih ada karyawan belum check-out absensi.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFF92400E),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    data.pendingClockOuts.joinToString(", ") { it.userName },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF78350F)
                                )
                                OutlinedButton(
                                    onClick = {
                                        actions.onDismissCloseShiftModal()
                                        actions.onSwitchTab(4)
                                    },
                                    border = BorderStroke(1.dp, PosColors.Amber),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Buka Absensi", fontSize = 12.sp, color = Color(0xFF92400E))
                                }
                            }
                        }
                    }

                    // Rincian Metode Pembayaran
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Rincian Metode Pembayaran",
                                style = MaterialTheme.typography.titleMedium,
                                color = PosColors.TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            if (data.paymentStats.isEmpty()) {
                                Text(
                                    "Belum ada transaksi pada shift ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PosColors.TextMuted
                                )
                            } else {
                                data.paymentStats.forEach { stat ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${stat.name} (${stat.count} trx)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PosColors.TextPrimary
                                        )
                                        Text(
                                            PosUiKit.formatRupiah(stat.total),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PosColors.TextPrimary
                                        )
                                    }
                                }
                                HorizontalDivider(color = PosColors.Line)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Grand Total (${data.transactionsCount} trx)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PosColors.TextPrimary
                                    )
                                    Text(
                                        PosUiKit.formatRupiah(session.totalSales),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PosColors.Brand
                                    )
                                }
                            }
                        }
                    }

                    // Rekonsiliasi Kas
                    Surface(
                        color = PosColors.PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PosColors.Line),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Rekonsiliasi Kas",
                                style = MaterialTheme.typography.titleMedium,
                                color = PosColors.TextPrimary,
                                fontWeight = FontWeight.Bold
                            )

                            CloseShiftFlowRow("Modal awal", PosUiKit.formatRupiah(session.openingBalance), PosColors.TextPrimary)
                            CloseShiftFlowRow("Penerimaan tunai", "+ ${PosUiKit.formatRupiah(session.totalCash)}", PosColors.JadeGreen)

                            if (data.drawerEnabled && session.totalCashIn > 0.0) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Kas masuk / modal tambahan", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                                        if (data.drawerCashIns.isNotEmpty()) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (showCashInDetails) "tutup" else "rincian",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PosColors.Brand,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clickable { showCashInDetails = !showCashInDetails }
                                            )
                                        }
                                    }
                                    Text("+ ${PosUiKit.formatRupiah(session.totalCashIn)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PosColors.JadeGreen)
                                }
                                if (showCashInDetails && data.drawerCashIns.isNotEmpty()) {
                                    Surface(color = PosColors.SurfaceSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            data.drawerCashIns.forEach { ci ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(ci.description, style = MaterialTheme.typography.bodySmall, color = PosColors.TextPrimary)
                                                        Text("${ci.recipientName} • ${ci.sourceLabel}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextSubtle)
                                                    }
                                                    Text(PosUiKit.formatRupiah(ci.amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = PosColors.JadeGreen)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (data.drawerEnabled) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Pengeluaran tunai", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                                        if (data.drawerExpenses.isNotEmpty()) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (showExpenseDetails) "tutup" else "rincian",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PosColors.Brand,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clickable { showExpenseDetails = !showExpenseDetails }
                                            )
                                        }
                                    }
                                    Text("− ${PosUiKit.formatRupiah(session.totalCashExpense)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PosColors.Crimson)
                                }
                                if (showExpenseDetails && data.drawerExpenses.isNotEmpty()) {
                                    Surface(color = PosColors.SurfaceSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            data.drawerExpenses.forEach { exp ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(exp.description, style = MaterialTheme.typography.bodySmall, color = PosColors.TextPrimary)
                                                        Text("${exp.recipientName}${if (exp.sourceLabel.isNotBlank()) " • ${exp.sourceLabel}" else ""}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextSubtle)
                                                    }
                                                    Text(PosUiKit.formatRupiah(exp.amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = PosColors.Crimson)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Saldo Laci Seharusnya
                            Surface(
                                color = PosColors.Navy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Saldo Laci Seharusnya", style = MaterialTheme.typography.labelSmall, color = PosColors.OnNavy.copy(alpha = 0.8f))
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        PosUiKit.formatRupiah(session.expectedBalance),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PosColors.OnNavy
                                    )
                                }
                            }

                            // Hitung Fisik
                            OutlinedTextField(
                                value = actualDigits,
                                onValueChange = { raw ->
                                    actualDigits = raw.filter { it.isDigit() }
                                    validationError = null
                                },
                                label = { Text("Hitung Fisik *") },
                                prefix = { Text("Rp ", fontWeight = FontWeight.Bold) },
                                placeholder = { Text("Hitung dulu uang di laci", color = PosColors.TextSubtle) },
                                singleLine = true,
                                visualTransformation = RupiahVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = PosColors.PureWhite,
                                    unfocusedContainerColor = PosColors.SurfaceSoft
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Hitung manual uang tunai di laci dan masukkan nominalnya di sini.",
                                style = MaterialTheme.typography.labelSmall,
                                color = PosColors.TextMuted
                            )

                            // Difference preview
                            if (actualDigits.isNotEmpty()) {
                                val (diffBg, diffBorder, diffColor, diffPrefix, diffDesc) = when {
                                    difference > 0.0 -> Tuple5(
                                        PosColors.JadeSoft,
                                        PosColors.JadeGreen,
                                        Color(0xFF065F46),
                                        "+ ${PosUiKit.formatRupiah(abs(difference))}",
                                        "Uang fisik LEBIH dari saldo seharusnya."
                                    )
                                    difference < 0.0 -> Tuple5(
                                        PosColors.CrimsonSoft,
                                        PosColors.Crimson,
                                        Color(0xFF991B1B),
                                        "− ${PosUiKit.formatRupiah(abs(difference))}",
                                        "Uang fisik KURANG dari saldo seharusnya."
                                    )
                                    else -> Tuple5(
                                        PosColors.SurfaceSoft,
                                        PosColors.Line,
                                        PosColors.TextPrimary,
                                        PosUiKit.formatRupiah(0.0),
                                        "Kas cocok dengan saldo seharusnya."
                                    )
                                }
                                Surface(
                                    color = diffBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, diffBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Selisih", style = MaterialTheme.typography.bodyMedium, color = diffColor, fontWeight = FontWeight.SemiBold)
                                            Text(diffPrefix, style = MaterialTheme.typography.titleMedium, color = diffColor, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(diffDesc, style = MaterialTheme.typography.labelSmall, color = diffColor.copy(alpha = 0.85f))
                                    }
                                }
                            }

                            // Modal Disisakan & Prominent SETORAN Card
                            if (data.drawerEnabled) {
                                OutlinedTextField(
                                    value = retainedDigits,
                                    onValueChange = { raw ->
                                        retainedDigits = raw.filter { it.isDigit() }
                                        validationError = null
                                    },
                                    label = { Text("Modal Disisakan untuk Shift Berikutnya") },
                                    prefix = { Text("Rp ", fontWeight = FontWeight.Bold) },
                                    singleLine = true,
                                    visualTransformation = RupiahVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = PosColors.PureWhite,
                                        unfocusedContainerColor = PosColors.SurfaceSoft
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    "Uang yang ditinggal di laci. Menjadi modal awal shift berikutnya. Default mengikuti modal awal hari ini — ubah kalau perlu.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PosColors.TextMuted
                                )
                                if (retainedExceedsActual) {
                                    Text(
                                        "Modal disisakan melebihi uang fisik (${PosUiKit.formatRupiah(actualAmount)}).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PosColors.Crimson,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Surface(
                                    color = PosColors.JadeSoft,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, PosColors.JadeGreen),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 16.dp, horizontal = 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "SETORAN",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF065F46),
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            PosUiKit.formatRupiah(depositAmount),
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF064E3B)
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            "Hitung fisik − modal disisakan",
                                            fontSize = 11.sp,
                                            color = Color(0xFF047857)
                                        )
                                    }
                                }
                            }

                            // Catatan
                            OutlinedTextField(
                                value = notesText,
                                onValueChange = {
                                    notesText = it
                                    validationError = null
                                },
                                label = { Text("Catatan (Opsional)") },
                                placeholder = { Text("Catatan jika ada selisih atau kejadian khusus...", color = PosColors.TextSubtle) },
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = PosColors.PureWhite,
                                    unfocusedContainerColor = PosColors.SurfaceSoft
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            validationError?.let { err ->
                                Surface(
                                    color = PosColors.CrimsonSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, PosColors.Crimson),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFF991B1B), modifier = Modifier.padding(12.dp))
                                }
                            }

                            // Inline Actions inside Rekonsiliasi Kas (matching Web POS close.blade.php)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = actions::onDismissCloseShiftModal,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Text("Batal", fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = attemptCloseShift,
                                    enabled = canSubmitClose,
                                    colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(2f).height(46.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("TUTUP SHIFT", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Closing Packaging
                    if (data.packagingRows.isNotEmpty()) {
                        Surface(
                            color = PosColors.PureWhite,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PosColors.Line),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Closing Packaging",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PosColors.TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (data.hasPendingPackaging) {
                                        Surface(
                                            color = PosColors.AmberSoft,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, PosColors.Amber)
                                        ) {
                                            Text(
                                                "⚠ Closing With Pending Adjustment",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF92400E),
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                if (data.dimsumPiecesSold > 0) {
                                    Surface(
                                        color = PosColors.BrandSoft,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, PosColors.Gold),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Total Pcs Dimsum Laku", style = MaterialTheme.typography.bodySmall, color = PosColors.Navy, fontWeight = FontWeight.Medium)
                                            Text("${data.dimsumPiecesSold} pcs", style = MaterialTheme.typography.titleMedium, color = PosColors.Navy, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                data.packagingRows.forEach { row ->
                                    val physicalStr = pkgInputs[row.itemId] ?: PosUiKit.formatQty(row.defaultPhysical)
                                    val physicalVal = physicalStr.toDoubleOrNull() ?: 0.0
                                    val actualUsed = row.available - physicalVal
                                    val pkgDiff = actualUsed - row.estimated
                                    val pendingNet = row.pendingIn - row.pendingOut

                                    Surface(
                                        color = PosColors.SurfaceSoft,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, PosColors.Line),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("${row.itemName} (${row.unit})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PosColors.TextPrimary)
                                                    val statsLine = buildString {
                                                        append("Awal: ${PosUiKit.formatQty(row.openingQty)}")
                                                        append(" • Masuk: +${PosUiKit.formatQty(row.approvedIn)}")
                                                        append(" • Keluar: -${PosUiKit.formatQty(row.approvedOut)}")
                                                        if (pendingNet != 0.0) {
                                                            val sign = if (pendingNet > 0) "+" else ""
                                                            append(" • Pending: $sign${PosUiKit.formatQty(pendingNet)}")
                                                        }
                                                    }
                                                    Text(statsLine, style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                                                }
                                                OutlinedTextField(
                                                    value = physicalStr,
                                                    onValueChange = { raw ->
                                                        pkgInputs[row.itemId] = raw.filter { it.isDigit() || it == '.' }
                                                    },
                                                    label = { Text("Sisa Fisik", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedContainerColor = PosColors.PureWhite,
                                                        unfocusedContainerColor = PosColors.PureWhite
                                                    ),
                                                    modifier = Modifier.width(105.dp)
                                                )
                                            }
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Terpakai Aktual: ${PosUiKit.formatQty(actualUsed)}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextPrimary)
                                                Text("Est. Sales: ${PosUiKit.formatQty(row.estimated)}", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                                                val diffColor = when {
                                                    pkgDiff > 0.0 -> PosColors.Brand
                                                    pkgDiff < 0.0 -> Color(0xFF0369A1)
                                                    else -> PosColors.TextSubtle
                                                }
                                                val diffPrefix = if (pkgDiff > 0.0) "+" else ""
                                                Text(
                                                    "Selisih: $diffPrefix${PosUiKit.formatQty(pkgDiff)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = diffColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    "Terpakai Aktual = Awal + Masuk Approved − Keluar Approved − Sisa Fisik. Selisih = Terpakai Aktual − Estimasi Sales.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PosColors.TextSubtle
                                )

                                if (data.unmappedProducts.isNotEmpty()) {
                                    Surface(
                                        color = PosColors.AmberSoft,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, PosColors.Amber),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                "⚠ Produk Belum Mapping Packaging (${data.unmappedProducts.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFF92400E),
                                                fontWeight = FontWeight.Bold
                                            )
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                data.unmappedProducts.forEach { up ->
                                                    Surface(
                                                        color = PosColors.PureWhite,
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, PosColors.Line)
                                                    ) {
                                                        Text(
                                                            "${up.productName} ×${PosUiKit.formatQty(up.qtySold)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = PosColors.TextPrimary,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    validationError?.let { err ->
                        Surface(
                            color = PosColors.CrimsonSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PosColors.Crimson),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFF991B1B), modifier = Modifier.padding(12.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // Pinned Bottom Footer Actions
                Surface(color = PosColors.PureWhite, border = BorderStroke(1.dp, PosColors.Line)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = actions::onDismissCloseShiftModal,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Text("Batal", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = attemptCloseShift,
                            enabled = canSubmitClose,
                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(2f).height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("TUTUP SHIFT", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showFinalConfirm) {
        AlertDialog(
            onDismissRequest = { showFinalConfirm = false },
            title = { Text("PERINGATAN FINAL", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    buildString {
                        append("Apakah Anda yakin perhitungan kas sudah benar?\n")
                        if (data.drawerEnabled) {
                            append("\nSetoran: ${PosUiKit.formatRupiah(depositAmount)}")
                            append("\nModal Disisakan: ${PosUiKit.formatRupiah(retainedAmount)}\n")
                        }
                        append("\nSetelah ditutup, shift ini tidak dapat diubah lagi.")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinalConfirm = false
                        val physicalMap = data.packagingRows.associate { row ->
                            row.itemId to (pkgInputs[row.itemId]?.toDoubleOrNull() ?: 0.0)
                        }
                        actions.onSubmitCloseShift(
                            sessionId = session.id,
                            actualBalance = actualAmount,
                            retainedBalance = if (data.drawerEnabled) retainedAmount else 0.0,
                            notes = notesText.trim(),
                            packagingPhysical = physicalMap
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PosColors.Crimson, contentColor = Color.White)
                ) {
                    Text("Ya, Tutup Shift", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinalConfirm = false }) {
                    Text("Periksa Lagi")
                }
            }
        )
    }
}

@Composable
private fun CloseShiftFlowRow(label: String, value: String, valueColor: Color) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor, textAlign = TextAlign.End)
    }
}

private data class Tuple5<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
