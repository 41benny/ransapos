package id.ransapos.pos

import androidx.compose.ui.text.AnnotatedString
import id.ransapos.pos.ui.RupiahVisualTransformation
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PrintBatchRunnerTest {
    private fun task(role: String, address: String) = PrinterTask(role, role, address, role.toByteArray())

    @Test fun differentPrintersStartWithoutWaitingForEachOther() {
        val bothStarted = CountDownLatch(2)
        val results = PrintBatchRunner().run(listOf(task("customer", "AA"), task("kitchen", "BB")), {
            bothStarted.countDown()
            check(bothStarted.await(3, TimeUnit.SECONDS)) { "Second printer waited for the first" }
        })
        assertEquals(2, results.size)
        assertTrue(results.all { it.error == null })
    }

    @Test fun samePhysicalPrinterKeepsOrderAndNeverOverlaps() {
        val active = AtomicInteger(0)
        val order = mutableListOf<String>()
        val results = PrintBatchRunner().run(listOf(task("customer", "aa"), task("kitchen", "AA")), {
            check(active.incrementAndGet() == 1)
            order.add(it.role)
            Thread.sleep(20)
            active.decrementAndGet()
        })
        assertTrue(results.all { it.error == null })
        assertEquals(listOf("customer", "kitchen"), order)
    }

    @Test fun failedCustomerDoesNotBlockKitchenAndRetryOnlyIncludesFailure() {
        val kitchenFinished = CountDownLatch(1)
        val results = PrintBatchRunner().run(listOf(task("customer", "AA"), task("kitchen", "BB")), {
            if (it.role == "customer") {
                check(kitchenFinished.await(3, TimeUnit.SECONDS))
                throw IOException("offline")
            }
        }, {
            if (it.task.role == "kitchen") kitchenFinished.countDown()
        })
        assertNull(results.first { it.task.role == "kitchen" }.error)
        val failed = results.filter { it.error != null }.map { it.task }
        assertEquals(listOf("customer"), failed.map { it.role })
        val retried = mutableListOf<String>()
        PrintBatchRunner().run(failed, { retried.add(it.role) })
        assertEquals(listOf("customer"), retried)
    }

    @Test fun singleReportPrintRunsOnce() {
        val sent = mutableListOf<String>()
        val results = PrintBatchRunner().run(listOf(task("customer", "AA")), { sent.add(it.role) })
        assertEquals(listOf("customer"), sent)
        assertEquals(1, results.size)
        assertTrue(results[0].elapsedMs >= 0)
    }

    @Test fun normalizeServerUrlHandlesDefaultsSchemesAndPaths() {
        assertEquals("https://ransapos.web.id", PosConfig.normalizeServerUrl(null))
        assertEquals("https://ransapos.web.id", PosConfig.normalizeServerUrl("   "))
        assertEquals("https://ransapos.web.id", PosConfig.normalizeServerUrl("ransapos.web.id/pos/pin"))
        assertEquals("https://pos.ransapos.web.id", PosConfig.normalizeServerUrl("https://pos.ransapos.web.id/pos/"))
        assertEquals("http://192.168.1.10:8000", PosConfig.normalizeServerUrl("192.168.1.10:8000/pos/sales"))
        assertEquals("http://ransapos.test", PosConfig.normalizeServerUrl("ransapos.test/"))
    }

    @Test fun cartCalculatorComputesTotalsPromoVoucherAndTaxAccurately() {
        val product = PosProduct(
            id = 1,
            sku = "KS-01",
            name = "Kopi Susu",
            categoryId = 10,
            description = null,
            sellingPrice = 20000.0,
            priceLevels = mapOf("regular" to 20000.0, "gofood" to 25000.0)
        )
        assertEquals(25000.0, PosCartCalculator.resolveUnitPrice(product, "gofood"), 0.01)

        val promo = PosPromotion(
            id = 1,
            name = "Diskon Kopi 10%",
            code = "KOPI10",
            specialType = null,
            requiresConfirmation = false,
            rules = listOf(PosPromotionRule(categoryId = 10, discountPercent = 10.0))
        )
        val voucher = PosVoucher(
            id = 2,
            name = "Potongan 5rb",
            code = "HEMAT5",
            discountType = "fixed",
            discountValue = 5000.0,
            minPurchase = 30000.0,
            maxDiscountAmount = null
        )

        val result = PosCartCalculator.calculate(
            items = listOf(CartItem(product = product, quantity = 2.0, unitPrice = 20000.0)),
            promotion = promo,
            voucher = voucher,
            taxRate = 10.0,
            serviceChargeRate = 0.0
        )

        // 2 * 20000 = 40000; promo 10% = 4000 -> subtotal = 36000; voucher = 5000 -> taxBase = 31000; tax 10% = 3100 -> total = 34100
        assertEquals(36000.0, result.subtotal, 0.01)
        assertEquals(5000.0, result.globalDiscount, 0.01)
        assertEquals(3100.0, result.taxAmount, 0.01)
        assertEquals(34100.0, result.grandTotal, 0.01)
    }

    @Test
    fun bluetoothConnectOrderPrioritizesInsecureAndCachedMode() {
        assertEquals(
            listOf(
                BluetoothPrinter.ConnectMode.INSECURE_SPP,
                BluetoothPrinter.ConnectMode.SECURE_SPP,
                BluetoothPrinter.ConnectMode.INSECURE_CHANNEL_1
            ),
            BluetoothPrinter.connectOrderFor(null)
        )
        assertEquals(
            listOf(
                BluetoothPrinter.ConnectMode.SECURE_SPP,
                BluetoothPrinter.ConnectMode.INSECURE_SPP,
                BluetoothPrinter.ConnectMode.INSECURE_CHANNEL_1
            ),
            BluetoothPrinter.connectOrderFor(BluetoothPrinter.ConnectMode.SECURE_SPP)
        )
    }

    @Test
    fun rupiahThousandsMaskAndVisualTransformationWorkAccurately() {
        assertEquals("", PosUiKit.formatThousandsDigits(""))
        assertEquals("0", PosUiKit.formatThousandsDigits("0"))
        assertEquals("500", PosUiKit.formatThousandsDigits("00500"))
        assertEquals("5.000", PosUiKit.formatThousandsDigits("5000"))
        assertEquals("50.000", PosUiKit.formatThousandsDigits("50000"))
        assertEquals("1.250.000", PosUiKit.formatThousandsDigits("1250000"))

        assertEquals(50000.0, PosUiKit.parseMaskedAmount("50.000"), 0.01)
        assertEquals(1250000.0, PosUiKit.parseMaskedAmount("Rp 1.250.000"), 0.01)

        assertEquals("0", PosUiKit.appendPosDigits("", "000"))
        assertEquals("5", PosUiKit.appendPosDigits("0", "5"))
        assertEquals("50000", PosUiKit.appendPosDigits("50", "000"))

        val vt = RupiahVisualTransformation()
        val transformed = vt.filter(AnnotatedString("50000"))
        assertEquals("50.000", transformed.text.text)
        for (i in 0..5) {
            val mapped = transformed.offsetMapping.originalToTransformed(i)
            assertTrue("origToTrans($i)=$mapped out of bounds", mapped in 0..6)
        }
        for (j in 0..6) {
            val mapped = transformed.offsetMapping.transformedToOriginal(j)
            assertTrue("transToOrig($j)=$mapped out of bounds", mapped in 0..5)
        }
    }

    @Test
    fun bluetoothPacingLimitsSustainedThroughputForThermalBuffer() {
        assertEquals(64, BluetoothPrinter.CHUNK_SIZE)
        assertEquals(15L, BluetoothPrinter.chunkDelayMs(64))
        assertEquals(15L, BluetoothPrinter.chunkDelayMs(512))
        assertEquals(130L, BluetoothPrinter.chunkDelayMs(576))
    }

    @Test
    fun jsonNullIsNeverReadAsText() {
        val json = JSONObject("""{"device_token":null,"auth_token":"abc","kosong":""}""")
        assertNull(json.stringOrNull("device_token"))
        assertNull(json.stringOrNull("tidak_ada"))
        assertNull(json.stringOrNull("kosong"))
        assertEquals("abc", json.stringOrNull("auth_token"))
    }

    @Test
    fun openingBalanceIsLockedUnlessTheServerAllowsIt() {
        fun canOverride(json: String) = PosJsonParser.parseCatalog(JSONObject(json)).canOverrideOpening
        assertFalse(canOverride("""{"suggested_opening":50000,"can_override_opening":false}"""))
        assertFalse(canOverride("""{"suggested_opening":50000}"""))
        assertTrue(canOverride("""{"suggested_opening":50000,"can_override_opening":true}"""))
        assertTrue(canOverride("""{"suggested_opening":null}"""))
    }

    @Test
    fun repriceUsesLatestPricesAndDropsRemovedProducts() {
        fun product(id: Int, price: Double) = PosProduct(id, "P$id", "Produk $id", 1, null, price, mapOf("regular" to price))
        val cart = listOf(
            CartItem(product(1, 18000.0), 2.0, 18000.0, "less ice"),
            CartItem(product(2, 5000.0), 1.0, 5000.0)
        )
        val updated = PosCartCalculator.reprice(cart, listOf(product(1, 20000.0)), "regular")
        assertEquals(1, updated.size)
        assertEquals(40000.0, updated[0].lineTotal, 0.01)
        assertEquals("less ice", updated[0].notes)
    }
}
