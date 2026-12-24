package id.ransapos.pos

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class PinUser(
    val id: Int,
    val name: String,
    val role: String,
    val roleName: String
)

data class PosDeviceInfo(
    val id: Int,
    val name: String,
    val outletId: Int,
    val outletName: String?
)

data class PosUser(
    val id: Int,
    val name: String,
    val email: String,
    val outletId: Int,
    val outletName: String?,
    val role: String,
    val roleName: String
)

data class PosOutlet(
    val id: Int,
    val name: String,
    val code: String,
    val taxRate: Double,
    val serviceChargeRate: Double
)

data class PosCategory(
    val id: Int,
    val name: String
)

data class PosProduct(
    val id: Int,
    val sku: String,
    val name: String,
    val categoryId: Int,
    val description: String?,
    val sellingPrice: Double,
    val priceLevels: Map<String, Double>,
    val imageUrl: String? = null
) {
    fun priceFor(salesType: String): Double {
        return priceLevels[salesType] ?: priceLevels["regular"] ?: sellingPrice
    }
}

data class PosPaymentMethod(
    val id: Int,
    val code: String,
    val name: String,
    val isOnlineOnly: Boolean
) {
    val isCash: Boolean
        get() = code.equals("CASH", ignoreCase = true)
            || name.contains("cash", ignoreCase = true)
            || name.contains("tunai", ignoreCase = true)
}

data class PosSalesType(
    val key: String,
    val label: String
)

data class PosPromotionRule(
    val categoryId: Int,
    val discountPercent: Double
)

data class PosPromotion(
    val id: Int,
    val name: String,
    val code: String,
    val specialType: String?,
    val requiresConfirmation: Boolean,
    val rules: List<PosPromotionRule>
)

data class PosVoucher(
    val id: Int,
    val name: String,
    val code: String,
    val discountType: String,
    val discountValue: Double,
    val minPurchase: Double,
    val maxDiscountAmount: Double?
)

data class PosCustomer(
    val id: Int,
    val name: String,
    val customerCode: String?,
    val phone: String?,
    val loyaltyPoints: Int,
    val memberTier: String?
)

data class PosPackagingItem(
    val id: Int,
    val name: String,
    val unit: String
)

data class PackagingAdjustmentItem(
    val id: Int,
    val packagingItemId: Int,
    val packagingItemName: String,
    val unit: String,
    val type: String,
    val qty: Double,
    val reason: String,
    val note: String?,
    val status: String,
    val requestedByName: String?,
    val createdAt: String?
)

data class PosCashSession(
    val id: Int,
    val sessionNumber: String,
    val outletId: Int,
    val outletName: String?,
    val userId: Int,
    val userName: String?,
    val status: String,
    val openingBalance: Double,
    val expectedBalance: Double,
    val actualBalance: Double?,
    val difference: Double,
    val totalSales: Double,
    val totalCash: Double,
    val totalNonCash: Double,
    val totalCashExpense: Double,
    val totalNoncashExpense: Double,
    val totalCashIn: Double,
    val retainedBalance: Double?,
    val openedAt: String?,
    val closedAt: String?
)

data class CloseShiftPaymentStat(
    val name: String,
    val count: Int,
    val total: Double
)

/** Penjualan shift per jenis (Reguler, Go-Food, dll) beserta metode bayarnya. */
data class ShiftSalesTypeStat(
    val name: String,
    val count: Int,
    val total: Double,
    val payments: List<CloseShiftPaymentStat>
)

data class CloseShiftPendingClockOut(
    val id: Int,
    val userName: String,
    val clockIn: String?
)

data class CloseShiftDrawerRow(
    val id: Int,
    val description: String,
    val recipientName: String,
    val sourceLabel: String,
    val amount: Double
)

data class CloseShiftPackagingRow(
    val itemId: Int,
    val itemName: String,
    val unit: String,
    val openingQty: Double,
    val approvedIn: Double,
    val approvedOut: Double,
    val pendingIn: Double,
    val pendingOut: Double,
    val available: Double,
    val estimated: Double,
    val defaultPhysical: Double
)

data class CloseShiftUnmappedProduct(
    val productName: String,
    val qtySold: Double
)

