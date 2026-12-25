package id.ransapos.pos.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.ransapos.pos.AttendanceEmployee
import id.ransapos.pos.AttendanceShift
import id.ransapos.pos.BootstrapData
import id.ransapos.pos.CartCalculationResult
import id.ransapos.pos.CartItem
import id.ransapos.pos.CloseShiftContextData
import id.ransapos.pos.DrawerExpenseItem
import id.ransapos.pos.PackagingAdjustmentItem
import id.ransapos.pos.PosCatalogData
import id.ransapos.pos.PosCustomer
import id.ransapos.pos.PosPackagingItem
import id.ransapos.pos.PosPromotion
import id.ransapos.pos.PosUser
import id.ransapos.pos.PosVoucher
import id.ransapos.pos.SaleHistoryItem
import id.ransapos.pos.SalesHistorySummary

enum class PosScreenMode {
    LOADING_INIT,
    CONNECTION_ERROR,
    AUTH,
    MAIN_POS
}

data class OrderSuccessUiData(
    val saleId: Int,
    val invoiceNumber: String,
    val recipient: String,
    val grandTotal: Double,
    val changeAmount: Double,
    val customerEscposBase64: String?
)

class PosUiStateHolder {
    var screenMode by mutableStateOf(PosScreenMode.LOADING_INIT)
    var connectionErrorMessage by mutableStateOf("")
    var serverUrl by mutableStateOf("")

    // Global overlays
    /** Penjualan shift berjalan untuk tab Shift & Kas. */
    var shiftSummary by mutableStateOf<CloseShiftContextData?>(null)

    var loadingVisible by mutableStateOf(false)
    var loadingLabel by mutableStateOf("Memuat...")
    var bannerVisible by mutableStateOf(false)
    var bannerText by mutableStateOf("")
    var bannerIsError by mutableStateOf(false)
    var bannerShowRetry by mutableStateOf(false)

    // Printer status
    var customerPrinterName by mutableStateOf<String?>(null)

    // Auth & Session
    var bootstrapData by mutableStateOf<BootstrapData?>(null)
    var currentUser by mutableStateOf<PosUser?>(null)
    var catalog by mutableStateOf<PosCatalogData?>(null)
    var activeTab by mutableIntStateOf(0)

    var authUseEmailMode by mutableStateOf(false)
    var selectedPinUserId by mutableStateOf<Int?>(null)
    var pinBuffer by mutableStateOf("")

    // Cashier
    var selectedSalesType by mutableStateOf("regular")
    var selectedCategoryId by mutableStateOf<Int?>(null)
    var productSearchQuery by mutableStateOf("")
    val cartItems = mutableStateListOf<CartItem>()
    var customerName by mutableStateOf("")
    var selectedCustomer by mutableStateOf<PosCustomer?>(null)
    var selectedPromotion by mutableStateOf<PosPromotion?>(null)
    var appliedVoucher by mutableStateOf<PosVoucher?>(null)
    var manualDiscountType by mutableStateOf("none")
    var manualDiscountValue by mutableDoubleStateOf(0.0)
    var manualDiscountReason by mutableStateOf("")
    var cartCalc by mutableStateOf(CartCalculationResult(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0))

    // Modals
    var showCheckoutModal by mutableStateOf(false)
    var orderSuccessData by mutableStateOf<OrderSuccessUiData?>(null)
    var closeShiftContextData by mutableStateOf<CloseShiftContextData?>(null)
    var showCloseShiftModal by mutableStateOf(false)

    // History
    var historyDateFrom by mutableStateOf("")
    var historyDateTo by mutableStateOf("")
    var historySearchQuery by mutableStateOf("")
    var historySummary by mutableStateOf(SalesHistorySummary(0, 0, 0.0, 0.0))
    var historySales by mutableStateOf<List<SaleHistoryItem>>(emptyList())
    var historyCursor by mutableStateOf("")
    var historyLoading by mutableStateOf(false)
    var historyFailed by mutableStateOf(false)

    // Shift & Drawer
    var drawerExpenses by mutableStateOf<List<DrawerExpenseItem>>(emptyList())
    var drawerExpenseTotalOut by mutableDoubleStateOf(0.0)
    var drawerExpenseTotalIn by mutableDoubleStateOf(0.0)

