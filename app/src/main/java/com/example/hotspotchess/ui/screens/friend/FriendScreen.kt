package com.example.hotspotchess.ui.screens.friend

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hotspotchess.data.TimeControls
import com.example.hotspotchess.net.NetworkDiscovery
import com.example.hotspotchess.net.QrHelper
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.components.DetailTopBar
import com.example.hotspotchess.ui.components.MonoRow
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.SectionLabel
import com.example.hotspotchess.ui.components.SegmentedSelector
import com.example.hotspotchess.ui.match.MatchViewModel
import com.example.hotspotchess.ui.theme.BlunderRed
import com.example.hotspotchess.ui.theme.MonoFont
import com.example.hotspotchess.ui.theme.MonoTheme
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay
import kotlin.random.Random

private val COLOR_LABELS = listOf("Random", "White", "Black")

@Composable
fun FriendScreen(
    onBack: () -> Unit,
    onOpenLobby: () -> Unit,
    onOpenHelp: () -> Unit,
    onHost: (baseTimeMs: Long, hostWhite: Boolean) -> Unit,
    onJoin: (ip: String) -> Unit,
    defaultTimeIndex: Int = TimeControls.indexOf(TimeControls.DEFAULT_MINUTES),
    modifier: Modifier = Modifier
) {
    val mono = MonoTheme.colors
    val context = LocalContext.current
    var hostColor by remember { mutableIntStateOf(0) }
    var hostTime by remember(defaultTimeIndex) {
        mutableIntStateOf(defaultTimeIndex.coerceIn(0, TimeControls.MINUTES.lastIndex))
    }
    var address by remember { mutableStateOf(NetworkDiscovery.defaultHostIp(context)) }
    var joinError by remember { mutableStateOf<String?>(null) }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@rememberLauncherForActivityResult
        val ip = QrHelper.parsePayload(raw)
        if (ip != null) {
            joinError = null
            address = ip
            onJoin(ip)
            onOpenLobby()
        } else {
            joinError = "Not a valid Passed Pawn QR code"
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        DetailTopBar(title = "Play a friend", onBack = onBack)
        Spacer(Modifier.height(18.dp))

        SectionLabel("Host")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(14.dp)) {
            SegmentedSelector(
                options = COLOR_LABELS,
                selectedIndex = hostColor,
                onSelect = { hostColor = it }
            )
            Spacer(Modifier.height(10.dp))
            SegmentedSelector(
                options = TimeControls.LABELS,
                selectedIndex = hostTime,
                onSelect = { hostTime = it }
            )
            Spacer(Modifier.height(14.dp))
            BorderedButton(
                text = "Host game",
                onClick = {
                    val hostWhite = when (hostColor) {
                        1 -> true
                        2 -> false
                        else -> Random.nextBoolean()
                    }
                    onHost(TimeControls.millisecondsAt(hostTime), hostWhite)
                    onOpenLobby()
                }
            )
        }

        Spacer(Modifier.height(26.dp))
        SectionLabel("Join")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(14.dp)) {
            OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    joinError = null
                },
                singleLine = true,
                label = { Text("Host address") },
                placeholder = { Text("192.168.43.1") },
                shape = RectangleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = mono.textPrimary,
                    unfocusedBorderColor = mono.textMuted.copy(alpha = 0.6f),
                    focusedTextColor = mono.textPrimary,
                    unfocusedTextColor = mono.textPrimary,
                    cursorColor = mono.textPrimary
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            joinError = null
                            val options = ScanOptions().apply {
                                setCaptureActivity(CaptureActivity::class.java)
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt("Scan the host's Passed Pawn QR code")
                                setOrientationLocked(false)
                                setBeepEnabled(false)
                                setBarcodeImageEnabled(false)
                            }
                            qrLauncher.launch(options)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = "Scan QR code",
                            tint = mono.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (joinError != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = joinError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = BlunderRed
                )
            }
            Spacer(Modifier.height(12.dp))
            BorderedButton(
                text = "Join game",
                onClick = {
                    val ip = address.trim()
                    if (QrHelper.isValidIpv4(ip)) {
                        joinError = null
                        onJoin(ip)
                        onOpenLobby()
                    } else {
                        joinError = "Enter a valid IPv4 address (e.g. 192.168.43.1)"
                    }
                },
                enabled = address.isNotBlank()
            )
        }

        Spacer(Modifier.height(22.dp))
        Panel(contentPadding = PaddingValues(horizontal = 16.dp)) {
            MonoRow(
                title = "How to connect",
                subtitle = "Hotspot and local Wi-Fi setup guide",
                showArrow = true,
                onClick = onOpenHelp
            )
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun LobbyScreen(
    vm: MatchViewModel,
    onBack: () -> Unit,
    onStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var navigated by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(state.started) {
        if (state.started && !navigated) {
            navigated = true
            onStarted()
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    BackHandler {
        vm.cancelLobby()
        onBack()
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        DetailTopBar(
            title = when {
                state.lobbyError != null -> "Error"
                state.hosting -> "Waiting"
                else -> "Connecting"
            },
            onBack = {
                vm.cancelLobby()
                onBack()
            }
        )
        Spacer(Modifier.height(18.dp))

        if (state.hosting) {
            val ip = state.lobbyIp
            if (ip.isNotBlank()) {
                val qr = remember(ip) { QrHelper.generateBitmap(ip, 512).asImageBitmap() }
                Panel(contentPadding = PaddingValues(16.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .background(Color.White)
                            .padding(10.dp)
                    ) {
                        Image(
                            bitmap = qr,
                            contentDescription = "Join QR code",
                            modifier = Modifier.size(210.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = ip,
                        fontFamily = MonoFont,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MonoTheme.colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BorderedButton(
                            text = if (copied) "Copied" else "Copy address",
                            onClick = {
                                copyToClipboard(context, ip)
                                copied = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                        BorderedButton(
                            text = "Refresh",
                            onClick = vm::refreshLobbyIp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Panel(contentPadding = PaddingValues(16.dp)) {
                    Text(
                        "No local IPv4 address found. Turn on your hotspot or Wi-Fi, then tap Refresh.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MonoTheme.colors.textSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    BorderedButton(
                        text = "Refresh",
                        onClick = vm::refreshLobbyIp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Friend joins your hotspot or Wi-Fi, then scans or enters the IP above.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
        } else {
            Panel(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = when {
                        state.lobbyError != null -> state.lobbyError ?: ""
                        state.lobbyConnected -> "Connected to ${state.lobbyIp} · waiting for host…"
                        else -> "Connecting to ${state.lobbyIp}…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MonoTheme.colors.textSecondary
                )
                if (state.lobbyError == null && !state.lobbyConnected) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Both phones must be on the same hotspot or Wi-Fi network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MonoTheme.colors.textMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        BorderedButton(
            text = if (state.lobbyError != null) "Back" else "Cancel",
            onClick = {
                vm.cancelLobby()
                onBack()
            }
        )
        Spacer(Modifier.height(32.dp))
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Host address", text))
}