data class CloseShiftContextData(
    val session: PosCashSession,
    val transactionsCount: Int,
    val paymentStats: List<CloseShiftPaymentStat>,
    val salesTypeStats: List<ShiftSalesTypeStat>,
    val drawerEnabled: Boolean,
    val differenceTolerance: Double,
    val drawerExpenses: List<CloseShiftDrawerRow>,
    val drawerCashIns: List<CloseShiftDrawerRow>,
    val packagingRows: List<CloseShiftPackagingRow>,
    val hasPendingPackaging: Boolean,
    val dimsumPiecesSold: Int,
    val unmappedProducts: List<CloseShiftUnmappedProduct>,
    val pendingClockOuts: List<CloseShiftPendingClockOut>
)

data class CartItem(
    val product: PosProduct,
    val quantity: Double,
    val unitPrice: Double,
    val notes: String = ""
) {
    val lineTotal: Double
        get() = quantity * unitPrice
}

data class PaymentLine(
    val paymentMethodId: Int,
    val methodName: String,
    val methodCode: String,
    val amount: Double,
    val tenderedAmount: Double? = null,
    val changeAmount: Double = 0.0,
    val referenceNumber: String = ""
)

data class SaleHistoryLineItem(
    val id: Int = 0,
    val productName: String,
    val quantity: Double,
    val unitPrice: Double,
    val subtotal: Double,
    val notes: String?
)

data class SaleHistoryPayment(
    val methodName: String,
    val amount: Double
)

data class SaleHistoryItem(
    val id: Int,
    val invoiceNumber: String,
    val customerName: String?,
    val salesType: String?,
    val status: String,
    val subtotal: Double,
    val discountAmount: Double,
    val taxAmount: Double,
    val serviceChargeAmount: Double,
    val totalAmount: Double,
    val createdAt: String?,
    val createdAtEpochMs: Long? = null,
    val items: List<SaleHistoryLineItem>,
    val payments: List<SaleHistoryPayment>
)

data class SalesHistorySummary(
    val transactions: Int,
    val voidTransactions: Int,
    val grossSales: Double,
    val avgTicket: Double,
    val serverNowEpochMs: Long? = null
)

data class AttendanceActiveInfo(
    val id: Int,
    val shiftId: Int,
    val shiftName: String?,
    val clockIn: String?,
    val status: String?,
    val lateMinutes: Int
)

data class AttendanceCompletedInfo(
    val id: Int,
    val shiftName: String?,
    val clockIn: String?,
    val clockOut: String?,
    val duration: String?
)

data class AttendanceEmployee(
    val id: Int,
    val name: String,
    val roleName: String,
    val outletName: String?,
    val isCrossOutlet: Boolean,
    val activeAttendance: AttendanceActiveInfo?,
    val completedAttendance: AttendanceCompletedInfo?
)

data class AttendanceShift(
    val id: Int,
    val name: String,
    val startTime: String,
    val endTime: String
)

data class DrawerExpenseItem(
    val id: Int,
    val direction: String,
    val paymentSource: String,
    val status: String,
    val amount: Double,
    val recipientName: String,
    val description: String,
    val coaName: String?,
    val sourceAccountName: String?,
    val createdBy: String?,
    val createdAt: String?,
    val voidReason: String?
)

data class SimpleOption(
    val id: Int,
    val code: String,
    val name: String,
    val extra: String = ""
)

data class KeyLabelOption(
    val key: String,
    val label: String
)

data class PosCatalogData(
    val categories: List<PosCategory>,
    val products: List<PosProduct>,
    val paymentMethods: List<PosPaymentMethod>,
    val priceLevels: List<PosSalesType>,
    val onlineSalesTypes: Set<String>,
    val salesTypePaymentMap: Map<String, Int>,
    val customers: List<PosCustomer>,
    val promotions: List<PosPromotion>,
    val vouchers: List<PosVoucher>,
    val outlet: PosOutlet?,
    val activeSession: PosCashSession?,
    val suggestedOpening: Double?,
    val canOverrideOpening: Boolean,
    val drawerEnabled: Boolean,
    val packagingItems: List<PosPackagingItem>,
    val packagingDefaults: Map<Int, Double>
)

data class BootstrapData(
    val device: PosDeviceInfo?,
    val deviceEnforced: Boolean,
    val pinUsers: List<PinUser>,
    val authenticated: Boolean,
    val user: PosUser?,
    val posData: PosCatalogData?
)

