package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PosRootApp(
    state: PosUiStateHolder,
    actions: PosUiActions
) {
    RansaPosTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PosColors.Navy)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            when (state.screenMode) {
                PosScreenMode.LOADING_INIT -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PosColors.Gold)
                            Spacer(Modifier.height(12.dp))
                            Text("Menyiapkan Ransa POS...", color = PosColors.OnNavy)
                        }
                    }
                }
                PosScreenMode.CONNECTION_ERROR -> {
                    ConnectionErrorScreen(
                        message = state.connectionErrorMessage,
                        serverUrl = state.serverUrl,
                        actions = actions
                    )
                }
                PosScreenMode.AUTH -> {
                    AuthComposeScreen(state = state, actions = actions)
                }
                PosScreenMode.MAIN_POS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PosTopNavigationBar(state = state, actions = actions)
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (state.activeTab) {
                                0 -> CashierComposeScreen(state = state, actions = actions)
                                2 -> HistoryComposeTab(state = state, actions = actions)
                                3 -> ShiftComposeTab(state = state, actions = actions)
                                4 -> AttendanceComposeTab(state = state, actions = actions)
                                PACKAGING_TAB -> PackagingComposeTab(state = state, actions = actions)
                            }
                        }
                    }
                }
            }

            // Checkout Modal
            if (state.showCheckoutModal) {
                CheckoutComposeDialog(state = state, actions = actions)
            }

            // Order Success Modal
            state.orderSuccessData?.let { successData ->
                OrderSuccessComposeDialog(data = successData, actions = actions)
            }

            // Close Shift Modal
            val closeShiftData = state.closeShiftContextData
            if (state.showCloseShiftModal && closeShiftData != null) {
                CloseShiftComposeDialog(data = closeShiftData, actions = actions)
            }

            // Non-Blocking Top Floating Print Status Banner
            if (state.bannerVisible) {
                Surface(
                    color = PosColors.NavyDark.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (state.bannerIsError) PosColors.Crimson else PosColors.Gold.copy(alpha = 0.6f)
                    ),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            state.bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PosColors.OnNavy
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            if (state.bannerShowRetry) {
                                Button(
                                    onClick = actions::onRetryFailedPrint,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PosColors.Gold,
                                        contentColor = PosColors.Navy
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(34.dp)
                                ) { Text("Ulangi yang gagal", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                            Button(
                                onClick = actions::onDismissBanner,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PosColors.NavyCard,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(34.dp)
                            ) { Text("Tutup", fontSize = 11.sp) }
                        }
                    }
                }
            }

            // Loading Overlay
            if (state.loadingVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PosColors.NavyDark.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = PosColors.SurfaceSoft,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = PosColors.Brand)
                            Spacer(Modifier.height(12.dp))
                            Text(state.loadingLabel, style = MaterialTheme.typography.labelLarge, color = PosColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}
