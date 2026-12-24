package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.ransapos.pos.PosPaymentMethod
import id.ransapos.pos.PosUiKit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToLong

private data class SplitLineDraft(
    val method: PosPaymentMethod,
    val amount: Double,
    val tendered: Double,
    val ref: String
)

@Composable
fun CheckoutComposeDialog(
    state: PosUiStateHolder,
    actions: PosUiActions
) {
    val catData = state.catalog ?: return
    val methods = catData.paymentMethods
    if (methods.isEmpty()) return

    val grandTotal = state.cartCalc.grandTotal
    val isOnlineSalesType = catData.onlineSalesTypes.contains(state.selectedSalesType)
    val salesTypeLabel = catData.priceLevels.firstOrNull { it.key == state.selectedSalesType }?.label
        ?: state.selectedSalesType
    val lockedMethodId = if (isOnlineSalesType) catData.salesTypePaymentMap[state.selectedSalesType] else null
    val lockedMethod = lockedMethodId?.let { id -> methods.firstOrNull { it.id == id } }
    val isPaymentLocked = lockedMethod != null

    val availableMethods = when {
        lockedMethod != null -> listOf(lockedMethod)
        !isOnlineSalesType -> methods.filter { !it.isOnlineOnly }.ifEmpty { methods }
        else -> methods
    }

    val defaultMethodId = lockedMethod?.id
        ?: catData.salesTypePaymentMap[state.selectedSalesType]?.takeIf { mappedId ->
            availableMethods.any { it.id == mappedId }
        }
        ?: availableMethods.firstOrNull { it.isCash }?.id
        ?: availableMethods.first().id

    var isSplitModeState by remember(state.selectedSalesType, isPaymentLocked) { mutableStateOf(false) }
    val isSplitMode = if (isPaymentLocked) false else isSplitModeState
    var selectedMethodId by remember(defaultMethodId) { mutableStateOf(defaultMethodId) }
    var cashDigits by remember(grandTotal) { mutableStateOf(grandTotal.roundToLong().toString()) }
    var refNumber by remember { mutableStateOf("") }
    var printCustomer by remember(state.customerPrinterName) {
        mutableStateOf(!state.customerPrinterName.isNullOrBlank())
    }
    // Split payment state
    val splitLines = remember { mutableStateListOf<SplitLineDraft>() }
    var splitAmountDigits by remember { mutableStateOf("") }
    var splitRef by remember { mutableStateOf("") }

    val selectedMethod = lockedMethod
        ?: availableMethods.firstOrNull { it.id == selectedMethodId }
        ?: availableMethods.first()
    val tenderedAmount = if (grandTotal == 0.0) 0.0 else cashDigits.toDoubleOrNull() ?: 0.0
    val changeAmount = tenderedAmount - grandTotal
    val splitPaidTotal = splitLines.sumOf { it.amount }
    val splitRemaining = max(0.0, ((grandTotal - splitPaidTotal) * 100).roundToLong() / 100.0)
    val splitTendered = splitAmountDigits.toDoubleOrNull() ?: 0.0
    val splitApplied = if (selectedMethod.isCash) minOf(splitTendered, splitRemaining) else splitTendered
    val canAddSplitPayment = splitApplied > 0.0 && splitApplied <= splitRemaining
    val splitChange = splitLines.sumOf { it.tendered - it.amount }

    fun quickCashValues(total: Double): List<Long> {
        val exact = max(0L, total.roundToLong())
        val candidates = linkedSetOf(exact)
        val r10k = (ceil(exact / 10_000.0).toLong() * 10_000L)
        val r20k = (ceil(exact / 20_000.0).toLong() * 20_000L)
        val r50k = (ceil(exact / 50_000.0).toLong() * 50_000L)
        val r100k = (ceil(exact / 100_000.0).toLong() * 100_000L)
        if (r10k > exact) candidates.add(r10k)
        if (r20k > exact) candidates.add(r20k)
        if (r50k > exact) candidates.add(r50k)
        if (r100k > exact) candidates.add(r100k)
        return candidates.take(4)
    }

    Dialog(
        onDismissRequest = actions::onDismissCheckout,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val isWide = maxWidth >= 680.dp

            Surface(
                color = PosColors.SurfaceSoft,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, PosColors.Line),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth(if (isWide) 0.94f else 1f)
                    .align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    // HEADER
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Pembayaran Order",
                                style = MaterialTheme.typography.titleLarge,
                                color = PosColors.TextPrimary
                            )
                            val recipientLabel = state.customerName.ifBlank { state.selectedCustomer?.name ?: "Tamu" }
                            Text(
                                "$salesTypeLabel • $recipientLabel • ${state.cartItems.size} menu",
                                style = MaterialTheme.typography.labelSmall,
                                color = PosColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Total Badge
                        Surface(
                            color = PosColors.Navy,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                Text("TOTAL TAGIHAN", style = MaterialTheme.typography.labelSmall, color = PosColors.OnNavy.copy(alpha = 0.7f))
                                Text(
                                    PosUiKit.formatRupiah(grandTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PosColors.OnNavy,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        IconButton(onClick = actions::onDismissCheckout) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = PosColors.TextMuted)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (isPaymentLocked && lockedMethod != null) {
                        // Online Sales Type: Payment locked to mapped channel (Single mode only, matching PWA)
                        Surface(
                            color = PosColors.AmberSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PosColors.Amber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF92400E),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Metode bayar dikunci ke ${lockedMethod.name} untuk penjualan $salesTypeLabel.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }
                    } else {
                        // Single vs Split Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PosColors.Track)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CheckoutModeTab("Bayar Penuh (Single)", !isSplitMode, Modifier.weight(1f)) {
                                isSplitModeState = false
                            }
                            CheckoutModeTab("Split Payment (Patungan)", isSplitMode, Modifier.weight(1f)) {
                                isSplitModeState = true
                                if (splitAmountDigits.isEmpty()) {
                                    splitAmountDigits = splitRemaining.roundToLong().toString()
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Payment Methods Row (filtered by sales type / locked channel)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableMethods, key = { it.id }) { m ->
                            val active = m.id == selectedMethod.id
                            Surface(
                                color = if (active) PosColors.BrandSoft else PosColors.PureWhite,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) PosColors.Brand else PosColors.Line
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable(enabled = !isPaymentLocked) {
                                        selectedMethodId = m.id
                                        if (!isSplitMode && m.isCash && cashDigits.isBlank()) {
                                            cashDigits = grandTotal.roundToLong().toString()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isPaymentLocked) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = Color(0xFF003B5C),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        m.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) Color(0xFF003B5C) else PosColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // BODY: 2-Column on Tablet Landscape, Vertical Scroll on Phone
                    val bodyContent: @Composable () -> Unit = {
                        if (!isSplitMode) {
                            if (selectedMethod.isCash) {
                                Surface(
                                    color = PosColors.PureWhite,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PosColors.Line),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        OutlinedTextField(
                                            value = if (grandTotal == 0.0) "0" else cashDigits,
                                            onValueChange = { cashDigits = it.filter(Char::isDigit).take(12) },
                                            enabled = grandTotal > 0.0,
                                            label = { Text("Uang Diterima") },
                                            prefix = { Text("Rp ", color = PosColors.TextMuted) },
                                            visualTransformation = remember { RupiahVisualTransformation() },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            for (amt in quickCashValues(grandTotal)) {
                                                val isChosen = tenderedAmount.roundToLong() == amt
                                                Surface(
                                                    color = if (isChosen) PosColors.Brand else PosColors.Track,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(40.dp)
                                                        .clickable { cashDigits = amt.toString() }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                                        Text(
                                                            if (amt == grandTotal.roundToLong()) "Pas" else PosUiKit.formatRupiah(amt.toDouble()).replace("Rp ", ""),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isChosen) Color.White else PosColors.TextPrimary,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                val enough = changeAmount >= -0.01
                                Surface(
                                    color = if (enough) PosColors.JadeSoft else PosColors.CrimsonSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            if (enough) "Kembalian" else "Kurang Bayar",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (enough) Color(0xFF065F46) else Color(0xFF991B1B)
                                        )
                                        Text(
                                            PosUiKit.formatRupiah(if (enough) max(0.0, changeAmount) else -changeAmount),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (enough) PosColors.JadeGreen else PosColors.Crimson
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    color = PosColors.PureWhite,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PosColors.Line),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            "Pembayaran Non-Tunai (${selectedMethod.name})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PosColors.TextPrimary
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = refNumber,
                                            onValueChange = { refNumber = it },
                                            label = { Text("No. Referensi / Approval (Opsional)") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        } else {
                            // Split Payment Editor
                            Surface(
                                color = PosColors.PureWhite,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, PosColors.Line),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Sisa Tagihan", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                                        Text(
                                            PosUiKit.formatRupiah(splitRemaining),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (splitRemaining <= 0.01) PosColors.JadeGreen else PosColors.Brand
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = splitAmountDigits,
                                            onValueChange = {
                                                val digits = it.filter { ch -> ch.isDigit() }.take(12)
                                                splitAmountDigits = if (digits.isEmpty()) "" else digits.trimStart('0').ifEmpty { "0" }
                                            },
                                            label = { Text(if (selectedMethod.isCash) "Uang Diterima" else "Nominal (${selectedMethod.name})") },
                                            prefix = { Text("Rp ", color = PosColors.TextMuted) },
                                            visualTransformation = remember { RupiahVisualTransformation() },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            enabled = canAddSplitPayment,
                                            onClick = {
                                                splitLines.add(SplitLineDraft(
                                                    selectedMethod, splitApplied, splitTendered,
                                                    if (selectedMethod.isCash) "" else splitRef.trim()
                                                ))
                                                val newRem = max(0.0, splitRemaining - splitApplied)
                                                splitAmountDigits = if (newRem > 0) newRem.roundToLong().toString() else ""
                                                splitRef = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Brand),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.height(50.dp)
                                        ) { Text("+ Tambah", fontWeight = FontWeight.Bold) }
                                    }
                                    if (selectedMethod.isCash && canAddSplitPayment && splitTendered > splitApplied) {
                                        Text(
                                            "Kembalian untuk pembayaran ini: ${PosUiKit.formatRupiah(splitTendered - splitApplied)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PosColors.JadeGreen
                                        )
                                    } else if (!selectedMethod.isCash && splitTendered > splitRemaining) {
                                        Text("Nominal melebihi sisa tagihan.", color = PosColors.Crimson)
                                    }
                                    if (!selectedMethod.isCash) {
                                        Spacer(Modifier.height(6.dp))
                                        OutlinedTextField(
                                            value = splitRef,
                                            onValueChange = { splitRef = it },
                                            label = { Text("Referensi (Opsional)") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (splitLines.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        splitLines.forEachIndexed { i, line ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "${line.method.name}: ${PosUiKit.formatRupiah(line.amount)}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    "Hapus",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PosColors.Crimson,
                                                    modifier = Modifier.clickable {
                                                        splitLines.removeAt(i)
                                                        val newRem = max(0.0, grandTotal - splitLines.sumOf { it.amount })
                                                        splitAmountDigits = if (newRem > 0) newRem.roundToLong().toString() else ""
                                                    }
                                                )
                                            }
                                        }
                                        if (splitChange > 0.0) {
                                            Text(
                                                "Total kembalian tunai: ${PosUiKit.formatRupiah(splitChange)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = PosColors.JadeGreen
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        // Cetak struk
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { printCustomer = !printCustomer }) {
                                Checkbox(
                                    checked = printCustomer,
                                    onCheckedChange = { printCustomer = it },
                                    colors = CheckboxDefaults.colors(checkedColor = PosColors.Brand)
                                )
                                Text("Cetak Struk", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    val numpadActive = (selectedMethod.isCash || isSplitMode) && grandTotal > 0.0
                    val applyDigit: (String) -> Unit = { d ->
                        if (isSplitMode) {
                            splitAmountDigits = PosUiKit.appendPosDigits(splitAmountDigits, d)
                        } else {
                            cashDigits = PosUiKit.appendPosDigits(cashDigits, d)
                        }
                    }
                    val applyBackspace: () -> Unit = {
                        if (isSplitMode) splitAmountDigits = splitAmountDigits.dropLast(1)
                        else cashDigits = cashDigits.dropLast(1)
                    }
                    val applyClear: () -> Unit = {
                        if (isSplitMode) splitAmountDigits = "" else cashDigits = ""
                    }
                    val applyExact: () -> Unit = {
                        if (isSplitMode) splitAmountDigits = splitRemaining.roundToLong().toString()
                        else cashDigits = grandTotal.roundToLong().toString()
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 390.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.56f)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                bodyContent()
                            }
                            if (numpadActive) {
                                VirtualPosNumpad(
                                    onDigit = applyDigit,
                                    onBackspace = applyBackspace,
                                    onReset = applyClear,
                                    onExact = applyExact,
                                    modifier = Modifier.weight(0.44f)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            bodyContent()
                            if (numpadActive) {
                                Spacer(Modifier.height(8.dp))
                                VirtualPosNumpad(
                                    onDigit = applyDigit,
                                    onBackspace = applyBackspace,
                                    onReset = applyClear,
                                    onExact = applyExact,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = PosColors.Line, modifier = Modifier.padding(vertical = 12.dp))

                    // FOOTER ACTIONS
                    val canSubmit = if (isSplitMode) {
                        splitLines.isNotEmpty() && abs(splitPaidTotal - grandTotal) < 0.01
                    } else {
                        !selectedMethod.isCash || tenderedAmount >= grandTotal
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = actions::onDismissCheckout,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(50.dp)
                        ) { Text("Batal") }

                        Button(
                            enabled = canSubmit,
                            onClick = {
                                val lines = if (isSplitMode) {
                                    splitLines.map { it.method.id to Triple(it.amount, it.tendered, it.ref) }
                                } else {
                                    val tendered = if (selectedMethod.isCash) tenderedAmount else grandTotal
                                    listOf(selectedMethod.id to Triple(grandTotal, tendered, refNumber.trim()))
                                }
                                actions.onSubmitCheckout(lines, printCustomer)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PosColors.Brand,
                                contentColor = Color.White,
                                disabledContainerColor = PosColors.Line
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text(
                                if (printCustomer) "Selesaikan & Cetak Struk" else "Selesaikan Transaksi",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckoutModeTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        color = if (selected) PosColors.PureWhite else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier.height(38.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = if (selected) PosColors.Brand else PosColors.TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VirtualPosNumpad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onReset: () -> Unit,
    onExact: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("000", "0", "⌫")
    )
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in rows) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (key in row) {
                    val isBack = key == "⌫"
                    Surface(
                        color = if (isBack) PosColors.CrimsonSoft else PosColors.PureWhite,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PosColors.Line),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { if (isBack) onBackspace() else onDigit(key) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                key,
                                fontSize = if (key == "000") 15.sp else 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isBack) PosColors.Crimson else PosColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = PosColors.Track,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(42.dp).clickable(onClick = onReset)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Reset", style = MaterialTheme.typography.labelLarge, color = PosColors.TextPrimary)
                }
            }
            Surface(
                color = PosColors.BrandSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(42.dp).clickable(onClick = onExact)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Uang Pas", style = MaterialTheme.typography.labelLarge, color = Color(0xFF003B5C))
                }
            }
        }
    }
}

@Composable
fun OrderSuccessComposeDialog(
    data: OrderSuccessUiData,
    actions: PosUiActions
) {
    Dialog(onDismissRequest = actions::onCloseOrderSuccess) {
        Surface(
            color = PosColors.SurfaceSoft,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, PosColors.Line),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(PosColors.JadeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = PosColors.JadeGreen, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text("Transaksi Berhasil!", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    data.invoiceNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = PosColors.TextMuted
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = PosColors.PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pelanggan", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                            Text(data.recipient, style = MaterialTheme.typography.labelLarge, color = PosColors.TextPrimary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Bayar", style = MaterialTheme.typography.bodyMedium, color = PosColors.TextMuted)
                            Text(PosUiKit.formatRupiah(data.grandTotal), style = MaterialTheme.typography.labelLarge, color = PosColors.TextPrimary)
                        }
                        if (data.changeAmount > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kembalian", style = MaterialTheme.typography.bodyMedium, color = PosColors.JadeGreen)
                                Text(PosUiKit.formatRupiah(data.changeAmount), style = MaterialTheme.typography.titleMedium, color = PosColors.JadeGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { actions.onReprintOrderSuccess(data) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Cetak Ulang") }
                    Button(
                        onClick = actions::onCloseOrderSuccess,
                        colors = ButtonDefaults.buttonColors(containerColor = PosColors.Navy, contentColor = PosColors.OnNavy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Order Baru", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

internal class RupiahVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        }
        val formatted = PosUiKit.formatThousandsDigits(raw)
        if (formatted.isEmpty()) {
            return TransformedText(AnnotatedString(""), object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = 0
                override fun transformedToOriginal(offset: Int): Int = 0
            })
        }

        val origToTrans = IntArray(raw.length + 1)
        var rawDigitsBefore = 0
        for (i in 0..raw.length) {
            origToTrans[i] = countDigitPosition(rawDigitsBefore, formatted)
            if (i < raw.length && raw[i].isDigit()) rawDigitsBefore++
        }

        val transToOrig = IntArray(formatted.length + 1)
        var fmtDigitsBefore = 0
        for (j in 0..formatted.length) {
            transToOrig[j] = countDigitPosition(fmtDigitsBefore, raw)
            if (j < formatted.length && formatted[j].isDigit()) fmtDigitsBefore++
        }

        return TransformedText(
            AnnotatedString(formatted),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int =
                    origToTrans[offset.coerceIn(0, raw.length)]

                override fun transformedToOriginal(offset: Int): Int =
                    transToOrig[offset.coerceIn(0, formatted.length)]
            }
        )
    }

    private fun countDigitPosition(digitCount: Int, target: String): Int {
        if (digitCount <= 0) return 0
        var seen = 0
        for (idx in target.indices) {
            if (target[idx].isDigit()) {
                seen++
                if (seen == digitCount) return idx + 1
            }
        }
        return target.length
    }
}
