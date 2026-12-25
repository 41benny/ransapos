package id.ransapos.pos

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.ransapos.pos.ui.OrderSuccessUiData
import id.ransapos.pos.ui.PACKAGING_TAB
import id.ransapos.pos.ui.PosRootApp
import id.ransapos.pos.ui.PosScreenMode
import id.ransapos.pos.ui.PosUiActions
import id.ransapos.pos.ui.PosUiStateHolder
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.round

class MainActivity : ComponentActivity() {
    private lateinit var storage: PrinterStorage
    private lateinit var api: PosApiClient
    private lateinit var bluetoothPrinter: BluetoothPrinter

    private val uiState = PosUiStateHolder()

    private var printerDialog: AlertDialog? = null
    private var dialogCustomerStatus: TextView? = null
    private var dialogLastStatus: TextView? = null
    private var dialogServerStatus: TextView? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val networkExecutor = Executors.newCachedThreadPool()
    private val printExecutor = Executors.newSingleThreadExecutor()

    private var pendingJobs: List<PrintJob>? = null
    private var failedJobs: List<PrintJob> = emptyList()
    private var printing = false

    // Pembaruan aplikasi
    private var updateDialog: AlertDialog? = null
    private var updateSnoozedUntil = 0L
    private var updateAwaitingPermission: AppRelease? = null
    private val updateTick = Runnable { checkForUpdate(manual = false) }

    // App & Auth State
    private var bootstrapData: BootstrapData? = null
    private var currentUser: PosUser? = null
    private var catalog: PosCatalogData? = null
    private var activeTab = TAB_CASHIER

    // Auth UI State
    private var authUseEmailMode = false
    private var selectedPinUserId: Int? = null
    private var pinBuffer = ""

    // Cashier State
    private var selectedSalesType = "regular"
    private var selectedCategoryId: Int? = null
    private var productSearchQuery = ""
    private val cartItems = mutableListOf<CartItem>()
    private var customerName = ""
    private var selectedCustomer: PosCustomer? = null
    private var orderNotes = ""
    private var selectedPromotion: PosPromotion? = null
    private var appliedVoucher: PosVoucher? = null
    private var manualDiscountType = "none"
    private var manualDiscountValue = 0.0
    private var manualDiscountToken = ""
    private var manualDiscountReason = ""
    private var currentOrderIdempotencyKey = UUID.randomUUID().toString()

    // Cashier Live Containers (avoid losing EditText focus on updates)

    // Open Bills State

    // History State
    private var historyDateFrom = todayIso()
    private var historyDateTo = todayIso()
    private var historySearchQuery = ""
    private var historyGeneration = 0L
    private val searchCrossOutlet = Runnable { searchOtherOutlets() }
    private val searchHistory = Runnable { if (activeTab == TAB_HISTORY) fetchSalesHistory() }
    private var historySummary = SalesHistorySummary(0, 0, 0.0, 0.0)
    private var historySales: List<SaleHistoryItem> = emptyList()
    private var historyLoaded = false

    // Shift & Drawer State
    private var shiftCloseContext: JSONObject? = null
    private var closeShiftContextData: CloseShiftContextData? = null
    private var expensesData: JSONObject? = null
    private var shiftLoaded = false

    // Packaging Adjustment State
    private var packagingAdjustmentItems: List<PosPackagingItem> = emptyList()
    private var packagingAdjustments: List<PackagingAdjustmentItem> = emptyList()
    private var packagingAdjustmentReasons: List<String> = listOf("Tambahan dari gudang", "Rusak", "Hilang", "Dipakai event", "Lainnya")
    private var packagingAdjustmentsLoading = false
    private var packagingAdjustmentsError: String? = null
    private var packagingFormResetKey = 0

    // Attendance State
    private var attendanceEmployees: List<AttendanceEmployee> = emptyList()
    private var attendanceShifts: List<AttendanceShift> = emptyList()
    private var attendanceSearchQuery = ""
    private var crossOutletEmployees: List<AttendanceEmployee> = emptyList()
    private var crossOutletSearched = false
    private var crossOutletFailed = false
    private var attendanceLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = PrinterStorage(this)
        api = PosApiClient(storage)
        bluetoothPrinter = BluetoothPrinter(this)
        buildRootShell()