data class CartCalculationResult(
    val subtotal: Double,
    val itemDiscountsTotal: Double,
    val globalDiscount: Double,
    val taxBase: Double,
    val serviceCharge: Double,
    val taxAmount: Double,
    val grandTotal: Double
)

object PosCartCalculator {
    fun resolveUnitPrice(product: PosProduct, salesType: String): Double {
        return product.priceFor(salesType)
    }

    /** Pasang produk dan harga terbaru ke keranjang; produk yang sudah tidak dijual dibuang. */
    fun reprice(items: List<CartItem>, products: List<PosProduct>, salesType: String): List<CartItem> {
        val byId = products.associateBy { it.id }
        return items.mapNotNull { item ->
            byId[item.product.id]?.let { item.copy(product = it, unitPrice = it.priceFor(salesType)) }
        }
    }

    fun calculate(
        items: List<CartItem>,
        promotion: PosPromotion? = null,
        voucher: PosVoucher? = null,
        manualDiscountType: String = "none",
        manualDiscountValue: Double = 0.0,
        taxRate: Double = 0.0,
        serviceChargeRate: Double = 0.0
    ): CartCalculationResult {
        val ruleByCat = promotion?.rules?.associate { it.categoryId to it.discountPercent } ?: emptyMap()
        var subtotal = 0.0
        var itemDiscounts = 0.0

        for (item in items) {
            val baseAmount = item.quantity * item.unitPrice
            val promoRate = ruleByCat[item.product.categoryId] ?: 0.0
            val promoDiscount = if (promoRate > 0.0) round(baseAmount * (promoRate / 100.0) * 100.0) / 100.0 else 0.0
            val itemDisc = min(baseAmount, promoDiscount)
            itemDiscounts += itemDisc
            subtotal += (baseAmount - itemDisc)
        }

        var globalDiscount = 0.0
        if (voucher != null && subtotal >= voucher.minPurchase) {
            globalDiscount = if (voucher.discountType == "percentage") {
                val raw = subtotal * (voucher.discountValue / 100.0)
                if (voucher.maxDiscountAmount != null && voucher.maxDiscountAmount > 0.0) {
                    min(raw, voucher.maxDiscountAmount)
                } else {
                    raw
                }
            } else {
                voucher.discountValue
            }
        } else if (manualDiscountType == "percentage" && manualDiscountValue > 0.0) {
            globalDiscount = subtotal * (manualDiscountValue / 100.0)
        } else if (manualDiscountType == "fixed" && manualDiscountValue > 0.0) {
            globalDiscount = manualDiscountValue
        }

        globalDiscount = min(max(0.0, globalDiscount), subtotal)
        val taxBase = max(0.0, subtotal - globalDiscount)
        val serviceCharge = taxBase * (serviceChargeRate / 100.0)
        val taxableAmount = taxBase + serviceCharge
        val taxAmount = taxableAmount * (taxRate / 100.0)
        val grandTotal = round(taxableAmount + taxAmount)

        return CartCalculationResult(
            subtotal = subtotal,
            itemDiscountsTotal = itemDiscounts,
            globalDiscount = globalDiscount,
            taxBase = taxBase,
            serviceCharge = serviceCharge,
            taxAmount = taxAmount,
            grandTotal = grandTotal
        )
    }
}

object PosJsonParser {
    fun parseBootstrap(json: JSONObject): BootstrapData {
        val deviceObj = json.optJSONObject("device")
        val device = deviceObj?.let {
            PosDeviceInfo(
                id = it.getInt("id"),
                name = it.optString("name", "Android POS"),
                outletId = it.optInt("outlet_id", 0),
                outletName = it.optNullableString("outlet_name")
            )
        }

        val pinUsers = json.optJSONArray("pin_users").toList { obj ->
            PinUser(
                id = obj.getInt("id"),
                name = obj.getString("name"),
                role = obj.optString("role", "kasir"),
                roleName = obj.optString("role_name", "Kasir")
            )
        }

        val user = json.optJSONObject("user")?.let { parseUser(it) }
        val posData = json.optJSONObject("pos_data")?.let { parseCatalog(it) }

        return BootstrapData(
            device = device,
            deviceEnforced = json.optBoolean("device_enforced", false),
            pinUsers = pinUsers,
            authenticated = json.optBoolean("authenticated", false),
            user = user,
            posData = posData
        )
    }

