package com.ricebaby.video.player.cast

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ricebaby.video.ui.components.GlassButton
import com.ricebaby.video.ui.components.GlassIconButton
import com.ricebaby.video.ui.components.GlassSheet
import com.ricebaby.video.ui.components.glass
import com.ricebaby.video.ui.theme.Dimens
import kotlinx.coroutines.CancellationException

@Composable
internal fun CastPicker(client: DlnaClient, onDismiss: () -> Unit, onSelect: (Renderer) -> Unit) {
    val context = LocalContext.current
    fun permitted() = Build.VERSION.SDK_INT < 37 ||
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(permitted()) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        denied = !it
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = permitted() }

    GlassSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("选择投屏设备", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                GlassIconButton(Icons.Outlined.Close, "关闭投屏面板", onDismiss)
            }
            Text(
                "请让手机和电视连接同一网络，并开启电视的 DLNA 功能。选中设备后会发送当前视频地址，请只选择信任的设备。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (allowed) {
                Devices(client, onSelect)
            } else {
                Text(
                    if (denied) "未获授权。可以重新授权，或在应用权限设置中允许访问本地网络。"
                    else "查找和控制电视需要访问本地网络。不授权也可以继续在手机上播放。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                GlassButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 37) permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (denied) "重新授权" else "允许访问本地网络") }
            }
        }
    }
}

@Composable
private fun Devices(client: DlnaClient, onSelect: (Renderer) -> Unit) {
    val devices = remember { mutableStateListOf<Renderer>() }
    val owner = LocalLifecycleOwner.current
    val focus = LocalFocusManager.current
    var attempt by remember { mutableIntStateOf(0) }
    var manual by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }

    fun scan(target: String) {
        focus.clearFocus()
        address = target.trim()
        attempt++
    }

    LaunchedEffect(owner, attempt) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            devices.clear()
            scanning = true
            message = null
            try {
                client.discover(address).collect { found ->
                    if (devices.none { it.control == found.control }) devices.add(found)
                }
                if (devices.isEmpty()) {
                    message = if (address.isBlank()) "未找到设备。请确认电视已开启投屏，或手动输入电视 IP。"
                    else "该地址没有响应。请检查电视 IP 和 DLNA 设置。"
                }
            } catch (e: Exception) {
                message = when (e) {
                    is CancellationException -> throw e
                    is InvalidDeviceAddress -> "请输入同一网段的电视 IPv4 地址或 HTTP 设备描述地址。"
                    is NoLan -> "请先连接电视所在的 Wi-Fi 或有线网络。"
                    is SecurityException -> "没有访问本地网络的权限。"
                    else -> "无法查找电视，请检查网络后重试。"
                }
            } finally {
                scanning = false
            }
        }
    }
    if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (scanning) "正在查找设备…" else "可用设备  ${devices.size}",
            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
        )
        GlassIconButton(Icons.Outlined.Refresh, "重新查找设备", { scan("") })
    }
    devices.forEach { device ->
        Row(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClickLabel = "投屏到${device.name}") { onSelect(device) }
                .heightIn(min = 64.dp).padding(horizontal = Dimens.lg, vertical = Dimens.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            Icon(Icons.Outlined.Tv, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(device.control.host, style = MaterialTheme.typography.bodySmall)
            }
            Text("投屏", color = MaterialTheme.colorScheme.primary)
        }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    if (!manual) {
        TextButton(onClick = { manual = true }) { Text("手动输入电视 IP") }
    } else {
        OutlinedTextField(
            value = input, onValueChange = { input = it.take(512) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("电视 IP 或设备描述地址") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (input.isNotBlank()) scan(input) }),
        )
        GlassButton({ scan(input) }, Modifier.fillMaxWidth(), enabled = input.isNotBlank()) { Text("查找这台电视") }
    }
}
