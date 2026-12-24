package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.ransapos.pos.R

@Composable
fun ConnectionErrorScreen(
    message: String,
    serverUrl: String,
    actions: PosUiActions
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Navy)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = PosColors.NavyCard,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, PosColors.Brand.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Ganxie POS",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PosColors.OnNavy
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFCA5A5),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Server: $serverUrl",
                    style = MaterialTheme.typography.labelMedium,
                    color = PosColors.OnNavy.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = actions::onRetryBootstrap,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PosColors.Gold,
                        contentColor = PosColors.Navy
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Coba Hubungkan Lagi", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = actions::onOpenPrinterSettings,
                    border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.OnNavy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pengaturan Printer & Server")
                }
            }
        }
    }
}

@Composable
fun AuthComposeScreen(
    state: PosUiStateHolder,
    actions: PosUiActions
) {
    val data = state.bootstrapData
    val hasPinUsers = data?.pinUsers?.isNotEmpty() == true

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Navy)
    ) {
        val isWide = maxWidth >= 700.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                BrandAuthPanel(
                    state = state,
                    actions = actions,
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .background(PosColors.NavyDark)
                        .padding(28.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AuthFormCard(state = state, hasPinUsers = hasPinUsers, actions = actions)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                BrandAuthPanel(
                    state = state,
                    actions = actions,
                    compact = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PosColors.NavyDark)
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                )
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    AuthFormCard(state = state, hasPinUsers = hasPinUsers, actions = actions)
                }
            }
        }
    }
}

@Composable
private fun BrandAuthPanel(
    state: PosUiStateHolder,
    actions: PosUiActions,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val dev = state.bootstrapData?.device
    val pairingRequired = state.bootstrapData?.deviceEnforced == true
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.size(if (compact) 72.dp else 128.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ganxie_logo),
                contentDescription = "Ganxie",
                modifier = Modifier.padding(10.dp)
            )
        }
        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
        Text(
            "Ganxie POS",
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (compact) 24.sp else 30.sp),
            color = PosColors.OnNavy
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Kasir outlet Ganxie",
            style = MaterialTheme.typography.bodyMedium,
            color = PosColors.OnNavy.copy(alpha = 0.78f)
        )
        Spacer(Modifier.height(if (compact) 12.dp else 20.dp))

        Surface(
            color = PosColors.NavyCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    when {
                        dev != null -> "Perangkat: ${dev.name} (${dev.outletName ?: "-"})"
                        pairingRequired -> "Tablet ini belum terdaftar. Minta kode pairing ke admin, lalu isi bersama email dan password."
                        else -> "Masuk dengan email dan password kasir."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = PosColors.OnNavy.copy(alpha = 0.9f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Server: ${state.serverUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PosColors.Gold
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = actions::onOpenPrinterSettings,
                border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.25f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.OnNavy),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Printer & Server", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
            }
            if (pairingRequired) OutlinedButton(
                onClick = actions::onOpenDevicePairing,
                border = BorderStroke(1.dp, PosColors.Gold.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.Gold),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pairing Admin", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AuthFormCard(
    state: PosUiStateHolder,
    hasPinUsers: Boolean,
    actions: PosUiActions
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }

    Surface(
        color = PosColors.NavyCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            if (hasPinUsers) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PosColors.NavyDark)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthModeTab("PIN Kasir", !state.authUseEmailMode, Modifier.weight(1f)) {
                        actions.onToggleAuthMode(false)
                    }
                    AuthModeTab("Email & Password", state.authUseEmailMode, Modifier.weight(1f)) {
                        actions.onToggleAuthMode(true)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (!state.authUseEmailMode && hasPinUsers) {
                val pinUsers = state.bootstrapData?.pinUsers.orEmpty()
                Text(
                    "PILIH KASIR",
                    style = MaterialTheme.typography.labelSmall,
                    color = PosColors.OnNavy.copy(alpha = 0.65f)
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pinUsers, key = { it.id }) { u ->
                        val selected = state.selectedPinUserId == u.id
                        Surface(
                            color = if (selected) PosColors.Brand else PosColors.NavyDark,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) PosColors.Gold else PosColors.OnNavy.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.clickable { actions.onSelectPinUser(u.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else PosColors.OnNavy,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        u.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) Color.White else PosColors.OnNavy
                                    )
                                    Text(
                                        u.roleName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.White.copy(alpha = 0.85f) else PosColors.OnNavy.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                // 6-digit PIN dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                ) {
                    for (i in 0 until 6) {
                        val filled = i < state.pinBuffer.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) PosColors.Gold else PosColors.NavyDark
                                )
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Tactile Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("Clear", "0", "⌫")
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (key in row) {
                                val isAction = key == "Clear" || key == "⌫"
                                Surface(
                                    color = if (isAction) PosColors.NavyDark else Color(0xFF1A4A66),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.14f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clickable {
                                            when (key) {
                                                "Clear" -> actions.onPinClear()
                                                "⌫" -> actions.onPinBackspace()
                                                else -> actions.onPinDigit(key)
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            key,
                                            fontSize = if (key == "Clear") 13.sp else 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAction) PosColors.Gold else PosColors.OnNavy
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Masuk dengan Email & Password",
                    style = MaterialTheme.typography.titleMedium,
                    color = PosColors.OnNavy
                )
                Spacer(Modifier.height(14.dp))
                val darkFieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = PosColors.OnNavy,
                    unfocusedTextColor = PosColors.OnNavy,
                    focusedBorderColor = PosColors.Gold,
                    unfocusedBorderColor = PosColors.OnNavy.copy(alpha = 0.25f),
                    focusedLabelColor = PosColors.Gold,
                    unfocusedLabelColor = PosColors.OnNavy.copy(alpha = 0.65f),
                    focusedContainerColor = PosColors.NavyDark,
                    unfocusedContainerColor = PosColors.NavyDark
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Kasir / Admin") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = darkFieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = darkFieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.bootstrapData?.deviceEnforced == true) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = { pairingCode = it },
                        label = { Text("Kode Pairing (hanya untuk tablet baru)") },
                        singleLine = true,
                        colors = darkFieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { actions.onSubmitEmailLogin(email.trim(), password, pairingCode.trim()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PosColors.Gold,
                        contentColor = PosColors.Navy
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text("Masuk ke POS", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) PosColors.Gold else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) PosColors.Navy else PosColors.OnNavy.copy(alpha = 0.75f)
            )
        }
    }
}