    fun parseUser(obj: JSONObject): PosUser = PosUser(
        id = obj.getInt("id"),
        name = obj.getString("name"),
        email = obj.optString("email", ""),
        outletId = obj.optInt("outlet_id", 0),
        outletName = obj.optNullableString("outlet_name"),
        role = obj.optString("role", "kasir"),
        roleName = obj.optString("role_name", "Kasir")
    )

    fun parseSession(obj: JSONObject): PosCashSession = PosCashSession(
        id = obj.getInt("id"),
        sessionNumber = obj.getString("session_number"),
        outletId = obj.optInt("outlet_id", 0),
        outletName = obj.optNullableString("outlet_name"),
        userId = obj.optInt("user_id", 0),
        userName = obj.optNullableString("user_name"),
        status = obj.optString("status", "open"),
        openingBalance = obj.optDouble("opening_balance", 0.0),
        expectedBalance = obj.optDouble("expected_balance", 0.0),
        actualBalance = if (obj.isNull("actual_balance")) null else obj.optDouble("actual_balance", 0.0),
        difference = obj.optDouble("difference", 0.0),
        totalSales = obj.optDouble("total_sales", 0.0),
        totalCash = obj.optDouble("total_cash", 0.0),
        totalNonCash = obj.optDouble("total_non_cash", 0.0),
        totalCashExpense = obj.optDouble("total_cash_expense", 0.0),
        totalNoncashExpense = obj.optDouble("total_noncash_expense", 0.0),
        totalCashIn = obj.optDouble("total_cash_in", 0.0),
        retainedBalance = if (obj.isNull("retained_balance")) null else obj.optDouble("retained_balance", 0.0),
        openedAt = obj.optNullableString("opened_at"),
        closedAt = obj.optNullableString("closed_at")
    )