        loadBootstrap()
        warmupConfiguredPrinters()
    }

    override fun onResume() {
        super.onResume()
        val release = updateAwaitingPermission
        updateAwaitingPermission = null
        if (release != null && ApkUpdater.canInstall(this)) {
            startUpdate(release)
        } else {
            checkForUpdate(manual = false)
        }
    }

    override fun onPause() {
        mainHandler.removeCallbacks(updateTick)
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Compose automatically recomposes layout & WindowInsets.safeDrawing on rotation.
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        printerDialog?.dismiss()
        updateDialog?.dismiss()
        bluetoothPrinter.closeAll()
        networkExecutor.shutdown()
        printExecutor.shutdown()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentUser != null && activeTab != TAB_CASHIER) {
            switchTab(TAB_CASHIER)
            return
        }
        super.onBackPressed()
    }

    private fun buildRootShell() {
        syncUiState()
        setContent {
            PosRootApp(state = uiState, actions = composeActions)
        }
    }

    private fun setLoading(visible: Boolean, label: String = "Memuat...") {
        uiState.loadingLabel = label
        uiState.loadingVisible = visible
    }

    private fun runApi(loadingLabel: String? = null, block: () -> ApiResult, onDone: (ApiResult) -> Unit) {
        if (loadingLabel != null) setLoading(true, loadingLabel)
        networkExecutor.execute {
            val result = block()
            runOnUiThread {
                if (loadingLabel != null) setLoading(false)
                if (result.statusCode == 401 && currentUser != null) {
                    storage.saveAuthToken(null)
                    currentUser = null
                    catalog = null
                    showToast(result.errorMessage ?: "Sesi habis, silakan login ulang.")
                    loadBootstrap()
                    return@runOnUiThread
                }
                onDone(result)
            }
        }
    }

    // ==================== BOOTSTRAP & AUTH ====================

    private fun loadBootstrap() {
        val splashUntil = if (uiState.screenMode == PosScreenMode.LOADING_INIT) {
            SystemClock.elapsedRealtime() + SPLASH_MIN_MS
        } else 0L
        runApi("Menghubungkan ke server...", {
            api.get("/bootstrap").also {
                // Tanpa ini layar pembuka hanya berkedip saat internet cepat.
                val remaining = splashUntil - SystemClock.elapsedRealtime()
                if (remaining > 0) SystemClock.sleep(remaining)
            }
        }) { result ->
            if (!result.ok || result.data == null) {
                renderConnectionErrorScreen(result.errorMessage ?: "Gagal terhubung ke server.")
                return@runApi
            }
            val parsed = PosJsonParser.parseBootstrap(result.data!!)
            bootstrapData = parsed
            currentUser = parsed.user
            catalog = parsed.posData

            if (parsed.authenticated && currentUser != null && catalog != null) {
                if (selectedPinUserId == null) selectedPinUserId = currentUser?.id
                applyDefaultSalesType()
                renderMainPosScreen()
            } else {
                storage.saveAuthToken(null)
                currentUser = null
                catalog = null
                if (parsed.pinUsers.isNotEmpty() && selectedPinUserId == null) {
                    selectedPinUserId = parsed.pinUsers.first().id
                }
                authUseEmailMode = parsed.pinUsers.isEmpty()
                pinBuffer = ""
                renderAuthScreen()
            }
        }
    }

    private fun renderConnectionErrorScreen(message: String) {
        uiState.connectionErrorMessage = message
        uiState.screenMode = PosScreenMode.CONNECTION_ERROR
        syncUiState()
    }

    private fun renderAuthScreen() {
        uiState.screenMode = PosScreenMode.AUTH
        syncUiState()
    }

    private fun submitPinLogin() {
        val uid = selectedPinUserId
        if (uid == null) {
            showToast("Pilih kasir terlebih dahulu.")
            return
        }
        if (pinBuffer.length != 6) {
            showToast("Masukkan 6 digit PIN.")
            return
        }
        val body = JSONObject().put("user_id", uid).put("pin", pinBuffer)
        runApi("Memverifikasi PIN...", {
            api.post("/auth/pin-login", body)
        }) { res ->
            if (!res.ok || res.data == null) {
                pinBuffer = ""
                showToast(res.errorMessage ?: "PIN salah.")
                renderAuthScreen()
                return@runApi
            }
            handleLoginSuccess(res.data!!)
        }
    }

    private fun submitEmailLogin(email: String, password: String, pairingCode: String) {
        val body = JSONObject()
            .put("email", email)
            .put("password", password)
            .put("device_name", "${Build.MANUFACTURER} ${Build.MODEL}")
        if (pairingCode.isNotEmpty()) body.put("pairing_code", pairingCode)

        runApi("Sedang login...", {
            api.post("/auth/login", body)
        }) { res ->
            if (!res.ok || res.data == null) {
                showToast(res.errorMessage ?: "Login gagal.")
                return@runApi
            }
            handleLoginSuccess(res.data!!)
        }
    }

    private fun handleLoginSuccess(data: JSONObject) {
        data.stringOrNull("auth_token")?.let { storage.saveAuthToken(it) }
        data.stringOrNull("device_token")?.let { storage.saveDeviceToken(it) }

        currentUser = data.optJSONObject("user")?.let { PosJsonParser.parseUser(it) }
        catalog = data.optJSONObject("pos_data")?.let { PosJsonParser.parseCatalog(it) }
        selectedPinUserId = currentUser?.id
        pinBuffer = ""
        activeTab = TAB_CASHIER
        historyLoaded = false
        historyGeneration++
        mainHandler.removeCallbacks(searchHistory)
        historySearchQuery = ""
        historySales = emptyList()
        historySummary = SalesHistorySummary(0, 0, 0.0, 0.0)
        uiState.historyCursor = ""
        uiState.historyFailed = false
        uiState.historyLoading = false
        shiftLoaded = false
        uiState.shiftSummary = null
        closeShiftContextData = null
        uiState.showCloseShiftModal = false
        packagingAdjustments = emptyList()
        packagingAdjustmentItems = emptyList()
        packagingAdjustmentsError = null
        attendanceLoaded = false
        attendanceSearchQuery = ""
        restartCrossOutletSearch(0)
        applyDefaultSalesType()
        renderMainPosScreen()
    }

    private fun showDevicePairingDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(4))
        }
        val (codeBox, codeInput) = PosUiKit.labeledInput(this, "Kode Pairing dari Admin", "Contoh: 123456")
        val (nameBox, nameInput) = PosUiKit.labeledInput(
            this, "Nama Tablet/Perangkat", "Kasir Tablet",
            "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        )
        container.addView(codeBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        container.addView(nameBox)

        AlertDialog.Builder(this)
            .setTitle("Pairing Perangkat POS")
            .setView(container)
            .setPositiveButton("Pasangkan") { _, _ ->
                val code = codeInput.text.toString().trim()
                val name = nameInput.text.toString().trim()
                if (code.isEmpty()) {
                    showToast("Kode pairing wajib diisi.")
                    return@setPositiveButton
                }
                val body = JSONObject().put("pairing_code", code).put("device_name", name)
                runApi("Mendaftarkan perangkat...", {
                    api.post("/device/pair", body)
                }) { res ->
                    if (!res.ok || res.data == null) {
                        showToast(res.errorMessage ?: "Pairing gagal.")
                        return@runApi
                    }
                    res.data!!.stringOrNull("device_token")?.let { storage.saveDeviceToken(it) }
                    showToast("Perangkat berhasil dipasangkan.")
                    loadBootstrap()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun performLogout() {
        AlertDialog.Builder(this)
            .setTitle("Keluar dari Akun Kasir?")
            .setMessage("Anda akan kembali ke layar PIN cepat.")
            .setPositiveButton("Keluar") { _, _ ->
                runApi("Keluar...", {
                    api.post("/auth/logout")
                }) {
                    storage.saveAuthToken(null)
                    currentUser = null
                    catalog = null
                    cartItems.clear()
                    closeShiftContextData = null
                    uiState.showCloseShiftModal = false
                    packagingAdjustments = emptyList()
                    packagingAdjustmentItems = emptyList()
                    packagingAdjustmentsError = null
                    loadBootstrap()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun applyDefaultSalesType() {
        val levels = catalog?.priceLevels.orEmpty()
        if (levels.isNotEmpty() && levels.none { it.key == selectedSalesType }) {
            selectedSalesType = levels.first().key
        }
    }

    // ==================== MAIN POS SHELL & HEADER ====================

    private fun renderMainPosScreen() {
        uiState.screenMode = PosScreenMode.MAIN_POS
        syncUiState()
    }

    private fun switchTab(tabId: Int) {
        activeTab = tabId
        when (tabId) {
            TAB_HISTORY -> fetchSalesHistory()
            TAB_SHIFT -> fetchShiftData()
            TAB_ATTENDANCE -> fetchAttendanceData()
            PACKAGING_TAB -> {
                renderMainPosScreen()
                fetchPackagingAdjustments()
            }
            else -> renderMainPosScreen()
        }
    }

    // ==================== TAB 1: CASHIER SPLIT-PANE ====================

    private fun addProductToCart(product: PosProduct) {
        val unitPrice = PosCartCalculator.resolveUnitPrice(product, selectedSalesType)
        val existingIdx = cartItems.indexOfFirst { it.product.id == product.id && it.notes.isEmpty() }
        if (existingIdx >= 0) {
            val existing = cartItems[existingIdx]
            cartItems[existingIdx] = existing.copy(quantity = existing.quantity + 1.0)
        } else {
            cartItems.add(CartItem(product = product, quantity = 1.0, unitPrice = unitPrice))
        }
        syncUiState()
    }

    private fun calculateCurrentCart(): CartCalculationResult {
        val outlet = catalog?.outlet
        return PosCartCalculator.calculate(
            items = cartItems,
            promotion = selectedPromotion,
            voucher = appliedVoucher,
            manualDiscountType = manualDiscountType,
            manualDiscountValue = manualDiscountValue,
            taxRate = outlet?.taxRate ?: 0.0,
            serviceChargeRate = outlet?.serviceChargeRate ?: 0.0
        )
    }

    private fun showCustomerPickerDialog() {
        val customers = catalog?.customers.orEmpty()
        val labels = listOf("-- Tanpa Member --") + customers.map { "${it.name}${it.phone?.let { p -> " ($p)" } ?: ""}" }
        AlertDialog.Builder(this)
            .setTitle("Pilih Member / Pelanggan")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) {
                    selectedCustomer = null
                } else {
                    selectedCustomer = customers[which - 1]
                    if (customerName.isBlank()) {
                        customerName = selectedCustomer!!.name
                    }
                }
                renderMainPosScreen()
            }
            .show()
    }

    private fun showCartItemDetailDialog(index: Int) {
        val item = cartItems[index]
        val isOnline = catalog?.onlineSalesTypes?.contains(selectedSalesType) == true
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(4))
        }
        val (noteBox, noteInput) = PosUiKit.labeledInput(this, "Catatan Item (mis. Less Ice, Pedas)", "Opsional", item.notes)
        val (priceBox, priceInput) = PosUiKit.labeledInput(
            this, "Harga Satuan (Khusus Kanal Online)", "",
            item.unitPrice.toLong().toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        PosUiKit.attachRupiahMask(priceInput)

        box.addView(noteBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        if (isOnline) {
            box.addView(priceBox)
        }

        AlertDialog.Builder(this)
            .setTitle(item.product.name)
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val newNotes = noteInput.text.toString().trim()
                val newPrice = if (isOnline && priceInput.text.toString().any { it.isDigit() }) {
                    PosUiKit.parseMaskedAmount(priceInput.text.toString())
                } else {
                    item.unitPrice
                }
                cartItems[index] = item.copy(notes = newNotes, unitPrice = max(0.0, newPrice))
                syncUiState()
            }
            .setNeutralButton("Hapus Item") { _, _ ->
                cartItems.removeAt(index)
                syncUiState()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showPromotionPickerDialog() {
        val promos = catalog?.promotions.orEmpty()
        if (promos.isEmpty()) {
            showToast("Tidak ada promo aktif saat ini.")
            return
        }
        val labels = listOf("-- Tanpa Promo --") + promos.map { "${it.name} (${it.code})" }
        AlertDialog.Builder(this)
            .setTitle("Pilih Promo Kategori")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) {
                    selectedPromotion = null
                    syncUiState()
                } else {
                    val chosen = promos[which - 1]
                    if (chosen.requiresConfirmation) {
                        AlertDialog.Builder(this)
                            .setTitle("Konfirmasi Promo")
                            .setMessage("Terapkan promo khusus \"${chosen.name}\"?")
                            .setPositiveButton("Ya, Terapkan") { _, _ ->
                                selectedPromotion = chosen
                                syncUiState()
                            }
                            .setNegativeButton("Batal", null)
                            .show()
                    } else {
                        selectedPromotion = chosen
                        syncUiState()
                    }
                }
            }
            .show()
    }

    private fun showVoucherPickerDialog() {
        val vouchers = catalog?.vouchers.orEmpty()
        if (vouchers.isEmpty()) {
            showToast("Tidak ada voucher aktif.")
            return
        }
        val labels = listOf("-- Tanpa Voucher --") + vouchers.map { v ->
            val disc = if (v.discountType == "percentage") "${v.discountValue}%" else PosUiKit.formatRupiah(v.discountValue)
            "${v.code} - ${v.name} ($disc, min ${PosUiKit.formatRupiah(v.minPurchase)})"
        }
        AlertDialog.Builder(this)
            .setTitle("Pilih Voucher")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) {
                    appliedVoucher = null
                } else {
                    val v = vouchers[which - 1]
                    if (manualDiscountType != "none" && manualDiscountValue > 0.0) {
                        showToast("Hapus diskon manual dPOS terlebih dahulu sebelum memakai voucher.")
                        return@setItems
                    }
                    appliedVoucher = v
                }
                syncUiState()
            }
            .show()
    }

    private fun showManualDiscountDialog() {
        if (appliedVoucher != null) {
            showToast("Diskon manual dPOS tidak dapat digabung dengan voucher.")
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(4))
        }
        var chosenType = if (manualDiscountType == "percentage") "percentage" else "fixed"
        val typeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lateinit var btnFixed: Button
        lateinit var btnPct: Button
        fun refreshTypeButtons() {
            btnFixed.background = PosUiKit.roundedDrawable(if (chosenType == "fixed") PosUiKit.COLOR_BG_DARK else PosUiKit.COLOR_SURFACE, 8, this, PosUiKit.COLOR_BORDER)
            btnFixed.setTextColor(if (chosenType == "fixed") PosUiKit.COLOR_GOLD_LIGHT else PosUiKit.COLOR_TEXT_DARK)
            btnPct.background = PosUiKit.roundedDrawable(if (chosenType == "percentage") PosUiKit.COLOR_BG_DARK else PosUiKit.COLOR_SURFACE, 8, this, PosUiKit.COLOR_BORDER)
            btnPct.setTextColor(if (chosenType == "percentage") PosUiKit.COLOR_GOLD_LIGHT else PosUiKit.COLOR_TEXT_DARK)
        }
        btnFixed = PosUiKit.outlineButton(this, "Nominal (Rp)") { chosenType = "fixed"; refreshTypeButtons() }
        btnPct = PosUiKit.outlineButton(this, "Persentase (%)") { chosenType = "percentage"; refreshTypeButtons() }
        refreshTypeButtons()
        typeRow.addView(btnFixed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        typeRow.addView(btnPct, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(typeRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val (valBox, valInput) = PosUiKit.labeledInput(this, "Nilai Diskon", "Contoh: 10000 atau 10", if (manualDiscountValue > 0) manualDiscountValue.toInt().toString() else "", InputType.TYPE_CLASS_NUMBER)
        val (reasonBox, reasonInput) = PosUiKit.labeledInput(this, "Nama Promo / Alasan", "Contoh: Promo Grand Opening", manualDiscountReason)
        val (tokenBox, tokenInput) = PosUiKit.labeledInput(this, "Token Otorisasi dPOS (6 digit)", "6 digit angka", manualDiscountToken, InputType.TYPE_CLASS_NUMBER)
        box.addView(valBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(reasonBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(tokenBox)

        AlertDialog.Builder(this)
            .setTitle("Diskon Manual dPOS")
            .setView(box)
            .setPositiveButton("Verifikasi & Terapkan") { _, _ ->
                val amt = valInput.text.toString().trim().toDoubleOrNull() ?: 0.0
                val reason = reasonInput.text.toString().trim()
                val token = tokenInput.text.toString().trim()
                if (amt <= 0 || reason.isEmpty() || token.length != 6) {
                    showToast("Nilai diskon, alasan, dan token 6 digit wajib diisi.")
                    return@setPositiveButton
                }
                val body = JSONObject().put("token", token)
                runApi("Memverifikasi token dPOS...", {
                    api.post("/sales/manual-discount/authorize", body)
                }) { res ->
                    if (!res.ok) {
                        showToast(res.errorMessage ?: "Token promo tidak valid.")
                        return@runApi
                    }
                    manualDiscountType = chosenType
                    manualDiscountValue = amt
                    manualDiscountReason = reason
                    manualDiscountToken = token
                    syncUiState()
                    showToast("Diskon dPOS diterapkan.")
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ==================== CHECKOUT ====================

    private fun clearOrder() {
        cartItems.clear()
        customerName = ""
        selectedCustomer = null
        selectedPromotion = null
        appliedVoucher = null
        manualDiscountType = "none"
        manualDiscountValue = 0.0
        manualDiscountToken = ""
        manualDiscountReason = ""
        orderNotes = ""
        currentOrderIdempotencyKey = UUID.randomUUID().toString()
        renderMainPosScreen()
    }

    private fun showCheckoutDialog() {
        val catData = catalog ?: return
        val session = catData.activeSession
        if (session == null) {
            showToast("Buka shift kasir terlebih dahulu sebelum memproses pembayaran.")
            switchTab(TAB_SHIFT)
            return
        }
        if (cartItems.isEmpty()) {
            showToast("Keranjang masih kosong.")
            return
        }
        if (catData.paymentMethods.isEmpty()) {
            showToast("Tidak ada metode pembayaran aktif.")
            return
        }
        syncUiState()
        uiState.showCheckoutModal = true
    }

    private fun submitSaleToServer(
        payments: List<PaymentLine>,
        printCustomer: Boolean = true
    ) {
        val catData = catalog ?: return
        val session = catData.activeSession ?: return
        val outletId = catData.outlet?.id ?: currentUser?.outletId ?: return

        val itemsArr = JSONArray()
        for (item in cartItems) {
            val obj = JSONObject()
                .put("product_id", item.product.id)
                .put("quantity", item.quantity)
                .put("unit_price", item.unitPrice)
                .put("notes", item.notes)
            itemsArr.put(obj)
        }

        val paymentsArr = JSONArray()
        for (p in payments) {
            val obj = JSONObject()
                .put("payment_method_id", p.paymentMethodId)
                .put("amount", p.amount)
                .put("change_amount", p.changeAmount)
            if (p.tenderedAmount != null) obj.put("tendered_amount", p.tenderedAmount)
            if (p.referenceNumber.isNotBlank()) obj.put("reference_number", p.referenceNumber)
            paymentsArr.put(obj)
        }

        val payload = JSONObject()
            .put("idempotency_key", currentOrderIdempotencyKey)
            .put("outlet_id", outletId)
            .put("cash_session_id", session.id)
            .put("customer_name", customerName.trim())
            .put("notes", orderNotes)
            .put("sales_type", selectedSalesType)
            .put("items", itemsArr)
            .put("payments", paymentsArr)

        selectedCustomer?.let { payload.put("customer_id", it.id) }
        selectedPromotion?.let { payload.put("promotion_id", it.id) }
        appliedVoucher?.let { payload.put("voucher_code", it.code) }

        if (manualDiscountType != "none" && manualDiscountValue > 0.0) {
            payload.put("manual_discount_type", manualDiscountType)
            payload.put("manual_discount_value", manualDiscountValue)
            payload.put("manual_discount_authorization_token", manualDiscountToken)
            payload.put("manual_discount_reason", manualDiscountReason)
        }

        val totalChange = payments.sumOf { it.changeAmount }

        runApi("Menyimpan transaksi...", {
            api.post("/sales", payload)
        }) { res ->
            if (!res.ok || res.data == null) {
                handleSaleRejected(res)
                return@runApi
            }

            val data = res.data!!
            val saleId = data.optInt("sale_id", 0)
            val invoiceNumber = data.optString("invoice_number", "")
            val recipient = data.stringOrNull("customer_name") ?: "Tamu"
            val customerB64 = data.stringOrNull("customer_escpos_base64")
            // Total dari server, bukan hitungan tablet: itulah yang tercatat.
            val finalGrandTotal = data.optDouble("total_amount", 0.0)

            uiState.showCheckoutModal = false
            clearOrder()
            historyLoaded = false
            shiftLoaded = false

            // Tidak memaksa dialog printer muncul kalau printer belum dipilih.
            if (printCustomer) {
                printReceipt(customerB64, saleId.toString(), promptIfPrinterMissing = false)
            }

            uiState.orderSuccessData = OrderSuccessUiData(
                saleId = saleId,
                invoiceNumber = invoiceNumber,
                recipient = recipient,
                grandTotal = finalGrandTotal,
                changeAmount = totalChange,
                customerEscposBase64 = customerB64
            )
            syncUiState()
        }
    }

    /** Transaksi ditolak server. Dua kasus perlu tindakan, sisanya cukup pesan. */
    private fun handleSaleRejected(res: ApiResult) {
        when (res.code) {
            "price_changed" -> {
                uiState.showCheckoutModal = false
                reloadCatalog(res.errorMessage ?: "Harga sudah berubah. Periksa total terbaru.")
            }
            "order_already_saved" -> {
                uiState.showCheckoutModal = false
                AlertDialog.Builder(this)
                    .setTitle("Pesanan sebelumnya sudah tersimpan")
                    .setMessage(
                        "${res.errorMessage}\n\nTotal tersimpan: " +
                            PosUiKit.formatRupiah(res.data?.optDouble("total_amount", 0.0) ?: 0.0) +
                            "\n\nCek dulu di Riwayat. Bila keranjang sekarang memang pesanan lain, pilih Pesanan Baru lalu bayar lagi."
                    )
                    .setPositiveButton("Cek Riwayat") { _, _ -> switchTab(TAB_HISTORY) }
                    .setNegativeButton("Kosongkan Keranjang") { _, _ -> clearOrder() }
                    .setNeutralButton("Pesanan Baru") { _, _ ->
                        currentOrderIdempotencyKey = UUID.randomUUID().toString()
                    }
                    .setCancelable(false)
                    .show()
            }
            else -> showToast(
                // Tanpa jawaban server pesanan mungkin sudah tersimpan; mengulang aman karena kuncinya sama.
                if (res.statusCode == 0) "Koneksi terputus. Tekan bayar sekali lagi, pesanan tidak akan tercatat dua kali."
                else res.errorMessage ?: "Transaksi gagal diproses."
            )
        }
    }

    /** Ambil ulang produk dan harga, lalu hitung ulang isi keranjang. */
    private fun reloadCatalog(message: String) {
        runApi("Memperbarui harga...", { api.get("/bootstrap") }) { result ->
            val fresh = result.data?.let { PosJsonParser.parseBootstrap(it) }?.posData
            if (!result.ok || fresh == null) {
                showToast(result.errorMessage ?: "Harga gagal diperbarui. Coba lagi.")
                return@runApi
            }
            catalog = fresh
            applyDefaultSalesType()
            val updated = PosCartCalculator.reprice(cartItems, fresh.products, selectedSalesType)
            cartItems.clear()
            cartItems.addAll(updated)
            selectedPromotion = selectedPromotion?.let { old -> fresh.promotions.firstOrNull { it.id == old.id } }
            appliedVoucher = appliedVoucher?.let { old -> fresh.vouchers.firstOrNull { it.id == old.id } }
            syncUiState()
            AlertDialog.Builder(this)
                .setTitle("Harga diperbarui")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show()
        }
    }

    // ==================== TAB 3: SALES HISTORY & RECAP ====================

    private fun fetchSalesHistory(cursor: String = "") {
        mainHandler.removeCallbacks(searchHistory)
        val userId = currentUser?.id ?: return
        val generation = ++historyGeneration
        if (cursor.isEmpty()) {
            historySales = emptyList()
            historySummary = SalesHistorySummary(0, 0, 0.0, 0.0)
            uiState.historyCursor = ""
            syncUiState()
        }
        uiState.historyLoading = true
        uiState.historyFailed = false
        val url = "/sales/history?date_from=$historyDateFrom&date_to=$historyDateTo" +
            "&q=${Uri.encode(historySearchQuery.trim())}&limit=50&cursor=${Uri.encode(cursor)}"
        runApi(block = {
            api.get(url)
        }) { res ->
            if (generation != historyGeneration || currentUser?.id != userId) return@runApi
            uiState.historyLoading = false
            historyLoaded = true
            val data = res.data
            if (!res.ok || data == null || !data.has("next_cursor")) {
                uiState.historyFailed = true
                return@runApi
            }
            val (sum, list) = PosJsonParser.parseSalesHistory(data)
            historySummary = sum
            historySales = (historySales + list).distinctBy { it.id }
            uiState.historyCursor = data.optString("next_cursor")
            syncUiState()
        }
    }

    private fun reprintSale(saleId: Int) {
        runApi("Mengambil data cetak...", {
            api.get("/sales/$saleId/escpos")
        }) { res ->
            val receipt = res.data?.stringOrNull("customer_base64")
            if (!res.ok || receipt == null) {
                showToast(res.errorMessage ?: "Tidak ada data cetak untuk transaksi ini.")
                return@runApi
            }
            printReceipt(receipt, saleId.toString())
        }
    }

    private fun printThermalRecap() {
        val qEncoded = Uri.encode(historySearchQuery.trim())
        runApi("Menyiapkan rekap thermal...", {
            api.get("/sales/recap-escpos?date_from=$historyDateFrom&date_to=$historyDateTo&q=$qEncoded")
        }) { res ->
            if (!res.ok || res.json == null) {
                showToast(res.errorMessage ?: "Gagal menyiapkan rekap.")
                return@runApi
            }
            val b64 = res.json!!.stringOrNull("base64")
            if (b64 == null) {
                showToast("Data rekap kosong.")
                return@runApi
            }
            printReceipt(b64, "recap")
        }
    }

    // ==================== TAB 4: SHIFT & DRAWER EXPENSES ====================

    private fun printShiftReport(path: String) {
        runApi("Menyiapkan laporan shift...", { api.get(path) }) { res ->
            val slip = res.data?.stringOrNull("escpos_base64")
            if (!res.ok || slip == null) {
                showToast(res.errorMessage ?: "Gagal menyiapkan laporan shift.")
                return@runApi
            }
            printReceipt(slip, "shift-${res.data?.optInt("session_id")}")
        }
    }

    private fun fetchShiftData() {
        var fetchedCloseCtx: JSONObject? = null
        var fetchedExpenses: JSONObject? = null
        runApi("Memuat data shift & kas...", {
            val ctxRes = api.get("/sessions/close-context")
            if (ctxRes.ok) {
                fetchedCloseCtx = ctxRes.data
                val expRes = api.get("/expenses")
                fetchedExpenses = if (expRes.ok) expRes.data else null
            }
            ctxRes
        }) { res ->
            shiftLoaded = true
            if (!res.ok) {
                showToast(res.errorMessage ?: "Gagal memuat data shift.")
                renderMainPosScreen()
                return@runApi
            }
            shiftCloseContext = fetchedCloseCtx
            uiState.shiftSummary = fetchedCloseCtx?.let { PosJsonParser.parseCloseShiftContext(it) }
            expensesData = fetchedExpenses
            val parsedSession = shiftCloseContext?.optJSONObject("session")?.let { PosJsonParser.parseSession(it) }
            if (parsedSession == null) {
                packagingAdjustments = emptyList()
            }
            catalog = catalog?.copy(activeSession = parsedSession)
            renderMainPosScreen()
        }
    }

    private fun fetchPackagingAdjustments() {
        packagingAdjustmentsLoading = true
        packagingAdjustmentsError = null
        syncUiState()

        Thread {
            val res = api.get("/packaging/adjustments")
            mainHandler.post {
                packagingAdjustmentsLoading = false
                if (!res.ok || res.data == null) {
                    packagingAdjustmentsError = res.errorMessage ?: "Gagal memuat data adjustment packaging."
                } else {
                    val data = res.data!!
                    val rawItems = data.optJSONArray("items")
                    if (rawItems != null) {
                        val parsedItems = mutableListOf<PosPackagingItem>()
                        for (i in 0 until rawItems.length()) {
                            rawItems.optJSONObject(i)?.let { item ->
                                parsedItems.add(
                                    PosPackagingItem(
                                        id = item.getInt("id"),
                                        name = item.getString("name"),
                                        unit = item.optString("unit", "pcs")
                                    )
                                )
                            }
                        }
                        packagingAdjustmentItems = parsedItems
                    }
                    val rawReasons = data.optJSONArray("reasons")
                    if (rawReasons != null && rawReasons.length() > 0) {
                        val parsedReasons = mutableListOf<String>()
                        for (i in 0 until rawReasons.length()) {
                            val r = rawReasons.optString(i, "")
                            if (r.isNotBlank()) parsedReasons.add(r)
                        }
                        if (parsedReasons.isNotEmpty()) packagingAdjustmentReasons = parsedReasons
                    }
                    packagingAdjustments = PosJsonParser.parsePackagingAdjustments(data.optJSONArray("adjustments"))
                }
                syncUiState()
            }
        }.start()
    }

    private fun submitPackagingAdjustment(
        type: String,
        reason: String,
        note: String,
        items: Map<Int, Double>
    ) {
        if (items.isEmpty()) {
            showToast("Isi jumlah minimal satu item packaging.")
            return
        }
        val itemsObj = JSONObject()
        for ((itemId, qty) in items) {
            if (qty > 0.0) itemsObj.put(itemId.toString(), qty)
        }
        if (itemsObj.length() == 0) {
            showToast("Isi jumlah minimal satu item packaging.")
            return
        }
        val body = JSONObject()
            .put("type", type)
            .put("reason", reason)
            .put("note", note.ifBlank { JSONObject.NULL })
            .put("items", itemsObj)

        runApi("Mengirim adjustment packaging...", {
            api.post("/packaging/adjustments", body)
        }) { res ->
            if (!res.ok) {
                showToast(res.errorMessage ?: "Gagal mengirim adjustment packaging.")
                return@runApi
            }
            showToast(res.message ?: "Adjustment packaging dikirim untuk approval.")
            packagingFormResetKey += 1
            fetchPackagingAdjustments()
        }
    }

    private data class OpeningPackagingWidgets(
        val hasDefaults: Boolean,
        val inputs: Map<Int, EditText>,
        val defaults: Map<Int, Double>
    )

    private fun buildOpeningPackagingSection(card: LinearLayout, catData: PosCatalogData): OpeningPackagingWidgets {
        val inputs = mutableMapOf<Int, EditText>()
        val hasDefaults = catData.packagingDefaults.isNotEmpty()
        if (catData.packagingItems.isEmpty()) {
            return OpeningPackagingWidgets(hasDefaults, inputs, catData.packagingDefaults)
        }

        card.addView(TextView(this).apply {
            text = if (hasDefaults) "Stok Packaging (Saldo Awal & Penerimaan Pagi)" else "Stok Awal Packaging"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(PosUiKit.COLOR_TEXT_DARK)
            setPadding(0, dp(6), 0, dp(4))
        })
        if (hasDefaults) {
            card.addView(TextView(this).apply {
                text = "Saldo awal otomatis dari sisa shift kemarin. Isi Penerimaan Pagi jika ada stok masuk (menunggu approval backoffice)."
                textSize = 11f
                setTextColor(PosUiKit.COLOR_TEXT_MUTED)
                setPadding(0, 0, 0, dp(8))
            })
        }

        for (pkg in catData.packagingItems) {
            val defQty = catData.packagingDefaults[pkg.id] ?: 0.0
            if (hasDefaults) {
                val (pBox, pEdit) = PosUiKit.labeledInput(
                    this,
                    "${pkg.name} (${pkg.unit}) • Saldo Awal: ${PosUiKit.formatQty(defQty)} — Penerimaan Pagi",
                    "0",
                    "",
                    InputType.TYPE_CLASS_NUMBER
                )
                inputs[pkg.id] = pEdit
                card.addView(pBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            } else {
                val (pBox, pEdit) = PosUiKit.labeledInput(
                    this,
                    "${pkg.name} (${pkg.unit})",
                    "0",
                    "0",
                    InputType.TYPE_CLASS_NUMBER
                )
                inputs[pkg.id] = pEdit
                card.addView(pBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
        return OpeningPackagingWidgets(hasDefaults, inputs, catData.packagingDefaults)
    }

    private fun attachOpeningPackagingPayload(body: JSONObject, widgets: OpeningPackagingWidgets) {
        val pkgObj = JSONObject()
        val receivedObj = JSONObject()
        if (widgets.hasDefaults) {
            for ((id, ed) in widgets.inputs) {
                pkgObj.put(id.toString(), widgets.defaults[id] ?: 0.0)
                val rec = ed.text.toString().trim().toDoubleOrNull() ?: 0.0
                if (rec > 0.0) {
                    receivedObj.put(id.toString(), rec)
                }
            }
            body.put("packaging", pkgObj)
            if (receivedObj.length() > 0) {
                body.put("packaging_received", receivedObj)
            }
        } else {
            for ((id, ed) in widgets.inputs) {
                pkgObj.put(id.toString(), ed.text.toString().trim().toDoubleOrNull() ?: 0.0)
            }
            body.put("packaging", pkgObj)
        }
    }

    private fun showCreateExpenseDialog(expJson: JSONObject) {
        val coas = expJson.optJSONArray("coa_accounts")
        if (coas == null || coas.length() == 0) {
            showToast("Belum ada akun biaya (COA) POS yang tersedia.")
            return
        }
        val coaOptions = (0 until coas.length()).mapNotNull { i ->
            coas.optJSONObject(i)?.let { SimpleOption(it.getInt("id"), it.optString("code"), it.getString("name")) }
        }
        val sourcesArr = expJson.optJSONArray("source_accounts")
        val sourceAccounts = if (sourcesArr != null) {
            (0 until sourcesArr.length()).mapNotNull { i ->
                sourcesArr.optJSONObject(i)?.let { SimpleOption(it.getInt("id"), it.optString("code"), it.getString("name")) }
            }
        } else emptyList()

        var selectedCoa = coaOptions.first()
        var selectedPaymentSource = "drawer"
        var selectedSourceAccount = sourceAccounts.firstOrNull()

        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(8)) }
        lateinit var coaButtonRef: Button
        coaButtonRef = PosUiKit.outlineButton(this, "Kategori: ${selectedCoa.name} \u25BE") {
            AlertDialog.Builder(this)
                .setTitle("Pilih Kategori Biaya")
                .setItems(coaOptions.map { "${it.code} - ${it.name}" }.toTypedArray()) { _, which ->
                    selectedCoa = coaOptions[which]
                    coaButtonRef.text = "Kategori: ${selectedCoa.name} \u25BE"
                }
                .show()
        }
        box.addView(coaButtonRef, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val srcToggleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lateinit var srcAccountBtn: Button
        lateinit var drawerBtn: Button
        lateinit var noncashBtn: Button
        fun refreshSrcUi() {
            drawerBtn.background = PosUiKit.roundedDrawable(if (selectedPaymentSource == "drawer") PosUiKit.COLOR_BG_DARK else PosUiKit.COLOR_SURFACE, 8, this, PosUiKit.COLOR_BORDER)
            drawerBtn.setTextColor(if (selectedPaymentSource == "drawer") PosUiKit.COLOR_GOLD_LIGHT else PosUiKit.COLOR_TEXT_DARK)
            noncashBtn.background = PosUiKit.roundedDrawable(if (selectedPaymentSource == "noncash") PosUiKit.COLOR_BG_DARK else PosUiKit.COLOR_SURFACE, 8, this, PosUiKit.COLOR_BORDER)
            noncashBtn.setTextColor(if (selectedPaymentSource == "noncash") PosUiKit.COLOR_GOLD_LIGHT else PosUiKit.COLOR_TEXT_DARK)
            srcAccountBtn.visibility = if (selectedPaymentSource == "noncash") View.VISIBLE else View.GONE
        }
        drawerBtn = PosUiKit.outlineButton(this, "Dari Laci Tunai") { selectedPaymentSource = "drawer"; refreshSrcUi() }
        noncashBtn = PosUiKit.outlineButton(this, "Non-Tunai / Bank") { selectedPaymentSource = "noncash"; refreshSrcUi() }
        srcAccountBtn = PosUiKit.outlineButton(this, "Rekening: ${selectedSourceAccount?.name ?: "Belum Ada"} \u25BE") {
            if (sourceAccounts.isEmpty()) {
                showToast("Tidak ada rekening non-tunai untuk outlet ini.")
                return@outlineButton
            }
            AlertDialog.Builder(this)
                .setTitle("Pilih Rekening Sumber")
                .setItems(sourceAccounts.map { it.name }.toTypedArray()) { _, which ->
                    selectedSourceAccount = sourceAccounts[which]
                    srcAccountBtn.text = "Rekening: ${selectedSourceAccount?.name} \u25BE"
                }
                .show()
        }
        refreshSrcUi()
        srcToggleRow.addView(drawerBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        srcToggleRow.addView(noncashBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(srcToggleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(srcAccountBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val (recBox, recInput) = PosUiKit.labeledInput(this, "Nama Penerima", "Contoh: Toko Es Batu")
        val (descBox, descInput) = PosUiKit.labeledInput(this, "Keperluan / Keterangan", "Contoh: Beli es batu 2 karung")
        val (amtBox, amtInput) = PosUiKit.labeledInput(this, "Nominal (Rp)", "0", "", InputType.TYPE_CLASS_NUMBER)
        PosUiKit.attachRupiahMask(amtInput)

        box.addView(recBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(descBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(amtBox)
        scroll.addView(box)

        AlertDialog.Builder(this)
            .setTitle("Catat Pengeluaran Kios")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val body = JSONObject()
                    .put("coa_account_id", selectedCoa.id)
                    .put("payment_source", selectedPaymentSource)
                    .put("recipient_name", recInput.text.toString().trim())
                    .put("description", descInput.text.toString().trim())
                    .put("amount", PosUiKit.parseMaskedAmount(amtInput.text.toString()))
                    .put("idempotency_key", UUID.randomUUID().toString())
                if (selectedPaymentSource == "noncash" && selectedSourceAccount != null) {
                    body.put("source_cash_account_id", selectedSourceAccount!!.id)
                }
                runApi("Menyimpan pengeluaran...", {
                    api.post("/expenses", body)
                }) { res ->
                    if (!res.ok) showToast(res.errorMessage ?: "Gagal mencatat pengeluaran.")
                    else { showToast(res.message ?: "Pengeluaran tercatat."); fetchShiftData() }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showCreateCashInDialog(expJson: JSONObject) {
        val sourcesArr = expJson.optJSONArray("cash_in_sources")
        val sources = if (sourcesArr != null) {
            (0 until sourcesArr.length()).mapNotNull { i ->
                sourcesArr.optJSONObject(i)?.let { SimpleOption(it.getInt("id"), it.optString("code"), it.getString("name")) }
            }
        } else emptyList()

        var selectedSource = sources.firstOrNull()
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(8)) }
        val ownerCheck = CheckBox(this).apply { text = "Dari uang pribadi pemilik (Modal Disetor)" }
        lateinit var srcBtn: Button
        srcBtn = PosUiKit.outlineButton(this, "Sumber Dana: ${selectedSource?.name ?: "Belum Ada"} \u25BE") {
            if (sources.isEmpty()) {
                showToast("Tidak ada rekening kas asal.")
                return@outlineButton
            }
            AlertDialog.Builder(this)
                .setTitle("Pilih Rekening Asal")
                .setItems(sources.map { it.name }.toTypedArray()) { _, which ->
                    selectedSource = sources[which]
                    srcBtn.text = "Sumber Dana: ${selectedSource?.name} \u25BE"
                }
                .show()
        }
        ownerCheck.setOnCheckedChangeListener { _, isChecked ->
            srcBtn.visibility = if (isChecked) View.GONE else View.VISIBLE
        }

        val (recBox, recInput) = PosUiKit.labeledInput(this, "Nama Penyerah Uang", "Contoh: Owner / Supervisor")
        val (descBox, descInput) = PosUiKit.labeledInput(this, "Keterangan", "Contoh: Tambahan uang receh kembalian")
        val (amtBox, amtInput) = PosUiKit.labeledInput(this, "Nominal (Rp)", "0", "", InputType.TYPE_CLASS_NUMBER)
        PosUiKit.attachRupiahMask(amtInput)

        box.addView(ownerCheck, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(srcBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(recBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(descBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(amtBox)
        scroll.addView(box)

        AlertDialog.Builder(this)
            .setTitle("Catat Kas Masuk Laci")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val body = JSONObject()
                    .put("from_owner", ownerCheck.isChecked)
                    .put("recipient_name", recInput.text.toString().trim())
                    .put("description", descInput.text.toString().trim())
                    .put("amount", PosUiKit.parseMaskedAmount(amtInput.text.toString()))
                    .put("idempotency_key", UUID.randomUUID().toString())
                if (!ownerCheck.isChecked && selectedSource != null) {
                    body.put("source_cash_account_id", selectedSource!!.id)
                }
                runApi("Menyimpan kas masuk...", {
                    api.post("/expenses/cash-in", body)
                }) { res ->
                    if (!res.ok) showToast(res.errorMessage ?: "Gagal mencatat kas masuk.")
                    else { showToast(res.message ?: "Kas masuk tercatat."); fetchShiftData() }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ==================== TAB 5: ATTENDANCE ====================

    private fun fetchAttendanceData() {
        runApi("Memuat data absensi...", {
            api.get("/attendance")
        }) { res ->
            attendanceLoaded = true
            if (!res.ok || res.data == null) {
                showToast(res.errorMessage ?: "Gagal memuat data absensi.")
                renderMainPosScreen()
                return@runApi
            }
            val (emps, shifts) = PosJsonParser.parseAttendance(res.data!!)
            attendanceEmployees = emps
            attendanceShifts = shifts
            restartCrossOutletSearch(0)
            renderMainPosScreen()
        }
    }

    /** Seperti di web: begitu nama diketik, outlet lain ikut dicari tanpa menekan tombol. */
    private fun restartCrossOutletSearch(delayMs: Long) {
        mainHandler.removeCallbacks(searchCrossOutlet)
        crossOutletEmployees = emptyList()
        crossOutletSearched = false
        crossOutletFailed = false
        if (attendanceSearchQuery.trim().length >= MIN_CROSS_OUTLET_SEARCH) {
            mainHandler.postDelayed(searchCrossOutlet, delayMs)
        }
    }

    /** Kasir rolling dari outlet lain: harus dicari, tidak ditampilkan semua. */
    private fun searchOtherOutlets() {
        val keyword = attendanceSearchQuery.trim()
        if (currentUser == null || keyword.length < MIN_CROSS_OUTLET_SEARCH) return
        runApi(null, {
            api.get("/attendance/search?q=${Uri.encode(keyword)}")
        }) { res ->
            if (keyword != attendanceSearchQuery.trim()) return@runApi
            if (!res.ok || res.data == null) {
                crossOutletFailed = true
                syncUiState()
                return@runApi
            }
            crossOutletEmployees = PosJsonParser.parseAttendance(res.data!!).first
            crossOutletSearched = true
            syncUiState()
        }
    }

    private fun showAttendanceActionDialog(emp: AttendanceEmployee) {
        val isClockOut = emp.activeAttendance != null
        if (!isClockOut && attendanceShifts.isEmpty()) {
            showToast("Tidak ada shift absensi yang aktif untuk hari ini.")
            return
        }

        var selectedShift = attendanceShifts.firstOrNull()
        var empPin = ""
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        if (!isClockOut && selectedShift != null) {
            lateinit var shiftBtn: Button
            shiftBtn = PosUiKit.outlineButton(this, "Shift: ${selectedShift!!.name} (${selectedShift!!.startTime}-${selectedShift!!.endTime}) \u25BE") {
                AlertDialog.Builder(this)
                    .setTitle("Pilih Shift Kerja")
                    .setItems(attendanceShifts.map { "${it.name} (${it.startTime} - ${it.endTime})" }.toTypedArray()) { _, which ->
                        selectedShift = attendanceShifts[which]
                        shiftBtn.text = "Shift: ${selectedShift!!.name} (${selectedShift!!.startTime}-${selectedShift!!.endTime}) \u25BE"
                    }
                    .show()
            }
            box.addView(shiftBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }

        val pinView = TextView(this).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(PosUiKit.COLOR_TEXT_DARK)
            background = PosUiKit.roundedDrawable(PosUiKit.COLOR_BG_LIGHT, 10, this@MainActivity, PosUiKit.COLOR_BORDER)
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        fun refreshDots() {
            pinView.text = ("\u25CF ".repeat(empPin.length) + "\u25CB ".repeat(6 - empPin.length)).trim()
        }
        refreshDots()
        box.addView(pinView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        box.addView(PosUiKit.numericPinPad(
            this,
            darkMode = false,
            onDigit = { d ->
                if (empPin.length < 6) {
                    empPin += d
                    refreshDots()
                }
            },
            onClear = { empPin = ""; refreshDots() },
            onBackspace = { if (empPin.isNotEmpty()) { empPin = empPin.dropLast(1); refreshDots() } }
        ))

        AlertDialog.Builder(this)
            .setTitle("${if (isClockOut) "Clock-Out" else "Clock-In"}: ${emp.name}")
            .setView(box)
            .setPositiveButton(if (isClockOut) "Konfirmasi Clock-Out" else "Konfirmasi Clock-In") { _, _ ->
                if (empPin.length != 6) {
                    showToast("Masukkan 6 digit PIN karyawan.")
                    return@setPositiveButton
                }
                val body = JSONObject().put("employee_id", emp.id).put("pin", empPin)
                val endpoint = if (isClockOut) {
                    "/attendance/clock-out"
                } else {
                    body.put("shift_id", selectedShift!!.id)
                    "/attendance/clock-in"
                }
                runApi("Memproses absensi...", {
                    api.post(endpoint, body)
                }) { res ->
                    if (!res.ok) {
                        showToast(res.errorMessage ?: "Absensi gagal.")
                    } else {
                        showToast(res.message ?: "Absensi berhasil.")
                        fetchAttendanceData()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ==================== SHARED DIALOGS & HELPERS ====================

    private fun showVoidTokenPrompt(title: String, subtitle: String, onSubmit: (String, String) -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        box.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            setTextColor(PosUiKit.COLOR_TEXT_MUTED)
            setPadding(0, 0, 0, dp(10))
        })
        val (tokBox, tokInput) = PosUiKit.labeledInput(this, "Token Void (6 digit)", "6 digit angka", "", InputType.TYPE_CLASS_NUMBER)
        val (rsBox, rsInput) = PosUiKit.labeledInput(this, "Alasan Pembatalan", "Minimal 3 karakter", "")
        box.addView(tokBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(rsBox)

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Konfirmasi") { _, _ ->
                val tok = tokInput.text.toString().trim()
                val rs = rsInput.text.toString().trim()
                if (tok.isEmpty() || rs.length < 3) {
                    showToast("Token dan alasan (min. 3 karakter) wajib diisi.")
                    return@setPositiveButton
                }
                onSubmit(tok, rs)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun pickDate(currentIso: String, onPicked: (String) -> Unit) {
        val cal = Calendar.getInstance()
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.parse(currentIso)?.let { cal.time = it }
        } catch (_: Exception) {}

        DatePickerDialog(
            this,
            { _, year, month, day ->
                val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                onPicked(formatted)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showToast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    // ==================== PRINTER & SERVER DIALOG + BLUETOOTH PRINTING ====================

    private fun showPrinterAndServerDialog() {
        printerDialog?.dismiss()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(12))
            setBackgroundColor(PosUiKit.COLOR_SURFACE)
        }
        container.addView(TextView(this).apply {
            text = "Pengaturan Printer Thermal & Server"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF111827.toInt())
        })
        container.addView(TextView(this).apply {
            text = "Pairing printer Bluetooth di Pengaturan Android, lalu pilih di bawah."
            textSize = 13f
            setTextColor(0xFF4B5563.toInt())
            setPadding(0, dp(4), 0, dp(12))
        })

        dialogCustomerStatus = roleSection(container, "customer", "Struk")

        dialogLastStatus = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF374151.toInt())
            setPadding(0, dp(12), 0, dp(6))
        }
        container.addView(dialogLastStatus)

        dialogServerStatus = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF6B7280.toInt())
            setPadding(0, 0, 0, dp(10))
        }
        container.addView(dialogServerStatus)

        container.addView(dialogActionButton("Sinkron Ulang Data Server", 0xFFF3F4F6.toInt(), 0xFF111827.toInt()) {
            printerDialog?.dismiss()
            loadBootstrap()
        })

        container.addView(dialogActionButton("Cek Pembaruan Aplikasi (v${BuildConfig.VERSION_NAME})", 0xFFF3F4F6.toInt(), 0xFF111827.toInt()) {
            printerDialog?.dismiss()
            checkForUpdate(manual = true)
        })

        container.addView(dialogActionButton("Pengaturan Server (Teknisi)", PosUiKit.COLOR_AMBER_SOFT, 0xFF92400E.toInt()) {
            showServerConfigDialog()
        })

        updateStatusViews()

        val scroll = ScrollView(this).apply { addView(container) }
        printerDialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setNegativeButton("Tutup", null)
            .create()
        printerDialog?.show()
    }

    private fun roleSection(root: LinearLayout, role: String, label: String): TextView {
        val status = TextView(this).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF111827.toInt())
            setPadding(0, dp(10), 0, dp(6))
        }
        root.addView(status)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val pickBtn = dialogActionButton("Pilih $label", 0xFF0F766E.toInt(), 0xFFFFFFFF.toInt()) { showPrinterPicker(role) }
        val testBtn = dialogActionButton("Test", 0xFFE5E7EB.toInt(), 0xFF111827.toInt()) { executeJobs(listOf(testJob(role))) }
        val clearBtn = dialogActionButton("Hapus", PosUiKit.COLOR_RED_SOFT, 0xFF991B1B.toInt()) {
            val old = storage.getPrinter(role)
            storage.clearPrinter(role)
            if (old != null && !isPrinterAddressStillConfigured(old.address)) {
                bluetoothPrinter.disconnect(old.address)
            }
            showBannerMessage("Printer $label dihapus.", isError = false, autoHide = true)
            updateStatusViews()
        }

        row.addView(pickBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginEnd = dp(6) })
        row.addView(testBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        row.addView(clearBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row)
        return status
    }

    private fun dialogActionButton(label: String, bgColor: Int, textColor: Int, onClick: () -> Unit): Button {
        return PosUiKit.primaryButton(this, label, bgColor, textColor, onClick).apply {
            textSize = 12f
            minHeight = dp(38)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
    }

    private fun showServerConfigDialog() {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(4))
        }
        wrapper.addView(TextView(this).apply {
            text = "Masukkan domain atau IP server Laravel POS (contoh: https://ransapos.web.id atau http://192.168.1.10)."
            textSize = 13f
            setTextColor(0xFF4B5563.toInt())
            setPadding(0, 0, 0, dp(10))
        })
        val input = EditText(this).apply {
            setText(storage.getServerUrl())
            hint = PosConfig.DEFAULT_SERVER_URL
            setSingleLine(true)
        }
        wrapper.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Pengaturan Server POS")
            .setView(wrapper)
            .setPositiveButton("Simpan & Hubungkan") { _, _ ->
                storage.saveServerUrl(input.text.toString())
                storage.saveAuthToken(null)
                storage.saveDeviceToken(null)
                currentUser = null
                catalog = null
                printerDialog?.dismiss()
                loadBootstrap()
            }
            .setNeutralButton("Reset Default") { _, _ ->
                storage.resetServerUrl()
                storage.saveAuthToken(null)
                storage.saveDeviceToken(null)
                currentUser = null
                catalog = null
                printerDialog?.dismiss()
                loadBootstrap()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun updateStatusViews() {
        val customer = storage.getPrinter("customer")
        dialogCustomerStatus?.text = if (customer == null) "Printer struk: belum dipilih" else "Printer struk: ${customer.name} (${customer.address})"
        dialogLastStatus?.text = "Terakhir print: ${storage.getLastStatus() ?: "-"}"
        dialogServerStatus?.text = "Server POS: ${storage.getServerUrl()}"
        syncUiState()
    }

    private fun requestBluetoothPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BLUETOOTH_CONNECT)
        }
    }

    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BLUETOOTH_CONNECT) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                val jobs = pendingJobs
                pendingJobs = null
                if (jobs != null) executeJobs(jobs)
            } else {
                showBannerMessage("Izin Bluetooth belum diberikan.", isError = true, autoHide = false)
            }
        }
    }

    private fun showPrinterPicker(role: String) {
        if (!bluetoothPrinter.hasBluetoothPermission()) {
            requestBluetoothPermissionIfNeeded()
            showBannerMessage("Berikan izin Bluetooth lalu pilih printer.", isError = true, autoHide = true)
            return
        }
        val devices = bluetoothPrinter.getPairedDevices()
        if (devices.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Printer Tidak Ditemukan")
                .setMessage("Belum ada printer ter-pairing. Buka Pengaturan Bluetooth Android, pasangkan printer thermal Anda, lalu coba lagi.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val labels = devices.map { "${it.safeName()}\n${it.address}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih Printer Struk")
            .setItems(labels) { _, which ->
                val device = devices[which]
                val old = storage.getPrinter(role)
                storage.savePrinter(role, device.safeName(), device.address)
                if (old != null && !old.address.equals(device.address, ignoreCase = true) && !isPrinterAddressStillConfigured(old.address)) {
                    bluetoothPrinter.disconnect(old.address)
                }
                warmupConfiguredPrinters()
                showBannerMessage("Printer struk disimpan.", isError = false, autoHide = true)
                updateStatusViews()
                val waiting = pendingJobs
                if (waiting != null && waiting.all { storage.getPrinter(it.role) != null }) {
                    pendingJobs = null
                    executeJobs(waiting)
                }
            }
            .show()
    }

    private fun warmupConfiguredPrinters() {
        if (!bluetoothPrinter.hasBluetoothPermission()) return
        storage.getPrinter("customer")?.let { bluetoothPrinter.warmup(listOf(it.address)) }
    }

    private fun isPrinterAddressStillConfigured(address: String): Boolean {
        return storage.getPrinter("customer")?.address.equals(address, ignoreCase = true)
    }

    private fun printReceipt(base64: String?, jobId: String, promptIfPrinterMissing: Boolean = true) {
        val bytes = try {
            Base64.decode(base64.orEmpty(), Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            ByteArray(0)
        }
        if (bytes.isEmpty()) {
            showToast("Data struk kosong. Coba cetak ulang dari Riwayat.")
            return
        }
        executeJobs(listOf(PrintJob("customer", jobId, bytes)), promptIfPrinterMissing)
    }

    private fun testJob(role: String): PrintJob {
        val bytes = "\u001B@\u001Ba\u0001GANXIE POS\nTES PRINTER\n\u001Ba\u0000\n\n\n".toByteArray(Charsets.US_ASCII)
        return PrintJob(role, "TEST-$role", bytes)
    }

    private fun executeJobs(
        jobs: List<PrintJob>,
        promptIfPrinterMissing: Boolean = true
    ) {
        if (jobs.isEmpty() || printing) return
        val activeJobs = if (promptIfPrinterMissing) {
            jobs
        } else {
            jobs.filter { storage.getPrinter(it.role) != null }
        }
        if (activeJobs.isEmpty()) return

        val destinations = activeJobs.map { job -> job to storage.getPrinter(job.role) }
        val missing = destinations.filter { it.second == null }.map { it.first.role }
        if (missing.isNotEmpty()) {
            pendingJobs = activeJobs
            showBannerMessage("Pilih printer struk dahulu.", isError = true, autoHide = false)
            if (printerDialog?.isShowing != true) showPrinterAndServerDialog()
            return
        }
        if (!bluetoothPrinter.hasBluetoothPermission()) {
            pendingJobs = activeJobs
            requestBluetoothPermissionIfNeeded()
            return
        }

        printing = true
        failedJobs = emptyList()
        uiState.bannerShowRetry = false
        val states = activeJobs.associate { it.role to "Struk: menghubungkan..." }.toMutableMap()
        showBannerMessage(states.values.joinToString("\n"), isError = false, autoHide = false)

        val tasks = destinations.map { (job, printer) ->
            PrinterTask(job.role, job.jobId, printer!!.address, job.bytes)
        }

        printExecutor.execute {
            val results = PrintBatchRunner().run(
                tasks,
                send = { bluetoothPrinter.print(it.address, it.bytes) },
                onCompleted = { result ->
                    runOnUiThread {
                        states[result.task.role] = resultLabel(result)
                        showBannerMessage(states.values.joinToString("\n"), isError = false, autoHide = false)
                    }
                }
            )
            val failures = results.filter { it.error != null }.map { result -> activeJobs.first { it.role == result.task.role } }
            runOnUiThread {
                printing = false
                failedJobs = failures
                val hasFailures = failures.isNotEmpty()
                uiState.bannerShowRetry = hasFailures
                val status = results.joinToString("; ") { resultLabel(it) }
                storage.saveLastStatus(status)
                showBannerMessage(status, isError = hasFailures, autoHide = !hasFailures)
                updateStatusViews()
            }
        }
    }

    private fun showBannerMessage(text: String, isError: Boolean, autoHide: Boolean) {
        mainHandler.removeCallbacks(hideBannerRunnable)
        uiState.bannerText = text
        uiState.bannerIsError = isError
        uiState.bannerVisible = true
        if (autoHide) mainHandler.postDelayed(hideBannerRunnable, AUTO_HIDE_BANNER_DELAY_MS)
    }

    private fun hideBanner() {
        mainHandler.removeCallbacks(hideBannerRunnable)
        uiState.bannerVisible = false
    }

    private val hideBannerRunnable = Runnable {
        if (!printing && failedJobs.isEmpty()) uiState.bannerVisible = false
    }

    // ==================== PEMBARUAN APLIKASI ====================

    /** Pemasangan menutup aplikasi, jadi jangan menawarkan saat ada pesanan, struk, atau tutup shift berjalan. */
    private fun isBusyForUpdate(): Boolean =
        cartItems.isNotEmpty() || printing || failedJobs.isNotEmpty() || pendingJobs != null ||
            uiState.loadingVisible || uiState.showCloseShiftModal

    /** Dicek saat aplikasi dibuka, lalu berkala selama layar kasir menyala. */
    private fun checkForUpdate(manual: Boolean) {
        mainHandler.removeCallbacks(updateTick)
        mainHandler.postDelayed(updateTick, UPDATE_CHECK_INTERVAL_MS)
        if (updateDialog?.isShowing == true) return
        if (!manual && System.currentTimeMillis() < updateSnoozedUntil) return

        if (manual) setLoading(true, "Memeriksa pembaruan...")
        networkExecutor.execute {
            val result = api.get("/app-version")
            val update = AppRelease.parse(result.data)
                ?.takeIf { it.isUpdateFor(BuildConfig.APPLICATION_ID, BuildConfig.VERSION_CODE) }
            runOnUiThread {
                if (manual) setLoading(false)
                when {
                    isFinishing || isDestroyed -> Unit
                    update == null -> if (manual) {
                        showToast(if (result.ok) "Aplikasi sudah versi terbaru." else result.errorMessage ?: "Gagal memeriksa pembaruan.")
                    }
                    isBusyForUpdate() -> if (manual) {
                        showToast("Versi ${update.versionName} tersedia. Selesaikan pesanan dan cetakan dulu.")
                    } else {
                        mainHandler.removeCallbacks(updateTick)
                        mainHandler.postDelayed(updateTick, if (uiState.loadingVisible) UPDATE_LOADING_RETRY_MS else UPDATE_BUSY_RETRY_MS)
                    }
                    updateDialog?.isShowing != true -> offerUpdate(update)
                }
            }
        }
    }

    private fun offerUpdate(release: AppRelease) {
        val message = buildString {
            append("Versi ${release.versionName} (${release.sizeLabel}) siap dipasang. Versi di tablet ini: ${BuildConfig.VERSION_NAME}.")
            if (release.notes.isNotEmpty()) append("\n\nYang baru:\n${release.notes}")
            append("\n\nAplikasi akan tertutup sebentar. Data dan shift tetap aman.")
        }
        updateDialog = AlertDialog.Builder(this)
            .setTitle("Pembaruan Ganxie POS")
            .setMessage(message)
            .setPositiveButton("Perbarui Sekarang") { _, _ -> startUpdate(release) }
            .setNegativeButton("Nanti") { _, _ -> snoozeUpdate() }
            .setOnCancelListener { snoozeUpdate() }
            .show()
    }

    private fun snoozeUpdate() {
        updateSnoozedUntil = System.currentTimeMillis() + UPDATE_SNOOZE_MS
    }

    private fun startUpdate(release: AppRelease) {
        if (isBusyForUpdate()) {
            showToast("Selesaikan pesanan dan cetakan dulu.")
            return
        }
        snoozeUpdate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ApkUpdater.canInstall(this)) {
            updateDialog = AlertDialog.Builder(this)
                .setTitle("Izin Memasang Pembaruan")
                .setMessage("Aktifkan \"Izinkan dari sumber ini\" untuk Ganxie POS, lalu tekan kembali. Cukup sekali saja.")
                .setPositiveButton("Buka Pengaturan") { _, _ ->
                    updateAwaitingPermission = release
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    } catch (_: android.content.ActivityNotFoundException) {
                        updateAwaitingPermission = null
                        showToast("Buka Pengaturan Android, lalu izinkan Ganxie POS memasang aplikasi.")
                    }
                }
                .setNegativeButton("Nanti", null)
                .show()
            return
        }

        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val progress = AlertDialog.Builder(this)
            .setTitle("Mengunduh Pembaruan")
            .setMessage("Menyiapkan...")
            .setCancelable(false)
            .setNegativeButton("Batal") { _, _ -> cancelled.set(true) }
            .show()
        updateDialog = progress
        networkExecutor.execute {
            val error = try {
                ApkUpdater.downloadAndInstall(applicationContext, storage.getServerUrl(), release, cancelled::get) { percent ->
                    runOnUiThread { progress.setMessage("$percent% dari ${release.sizeLabel}") }
                }
                null
            } catch (e: UpdateException) {
                e.message
            } catch (_: Exception) {
                "Pembaruan gagal dipasang. Coba lagi."
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                progress.dismiss()
                if (error != null && !cancelled.get()) showToast(error)
            }
        }
    }

    // ==================== COMPOSE STATE BRIDGE ====================

    private fun syncUiState() {
        uiState.serverUrl = storage.getServerUrl()
        uiState.customerPrinterName = storage.getPrinter("customer")?.name

        uiState.bootstrapData = bootstrapData
        uiState.currentUser = currentUser
        uiState.catalog = catalog
        uiState.activeTab = activeTab
        uiState.authUseEmailMode = authUseEmailMode
        uiState.selectedPinUserId = selectedPinUserId
        uiState.pinBuffer = pinBuffer

        uiState.selectedSalesType = selectedSalesType
        uiState.selectedCategoryId = selectedCategoryId
        uiState.productSearchQuery = productSearchQuery
        uiState.cartItems.clear()
        uiState.cartItems.addAll(cartItems)
        uiState.customerName = customerName
        uiState.selectedCustomer = selectedCustomer
        uiState.selectedPromotion = selectedPromotion
        uiState.appliedVoucher = appliedVoucher
        uiState.manualDiscountType = manualDiscountType
        uiState.manualDiscountValue = manualDiscountValue
        uiState.manualDiscountReason = manualDiscountReason
        uiState.cartCalc = calculateCurrentCart()

        uiState.historyDateFrom = historyDateFrom
        uiState.historyDateTo = historyDateTo
        uiState.historySearchQuery = historySearchQuery
        uiState.historySummary = historySummary
        uiState.historySales = historySales

        val expJson = expensesData
        uiState.drawerExpenses = if (expJson != null) PosJsonParser.parseLedger(expJson.optJSONArray("ledger")) else emptyList()
        uiState.closeShiftContextData = closeShiftContextData
        uiState.packagingAdjustmentItems = packagingAdjustmentItems
        uiState.packagingAdjustments = packagingAdjustments
        uiState.packagingAdjustmentReasons = packagingAdjustmentReasons
        uiState.packagingAdjustmentsLoading = packagingAdjustmentsLoading
        uiState.packagingAdjustmentsError = packagingAdjustmentsError
        uiState.packagingFormResetKey = packagingFormResetKey
        uiState.attendanceEmployees = attendanceEmployees
        uiState.attendanceShifts = attendanceShifts
        uiState.attendanceSearchQuery = attendanceSearchQuery
        uiState.crossOutletEmployees = crossOutletEmployees
        uiState.crossOutletSearched = crossOutletSearched
        uiState.crossOutletFailed = crossOutletFailed
    }

    private fun showOpenShiftDialog() {
        val operatorId = currentUser?.id ?: return
        runApi("Mengambil saldo dari closing terakhir...", { api.get("/bootstrap") }) { result ->
            if (currentUser?.id != operatorId || isFinishing || isDestroyed) return@runApi
            val fresh = result.data?.let { PosJsonParser.parseBootstrap(it) }
            val catData = fresh?.posData
            if (!result.ok || fresh?.authenticated != true || fresh.user?.id != operatorId || catData == null) {
                showToast(result.errorMessage ?: "Saldo awal gagal dimuat. Silakan coba lagi.")
                return@runApi
            }
            catalog = catData
            if (catData.activeSession != null) {
                fetchShiftData()
                return@runApi
            }
            renderOpeningForm(catData)
        }
    }

    private fun renderOpeningForm(catData: PosCatalogData) {
        val scroll = ScrollView(this)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        val suggested = catData.suggestedOpening
        if (suggested != null) {
            card.addView(TextView(this).apply {
                text = "Modal disisakan shift sebelumnya: ${PosUiKit.formatRupiah(suggested)}" +
                    if (catData.canOverrideOpening) "" else ". Terkunci, minta supervisor bila harus diubah."
                textSize = 13f
                setTextColor(PosUiKit.COLOR_EMERALD)
                setPadding(0, 0, 0, dp(10))
            })
        }
        val (openBalBox, openBalInput) = PosUiKit.labeledInput(
            this, "Modal Awal Laci (Rp)", "0",
            suggested?.toLong()?.toString() ?: "0", InputType.TYPE_CLASS_NUMBER
        )
        PosUiKit.attachRupiahMask(openBalInput)
        val locked = !catData.canOverrideOpening
        if (locked) {
            // Server tetap menolak angka lain; ini hanya supaya kasir tidak mencoba.
            openBalInput.isEnabled = false
            openBalInput.setTextColor(PosUiKit.COLOR_TEXT_MUTED)
        }
        val (reasonBox, reasonInput) = PosUiKit.labeledInput(
            this, "Alasan Ubah Modal (Wajib jika berbeda)", "Contoh: Tambah uang kembalian", ""
        )
        val (notesBox, notesInput) = PosUiKit.labeledInput(this, "Catatan Shift (Opsional)", "", "")

        card.addView(openBalBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        if (suggested != null && !locked) {
            card.addView(reasonBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
        card.addView(notesBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val pkgWidgets = buildOpeningPackagingSection(card, catData)
        scroll.addView(card)

        AlertDialog.Builder(this)
            .setTitle("Buka Shift Kasir Baru")
            .setView(scroll)
            .setPositiveButton("Buka Shift Sekarang") { _, _ ->
                val outletId = catData.outlet?.id ?: currentUser?.outletId ?: 0
                val bal = if (locked && suggested != null) suggested else PosUiKit.parseMaskedAmount(openBalInput.text.toString())
                val body = JSONObject()
                    .put("outlet_id", outletId)
                    .put("opening_balance", bal)
                    .put("opening_override_reason", reasonInput.text.toString().trim())
                    .put("notes", notesInput.text.toString().trim())
                attachOpeningPackagingPayload(body, pkgWidgets)

                runApi("Membuka shift...", {
                    api.post("/sessions/open", body)
                }) { res ->
                    if (!res.ok || res.data == null) {
                        showToast(res.errorMessage ?: "Gagal membuka shift.")
                        return@runApi
                    }
                    val opened = PosJsonParser.parseSession(res.data!!)
                    catalog = catalog?.copy(activeSession = opened)
                    showToast(res.message ?: "Shift dibuka.")
                    fetchShiftData()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private val composeActions = object : PosUiActions {
        override fun onRetryBootstrap() { loadBootstrap() }
        override fun onOpenPrinterSettings() { showPrinterAndServerDialog() }
        override fun onOpenDevicePairing() { showDevicePairingDialog() }
        override fun onSelectPinUser(userId: Int) {
            selectedPinUserId = userId
            pinBuffer = ""
            syncUiState()
        }
        override fun onPinDigit(digit: String) {
            if (pinBuffer.length < 6) {
                pinBuffer += digit
                syncUiState()
                if (pinBuffer.length == 6) submitPinLogin()
            }
        }
        override fun onPinClear() { pinBuffer = ""; syncUiState() }
        override fun onPinBackspace() { if (pinBuffer.isNotEmpty()) pinBuffer = pinBuffer.dropLast(1); syncUiState() }
        override fun onToggleAuthMode(useEmail: Boolean) { authUseEmailMode = useEmail; syncUiState() }
        override fun onSubmitEmailLogin(email: String, password: String, pairingCode: String) {
            if (email.isEmpty() || password.isEmpty()) {
                showToast("Email dan password wajib diisi.")
                return
            }
            submitEmailLogin(email, password, pairingCode)
        }
        override fun onLogout() { performLogout() }
        override fun onSwitchTab(tabId: Int) { switchTab(tabId) }
        override fun onDismissBanner() { hideBanner() }
        override fun onRetryFailedPrint() { if (failedJobs.isNotEmpty()) executeJobs(failedJobs) }

        override fun onSearchProduct(query: String) { productSearchQuery = query; syncUiState() }
        override fun onSelectSalesType(salesTypeKey: String) {
            selectedSalesType = salesTypeKey
            for (i in cartItems.indices) {
                val item = cartItems[i]
                cartItems[i] = item.copy(unitPrice = item.product.priceFor(selectedSalesType))
            }
            syncUiState()
        }
        override fun onSelectCategory(categoryId: Int?) { selectedCategoryId = categoryId; syncUiState() }
        override fun onAddProduct(productId: Int) {
            val product = catalog?.products?.firstOrNull { it.id == productId } ?: return
            addProductToCart(product)
        }
        override fun onIncrementCart(index: Int) {
            if (index !in cartItems.indices) return
            val item = cartItems[index]
            cartItems[index] = item.copy(quantity = item.quantity + 1.0)
            syncUiState()
        }
        override fun onDecrementCart(index: Int) {
            if (index !in cartItems.indices) return
            val item = cartItems[index]
            if (item.quantity > 1.0) cartItems[index] = item.copy(quantity = item.quantity - 1.0)
            else cartItems.removeAt(index)
            syncUiState()
        }
        override fun onOpenCartItemDetail(index: Int) { showCartItemDetailDialog(index) }
        override fun onCustomerNameChange(name: String) { customerName = name; syncUiState() }
        override fun onPickMember() { showCustomerPickerDialog() }
        override fun onClearMember() { selectedCustomer = null; syncUiState() }
        override fun onPickPromotion() { showPromotionPickerDialog() }
        override fun onClearPromotion() { selectedPromotion = null; syncUiState() }
        override fun onPickVoucher() { showVoucherPickerDialog() }
        override fun onClearVoucher() { appliedVoucher = null; syncUiState() }
        override fun onOpenManualDiscount() { showManualDiscountDialog() }
        override fun onClearManualDiscount() {
            manualDiscountType = "none"
            manualDiscountValue = 0.0
            manualDiscountToken = ""
            manualDiscountReason = ""
            syncUiState()
        }
        override fun onOpenCheckout() { showCheckoutDialog() }
        override fun onDismissCheckout() { uiState.showCheckoutModal = false }
        override fun onSubmitCheckout(
            paymentLines: List<Pair<Int, Triple<Double, Double, String>>>,
            printCustomer: Boolean
        ) {
            val methods = catalog?.paymentMethods.orEmpty()
            val mapped = paymentLines.map { (methodId, triple) ->
                val (amount, tendered, ref) = triple
                val m = methods.firstOrNull { it.id == methodId }
                val isCash = m?.isCash == true
                val change = if (isCash) max(0.0, tendered - amount) else 0.0
                PaymentLine(
                    paymentMethodId = methodId,
                    methodName = m?.name ?: "Bayar",
                    methodCode = m?.code ?: "CASH",
                    amount = amount,
                    tenderedAmount = if (isCash) tendered else null,
                    changeAmount = change,
                    referenceNumber = ref
                )
            }
            submitSaleToServer(mapped, printCustomer)
        }
        override fun onReprintOrderSuccess(data: OrderSuccessUiData) {
            printReceipt(data.customerEscposBase64, data.saleId.toString())
        }
        override fun onCloseOrderSuccess() { uiState.orderSuccessData = null }

        override fun onPickHistoryDateFrom() { pickDate(historyDateFrom) { picked -> historyDateFrom = picked; fetchSalesHistory() } }
        override fun onPickHistoryDateTo() { pickDate(historyDateTo) { picked -> historyDateTo = picked; fetchSalesHistory() } }
        override fun onHistorySearch(query: String) {
            historySearchQuery = query
            historyGeneration++
            uiState.historySearchQuery = query
            uiState.historyLoading = true
            uiState.historyFailed = false
            uiState.historyCursor = ""
            mainHandler.removeCallbacks(searchHistory)
            mainHandler.postDelayed(searchHistory, 400)
        }
        override fun onLoadHistoryPage() {
            if (!uiState.historyLoading && (uiState.historyFailed || uiState.historyCursor.isNotEmpty())) {
                fetchSalesHistory(uiState.historyCursor)
            }
        }
        override fun onPrintThermalRecap() { printThermalRecap() }
        override fun onReprintSaleReceipt(sale: SaleHistoryItem) { reprintSale(sale.id) }
        override fun onVoidSale(sale: SaleHistoryItem) {
            showVoidTokenPrompt("Void Transaksi ${sale.invoiceNumber}", "Masukkan Token Void 6 digit & alasan pembatalan.") { token, reason ->
                val body = JSONObject().put("token", token).put("reason", reason)
                runApi("Membatalkan transaksi...", { api.post("/sales/${sale.id}/void", body) }) { res ->
                    if (!res.ok) showToast(res.errorMessage ?: "Gagal void transaksi.")
                    else { showToast("Transaksi berhasil di-void."); fetchSalesHistory(); shiftLoaded = false }
                }
            }
        }

        override fun onRefreshShift() { fetchShiftData() }
        override fun onOpenShiftDialog() { showOpenShiftDialog() }
        override fun onPrintInterimShift(sessionId: Int) { printShiftReport("/sessions/$sessionId/escpos") }
        override fun onPrintLastShift() { printShiftReport("/sessions/last-closed/escpos") }
        override fun onCloseShiftDialog() {
            openCloseShiftModal()
        }
        override fun onDismissCloseShiftModal() {
            uiState.showCloseShiftModal = false
        }
        override fun onSubmitCloseShift(
            sessionId: Int,
            actualBalance: Double,
            retainedBalance: Double,
            notes: String,
            packagingPhysical: Map<Int, Double>
        ) {
            submitCloseShift(sessionId, actualBalance, retainedBalance, notes, packagingPhysical)
        }
        override fun onAddCashExpense() {
            val expJson = expensesData
            if (expJson != null && expJson.optBoolean("enabled", false)) showCreateExpenseDialog(expJson)
            else showToast("Fitur pengeluaran kas tidak aktif pada outlet ini.")
        }
        override fun onAddCashIn() {
            val expJson = expensesData
            if (expJson != null && expJson.optBoolean("can_cash_in", false)) showCreateCashInDialog(expJson)
            else showToast("Anda tidak memiliki akses kas masuk laci.")
        }
        override fun onVoidDrawerExpense(item: DrawerExpenseItem) {
            val (rsBox, rsInput) = PosUiKit.labeledInput(this@MainActivity, "Alasan Pembatalan", "Wajib diisi")
            val wrap = LinearLayout(this@MainActivity).apply {
                setPadding(dp(20), dp(12), dp(20), dp(4))
                addView(rsBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Batalkan Catatan Kas")
                .setView(wrap)
                .setPositiveButton("Batalkan") { _, _ ->
                    val reason = rsInput.text.toString().trim()
                    if (reason.isEmpty()) { showToast("Alasan wajib diisi."); return@setPositiveButton }
                    runApi("Membatalkan...", { api.post("/expenses/${item.id}/void", JSONObject().put("void_reason", reason)) }) { res ->
                        if (!res.ok) showToast(res.errorMessage ?: "Gagal membatalkan.")
                        else { showToast(res.message ?: "Berhasil dibatalkan."); fetchShiftData() }
                    }
                }
                .setNegativeButton("Tutup", null)
                .show()
        }

        override fun onRefreshAttendance() { fetchAttendanceData() }
        override fun onAttendanceSearch(query: String) {
            attendanceSearchQuery = query
            restartCrossOutletSearch(400)
            syncUiState()
        }
        override fun onSearchOtherOutlets() {
            restartCrossOutletSearch(0)
            syncUiState()
        }
        override fun onClockIn(emp: AttendanceEmployee) { showAttendanceActionDialog(emp) }
        override fun onClockOut(emp: AttendanceEmployee) { showAttendanceActionDialog(emp) }

        override fun onRefreshPackagingAdjustments() { fetchPackagingAdjustments() }
        override fun onSubmitPackagingAdjustment(
            type: String,
            reason: String,
            note: String,
            items: Map<Int, Double>
        ) {
            submitPackagingAdjustment(type, reason, note, items)
        }
    }

    private fun openCloseShiftModal() {
        runApi("Memuat data tutup shift...", {
            api.get("/sessions/close-context")
        }) { res ->
            if (!res.ok || res.data == null) {
                showToast(res.errorMessage ?: "Gagal memuat data tutup shift.")
                return@runApi
            }
            val parsed = PosJsonParser.parseCloseShiftContext(
                res.data!!,
                fallbackDrawerEnabled = catalog?.drawerEnabled ?: false
            )
            if (parsed == null) {
                showToast("Tidak ada shift aktif untuk ditutup.")
                return@runApi
            }
            shiftCloseContext = res.data
            closeShiftContextData = parsed
            catalog = catalog?.copy(activeSession = parsed.session)
            uiState.showCloseShiftModal = true
            syncUiState()
        }
    }

    private fun submitCloseShift(
        sessionId: Int,
        actualBalance: Double,
        retainedBalance: Double,
        notes: String,
        packagingPhysical: Map<Int, Double>
    ) {
        val pkgObj = JSONObject()
        for ((id, qty) in packagingPhysical) {
            pkgObj.put(id.toString(), qty)
        }
        val body = JSONObject()
            .put("actual_balance", actualBalance)
            .put("retained_balance", retainedBalance)
            .put("notes", notes)
            .put("packaging_physical", pkgObj)

        runApi("Menutup shift...", {
            api.post("/sessions/$sessionId/close", body)
        }) { res ->
            if (!res.ok || res.data == null) {
                showToast(res.errorMessage ?: "Gagal menutup shift.")
                return@runApi
            }
            uiState.showCloseShiftModal = false
            closeShiftContextData = null
            packagingAdjustments = emptyList()
            catalog = catalog?.copy(activeSession = null)
            showToast(res.message ?: "Shift berhasil ditutup.")
            // Tanpa printer, cukup dilewati: bisa dicetak nanti lewat "Cetak Laporan Shift Terakhir".
            res.data?.stringOrNull("escpos_base64")?.let {
                printReceipt(it, "shift-$sessionId", promptIfPrinterMissing = false)
            }
            fetchShiftData()
        }
    }

    private fun resultLabel(result: PrinterResult): String {
        val seconds = String.format(Locale.US, "%.1f", result.elapsedMs / 1000.0)
        return if (result.error == null) "Struk: terkirim (${seconds} dtk)"
        else "Struk: gagal (${result.error.message ?: "koneksi printer"}, ${seconds} dtk)"
    }

    private fun BluetoothDevice.safeName(): String = try {
        name ?: "Bluetooth Printer"
    } catch (_: SecurityException) {
        "Bluetooth Printer"
    }

    private fun dp(value: Int): Int = PosUiKit.dp(this, value)

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private data class PrintJob(val role: String, val jobId: String, val bytes: ByteArray)

    companion object {
        private const val REQUEST_BLUETOOTH_CONNECT = 1001
        private const val MIN_CROSS_OUTLET_SEARCH = 3
        private const val AUTO_HIDE_BANNER_DELAY_MS = 2500L
        private const val UPDATE_CHECK_INTERVAL_MS = 30 * 60_000L
        private const val UPDATE_BUSY_RETRY_MS = 2 * 60_000L
        private const val UPDATE_LOADING_RETRY_MS = 5_000L
        private const val SPLASH_MIN_MS = 1_500L
        private const val UPDATE_SNOOZE_MS = 4 * 3_600_000L

        private const val TAB_CASHIER = 0
        private const val TAB_HISTORY = 2
        private const val TAB_SHIFT = 3
        private const val TAB_ATTENDANCE = 4
    }
}