    // Packaging Adjustment
    var packagingAdjustmentItems by mutableStateOf<List<PosPackagingItem>>(emptyList())
    var packagingAdjustments by mutableStateOf<List<PackagingAdjustmentItem>>(emptyList())
    var packagingAdjustmentReasons by mutableStateOf<List<String>>(
        listOf("Tambahan dari gudang", "Rusak", "Hilang", "Dipakai event", "Lainnya")
    )
    var packagingAdjustmentsLoading by mutableStateOf(false)
    var packagingAdjustmentsError by mutableStateOf<String?>(null)
    var packagingFormResetKey by mutableIntStateOf(0)

    // Attendance
    var attendanceEmployees by mutableStateOf<List<AttendanceEmployee>>(emptyList())
    var attendanceShifts by mutableStateOf<List<AttendanceShift>>(emptyList())
    var attendanceSearchQuery by mutableStateOf("")
    var crossOutletEmployees by mutableStateOf<List<AttendanceEmployee>>(emptyList())
    var crossOutletSearched by mutableStateOf(false)
    var crossOutletFailed by mutableStateOf(false)
}

interface PosUiActions {
    fun onRetryBootstrap()
    fun onOpenPrinterSettings()
    fun onOpenDevicePairing()
    fun onSelectPinUser(userId: Int)
    fun onPinDigit(digit: String)
    fun onPinClear()
    fun onPinBackspace()
    fun onToggleAuthMode(useEmail: Boolean)
    fun onSubmitEmailLogin(email: String, password: String, pairingCode: String)
    fun onLogout()
    fun onSwitchTab(tabId: Int)
    fun onDismissBanner()
    fun onRetryFailedPrint()

    // Cashier
    fun onSearchProduct(query: String)
    fun onSelectSalesType(salesTypeKey: String)
    fun onSelectCategory(categoryId: Int?)
    fun onAddProduct(productId: Int)
    fun onIncrementCart(index: Int)
    fun onDecrementCart(index: Int)
    fun onOpenCartItemDetail(index: Int)
    fun onCustomerNameChange(name: String)
    fun onPickMember()
    fun onClearMember()
    fun onPickPromotion()
    fun onClearPromotion()
    fun onPickVoucher()
    fun onClearVoucher()
    fun onOpenManualDiscount()
    fun onClearManualDiscount()
    fun onOpenCheckout()
    fun onDismissCheckout()
    fun onSubmitCheckout(
        paymentLines: List<Pair<Int, Triple<Double, Double, String>>>, // methodId -> (amount, tendered, ref)
        printCustomer: Boolean
    )
    fun onReprintOrderSuccess(data: OrderSuccessUiData)
    fun onCloseOrderSuccess()

    // History
    fun onPickHistoryDateFrom()
    fun onPickHistoryDateTo()
    fun onHistorySearch(query: String)
    fun onLoadHistoryPage()
    fun onPrintThermalRecap()
    fun onReprintSaleReceipt(sale: SaleHistoryItem)
    fun onVoidSale(sale: SaleHistoryItem)

    // Shift & Drawer
    fun onRefreshShift()
    fun onOpenShiftDialog()
    fun onPrintInterimShift(sessionId: Int)
    fun onPrintLastShift()
    fun onCloseShiftDialog()
    fun onDismissCloseShiftModal()
    fun onSubmitCloseShift(
        sessionId: Int,
        actualBalance: Double,
        retainedBalance: Double,
        notes: String,
        packagingPhysical: Map<Int, Double>
    )
    fun onAddCashExpense()
    fun onAddCashIn()
    fun onVoidDrawerExpense(item: DrawerExpenseItem)

    // Packaging Adjustment
    fun onRefreshPackagingAdjustments()
    fun onSubmitPackagingAdjustment(
        type: String,
        reason: String,
        note: String,
        items: Map<Int, Double>
    )

    // Attendance
    fun onRefreshAttendance()
    fun onAttendanceSearch(query: String)
    fun onSearchOtherOutlets()
    fun onClockIn(emp: AttendanceEmployee)
    fun onClockOut(emp: AttendanceEmployee)
}