    fun parseCatalog(obj: JSONObject): PosCatalogData {
        val categories = obj.optJSONArray("categories").toList { c ->
            PosCategory(c.getInt("id"), c.getString("name"))
        }
        val products = obj.optJSONArray("products").toList { p ->
            val levelsObj = p.optJSONObject("price_levels")
            val levelsMap = mutableMapOf<String, Double>()
            if (levelsObj != null) {
                val keys = levelsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    levelsMap[k] = levelsObj.optDouble(k, 0.0)
                }
            }
            PosProduct(
                id = p.getInt("id"),
                sku = p.optString("sku", ""),
                name = p.getString("name"),
                categoryId = p.optInt("category_id", 0),
                description = p.optNullableString("description"),
                sellingPrice = p.optDouble("selling_price", 0.0),
                priceLevels = levelsMap,
                imageUrl = p.optNullableString("image_url")
            )
        }
        val paymentMethods = obj.optJSONArray("payment_methods").toList { m ->
            PosPaymentMethod(
                id = m.getInt("id"),
                code = m.optString("code", ""),
                name = m.getString("name"),
                isOnlineOnly = m.optBoolean("is_online_only", false)
            )
        }
        val priceLevels = obj.optJSONArray("price_levels").toList { st ->
            PosSalesType(st.getString("key"), st.getString("label"))
        }
        val onlineArr = obj.optJSONArray("online_sales_types")
        val onlineSet = mutableSetOf<String>()
        if (onlineArr != null) {
            for (i in 0 until onlineArr.length()) {
                onlineSet.add(onlineArr.getString(i))
            }
        }
        val stPayMapObj = obj.optJSONObject("sales_type_payment_map")
        val stPayMap = mutableMapOf<String, Int>()
        if (stPayMapObj != null) {
            val keys = stPayMapObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                stPayMap[k] = stPayMapObj.optInt(k, 0)
            }
        }
        val customers = obj.optJSONArray("customers").toList { c ->
            PosCustomer(
                id = c.getInt("id"),
                name = c.getString("name"),
                customerCode = c.optNullableString("customer_code"),
                phone = c.optNullableString("phone"),
                loyaltyPoints = c.optInt("loyalty_points", 0),
                memberTier = c.optNullableString("member_tier")
            )
        }
        val promotions = obj.optJSONArray("promotions").toList { pr ->
            val rules = pr.optJSONArray("rules").toList { r ->
                PosPromotionRule(r.getInt("category_id"), r.optDouble("discount_percent", 0.0))
            }
            PosPromotion(
                id = pr.getInt("id"),
                name = pr.getString("name"),
                code = pr.optString("code", ""),
                specialType = pr.optNullableString("special_type"),
                requiresConfirmation = pr.optBoolean("requires_confirmation", false),
                rules = rules
            )
        }
        val vouchers = obj.optJSONArray("vouchers").toList { v ->
            PosVoucher(
                id = v.getInt("id"),
                name = v.getString("name"),
                code = v.getString("code"),
                discountType = v.optString("discount_type", "fixed"),
                discountValue = v.optDouble("discount_value", 0.0),
                minPurchase = v.optDouble("min_purchase", 0.0),
                maxDiscountAmount = if (v.isNull("max_discount_amount")) null else v.optDouble("max_discount_amount", 0.0)
            )
        }
        val outlet = obj.optJSONObject("outlet")?.let { o ->
            PosOutlet(
                id = o.getInt("id"),
                name = o.getString("name"),
                code = o.optString("code", ""),
                taxRate = o.optDouble("tax_rate", 0.0),
                serviceChargeRate = o.optDouble("service_charge_rate", 0.0)
            )
        }
        val activeSession = obj.optJSONObject("active_session")?.let { parseSession(it) }
        val suggestedOpening = if (obj.isNull("suggested_opening")) null else obj.optDouble("suggested_opening", 0.0)
        val packagingItems = obj.optJSONArray("packaging_items").toList { item ->
            PosPackagingItem(item.getInt("id"), item.getString("name"), item.optString("unit", "pcs"))
        }
        val pkgDefaultsObj = obj.optJSONObject("packaging_defaults")
        val pkgDefaults = mutableMapOf<Int, Double>()
        if (pkgDefaultsObj != null) {
            val keys = pkgDefaultsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toIntOrNull()?.let { id -> pkgDefaults[id] = pkgDefaultsObj.optDouble(k, 0.0) }
            }
        }

        return PosCatalogData(
            categories = categories,
            products = products,
            paymentMethods = paymentMethods,
            priceLevels = priceLevels,
            onlineSalesTypes = onlineSet,
            salesTypePaymentMap = stPayMap,
            customers = customers,
            promotions = promotions,
            vouchers = vouchers,
            outlet = outlet,
            activeSession = activeSession,
            suggestedOpening = suggestedOpening,
            // Kalau server tidak menyebutkan, anggap terkunci.
            canOverrideOpening = obj.optBoolean("can_override_opening", suggestedOpening == null),
            drawerEnabled = obj.optBoolean("drawer_enabled", false),
            packagingItems = packagingItems,
            packagingDefaults = pkgDefaults
        )
    }

    fun parseSalesHistory(data: JSONObject): Pair<SalesHistorySummary, List<SaleHistoryItem>> {
        val sumObj = data.optJSONObject("summary") ?: JSONObject()
        val summary = SalesHistorySummary(
            transactions = sumObj.optInt("transactions", 0),
            voidTransactions = sumObj.optInt("void_transactions", 0),
            grossSales = sumObj.optDouble("gross_sales", 0.0),
            avgTicket = sumObj.optDouble("avg_ticket", 0.0),
            serverNowEpochMs = sumObj.optLong("server_now_epoch_ms", 0L).takeIf { it > 0L }
        )
        val sales = data.optJSONArray("sales").toList { s ->
            SaleHistoryItem(
                id = s.getInt("id"),
                invoiceNumber = s.getString("invoice_number"),
                customerName = s.optNullableString("customer_name"),
                salesType = s.optNullableString("sales_type"),
                status = s.optString("status", "completed"),
                subtotal = s.optDouble("subtotal", 0.0),
                discountAmount = s.optDouble("discount_amount", 0.0),
                taxAmount = s.optDouble("tax_amount", 0.0),
                serviceChargeAmount = s.optDouble("service_charge_amount", 0.0),
                totalAmount = s.optDouble("total_amount", 0.0),
                createdAt = s.optNullableString("created_at"),
                createdAtEpochMs = s.optLong("created_at_epoch_ms", 0L).takeIf { it > 0L },
                items = s.optJSONArray("items").toList { itObj ->
                    SaleHistoryLineItem(
                        id = itObj.optInt("id", 0),
                        productName = itObj.optString("product_name", "Item"),
                        quantity = itObj.optDouble("quantity", 1.0),
                        unitPrice = itObj.optDouble("unit_price", 0.0),
                        subtotal = itObj.optDouble("subtotal", 0.0),
                        notes = itObj.optNullableString("notes")
                    )
                },
                payments = s.optJSONArray("payments").toList { pObj ->
                    SaleHistoryPayment(
                        methodName = pObj.optString("method_name", "Metode"),
                        amount = pObj.optDouble("amount", 0.0)
                    )
                }
            )
        }
        return summary to sales
    }

    fun parseAttendance(data: JSONObject): Pair<List<AttendanceEmployee>, List<AttendanceShift>> {
        val employees = data.optJSONArray("employees").toList { e ->
            val active = e.optJSONObject("active_attendance")?.let { a ->
                AttendanceActiveInfo(
                    id = a.getInt("id"),
                    shiftId = a.optInt("shift_id", 0),
                    shiftName = a.optNullableString("shift_name"),
                    clockIn = a.optNullableString("clock_in"),
                    status = a.optNullableString("status"),
                    lateMinutes = a.optInt("late_minutes", 0)
                )
            }
            val completed = e.optJSONObject("completed_attendance")?.let { c ->
                AttendanceCompletedInfo(
                    id = c.getInt("id"),
                    shiftName = c.optNullableString("shift_name"),
                    clockIn = c.optNullableString("clock_in"),
                    clockOut = c.optNullableString("clock_out"),
                    duration = c.optNullableString("duration")
                )
            }
            AttendanceEmployee(
                id = e.getInt("id"),
                name = e.getString("name"),
                roleName = e.optString("role_name", "Staff"),
                outletName = e.optNullableString("outlet_name"),
                isCrossOutlet = e.optBoolean("is_cross_outlet", false),
                activeAttendance = active,
                completedAttendance = completed
            )
        }
        val shifts = data.optJSONArray("shifts").toList { s ->
            AttendanceShift(
                id = s.getInt("id"),
                name = s.getString("name"),
                startTime = s.optString("start_time", ""),
                endTime = s.optString("end_time", "")
            )
        }
        return employees to shifts
    }

    fun parseLedger(arr: JSONArray?): List<DrawerExpenseItem> = arr.toList { r ->
        DrawerExpenseItem(
            id = r.getInt("id"),
            direction = r.optString("direction", "out"),
            paymentSource = r.optString("payment_source", "drawer"),
            status = r.optString("status", "posted"),
            amount = r.optDouble("amount", 0.0),
            recipientName = r.optString("recipient_name", "-"),
            description = r.optString("description", "-"),
            coaName = r.optNullableString("coa_name"),
            sourceAccountName = r.optNullableString("source_account_name"),
            createdBy = r.optNullableString("created_by"),
            createdAt = r.optNullableString("created_at"),
            voidReason = r.optNullableString("void_reason")
        )
    }

    fun parsePackagingAdjustments(arr: JSONArray?): List<PackagingAdjustmentItem> = arr.toList { r ->
        PackagingAdjustmentItem(
            id = r.getInt("id"),
            packagingItemId = r.optInt("packaging_item_id", 0),
            packagingItemName = r.optString("packaging_item_name", "-"),
            unit = r.optString("unit", "pcs"),
            type = r.optString("type", "in"),
            qty = r.optDouble("qty", 0.0),
            reason = r.optString("reason", "-"),
            note = r.optNullableString("note"),
            status = r.optString("status", "pending"),
            requestedByName = r.optNullableString("requested_by_name"),
            createdAt = r.optNullableString("created_at")
        )
    }

    private fun parsePaymentStats(rows: JSONArray?): List<CloseShiftPaymentStat> = rows.toList { s ->
        CloseShiftPaymentStat(
            name = s.optString("name", "Metode"),
            count = s.optInt("count", 0),
            total = s.optDouble("total", 0.0)
        )
    }

    fun parseCloseShiftContext(obj: JSONObject, fallbackDrawerEnabled: Boolean = false): CloseShiftContextData? {
        val sessionObj = obj.optJSONObject("session") ?: return null
        val session = parseSession(sessionObj)
        val paymentStats = parsePaymentStats(obj.optJSONArray("payment_stats"))
        val salesTypeStats = obj.optJSONArray("sales_type_stats").toList { s ->
            ShiftSalesTypeStat(
                name = s.optString("name", "-"),
                count = s.optInt("count", 0),
                total = s.optDouble("total", 0.0),
                payments = parsePaymentStats(s.optJSONArray("payments"))
            )
        }
        val drawerExpenses = obj.optJSONArray("drawer_expenses").toList { r ->
            CloseShiftDrawerRow(
                id = r.optInt("id", 0),
                description = r.optString("description", "-"),
                recipientName = r.optString("recipient_name", "-"),
                sourceLabel = r.optString("source_label", ""),
                amount = r.optDouble("amount", 0.0)
            )
        }
        val drawerCashIns = obj.optJSONArray("drawer_cash_ins").toList { r ->
            CloseShiftDrawerRow(
                id = r.optInt("id", 0),
                description = r.optString("description", "-"),
                recipientName = r.optString("recipient_name", "-"),
                sourceLabel = r.optString("source_label", ""),
                amount = r.optDouble("amount", 0.0)
            )
        }
        val packagingRows = obj.optJSONArray("packaging_rows").toList { r ->
            val itemObj = r.optJSONObject("item")
            val itemId = itemObj?.optInt("id", 0)
                ?: r.optInt("packaging_item_id", r.optInt("id", 0))
            val itemName = itemObj?.optString("name", "")?.takeIf { it.isNotBlank() }
                ?: r.optString("name", "Item #$itemId")
            val unit = itemObj?.optString("unit", "pcs")?.takeIf { it.isNotBlank() } ?: "pcs"
            CloseShiftPackagingRow(
                itemId = itemId,
                itemName = itemName,
                unit = unit,
                openingQty = r.optDouble("opening_qty", 0.0),
                approvedIn = r.optDouble("approved_in", 0.0),
                approvedOut = r.optDouble("approved_out", 0.0),
                pendingIn = r.optDouble("pending_in", 0.0),
                pendingOut = r.optDouble("pending_out", 0.0),
                available = r.optDouble("available", 0.0),
                estimated = r.optDouble("estimated", 0.0),
                defaultPhysical = r.optDouble(
                    "default_physical",
                    r.optDouble("expected_closing_qty", r.optDouble("expected_qty", 0.0))
                )
            )
        }.filter { it.itemId > 0 }
        val unmappedProducts = obj.optJSONArray("unmapped_products").toList { u ->
            CloseShiftUnmappedProduct(
                productName = u.optString("product_name", "-"),
                qtySold = u.optDouble("qty_sold", 0.0)
            )
        }
        val pendingClockOuts = obj.optJSONArray("pending_clock_outs").toList { att ->
            CloseShiftPendingClockOut(
                id = att.optInt("id", 0),
                userName = att.optString("user_name", "-"),
                clockIn = att.optNullableString("clock_in")
            )
        }
        return CloseShiftContextData(
            session = session,
            transactionsCount = obj.optInt("transactions_count", 0),
            paymentStats = paymentStats,
            salesTypeStats = salesTypeStats,
            drawerEnabled = obj.optBoolean("drawer_enabled", fallbackDrawerEnabled),
            differenceTolerance = obj.optDouble("difference_tolerance", 0.0),
            drawerExpenses = drawerExpenses,
            drawerCashIns = drawerCashIns,
            packagingRows = packagingRows,
            hasPendingPackaging = obj.optBoolean("has_pending_packaging", false),
            dimsumPiecesSold = obj.optInt("dimsum_pieces_sold", 0),
            unmappedProducts = unmappedProducts,
            pendingClockOuts = pendingClockOuts
        )
    }

    private inline fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val list = ArrayList<T>(length())
        for (i in 0 until length()) {
            optJSONObject(i)?.let { list.add(mapper(it)) }
        }
        return list
    }

    private fun JSONObject.optNullableString(key: String): String? = stringOrNull(key)
}

/** `optString` di Android mengubah JSON null menjadi teks "null"; ini tidak. */
fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).ifBlank { null }
