/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.devices

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.AirVent
import com.composables.icons.lucide.AlarmSmoke
import com.composables.icons.lucide.BellElectric
import com.composables.icons.lucide.Blinds
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Cast
import com.composables.icons.lucide.Cctv
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Fan
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Headphones
import com.composables.icons.lucide.Lamp
import com.composables.icons.lucide.Laptop
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Microwave
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Plug
import com.composables.icons.lucide.Printer
import com.composables.icons.lucide.Refrigerator
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Speaker
import com.composables.icons.lucide.Tablet
import com.composables.icons.lucide.Thermometer
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.WandSparkles
import com.composables.icons.lucide.WashingMachine
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Webcam
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale

data class DeviceIconOption(
    val key: String?,
    val icon: ImageVector,
    @StringRes val labelRes: Int
)

val deviceIconOptions: List<DeviceIconOption> = listOf(
    DeviceIconOption(null, Lucide.WandSparkles, R.string.device_icon_auto),
    DeviceIconOption("phone", Lucide.Smartphone, R.string.device_icon_phone),
    DeviceIconOption("tablet", Lucide.Tablet, R.string.device_icon_tablet),
    DeviceIconOption("laptop", Lucide.Laptop, R.string.device_icon_laptop),
    DeviceIconOption("desktop", Lucide.Monitor, R.string.device_icon_desktop),
    DeviceIconOption("tv", Lucide.Tv, R.string.device_icon_tv),
    DeviceIconOption("streaming", Lucide.Cast, R.string.device_icon_streaming),
    DeviceIconOption("console", Lucide.Gamepad2, R.string.device_icon_console),
    DeviceIconOption("router", Lucide.Router, R.string.device_icon_router),
    DeviceIconOption("printer", Lucide.Printer, R.string.device_icon_printer),
    DeviceIconOption("speaker", Lucide.Speaker, R.string.device_icon_speaker),
    DeviceIconOption("headphones", Lucide.Headphones, R.string.device_icon_headphones),
    DeviceIconOption("watch", Lucide.Watch, R.string.device_icon_watch),
    DeviceIconOption("cctv", Lucide.Cctv, R.string.device_icon_cctv),
    DeviceIconOption("webcam", Lucide.Webcam, R.string.device_icon_webcam),
    DeviceIconOption("camera", Lucide.Camera, R.string.device_icon_camera),
    DeviceIconOption("vacuum", Lucide.Bot, R.string.device_icon_vacuum),
    DeviceIconOption("dishwasher", Lucide.Utensils, R.string.device_icon_dishwasher),
    DeviceIconOption("washer", Lucide.WashingMachine, R.string.device_icon_washer),
    DeviceIconOption("fridge", Lucide.Refrigerator, R.string.device_icon_fridge),
    DeviceIconOption("ac", Lucide.AirVent, R.string.device_icon_ac),
    DeviceIconOption("thermostat", Lucide.Thermometer, R.string.device_icon_thermostat),
    DeviceIconOption("smart_lock", Lucide.LockKeyhole, R.string.device_icon_smart_lock),
    DeviceIconOption("doorbell", Lucide.BellElectric, R.string.device_icon_doorbell),
    DeviceIconOption("microwave", Lucide.Microwave, R.string.device_icon_microwave),
    DeviceIconOption("coffee", Lucide.Coffee, R.string.device_icon_coffee),
    DeviceIconOption("smart_bulb", Lucide.Lightbulb, R.string.device_icon_smart_bulb),
    DeviceIconOption("lamp", Lucide.Lamp, R.string.device_icon_lamp),
    DeviceIconOption("smart_plug", Lucide.Plug, R.string.device_icon_smart_plug),
    DeviceIconOption("fan", Lucide.Fan, R.string.device_icon_fan),
    DeviceIconOption("blinds", Lucide.Blinds, R.string.device_icon_blinds),
    DeviceIconOption("smoke_sensor", Lucide.AlarmSmoke, R.string.device_icon_smoke_sensor),
    DeviceIconOption("server", Lucide.Server, R.string.device_icon_server),
    DeviceIconOption("iot", Lucide.Cpu, R.string.device_icon_iot),
    DeviceIconOption("car", Lucide.Car, R.string.device_icon_car),
    DeviceIconOption("generic", Lucide.Wifi, R.string.device_icon_generic)
)

private val NETWORK_SWITCH_REGEX =
    Regex("""(?i)(?:^|[^a-z0-9])switch[0-9a-f]{4,}(?:$|[^a-z0-9])|(?:poe|managed|cisco|netgear|network)[-_ ]?switch""")
private val TAPO_CAM_REGEX = Regex("""(?i)\btapo[\s_-]*c\d""")
private val TAPO_PLUG_REGEX = Regex("""(?i)\btapo[\s_-]*p\d""")
private val WORD_TV_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(?:smart[\s_-]?tv|tv|bravia|webos|tizen|qled|oled)(?:$|[^a-z0-9])""")
private val WORD_AC_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(?:ac|hvac|air[\s_-]?cond\w*)(?:$|[^a-z0-9])""")

/**
 * Infers the most accurate icon key for a [ClientDevice] using its custom name, hostname,
 * vendor, and category — fixing misclassifications (e.g. tablets, watches, CCTV, smart plugs,
 * desktop PCs, and network switches like `switch0baaca`).
 */
fun inferAutoIconKey(device: ClientDevice): String {
    val text = "${device.customName} ${device.hostname} ${device.vendor}".lowercase().trim()
    val nameText = "${device.customName} ${device.hostname}".lowercase().trim()

    return when {
        // 1. Tablets & Wearables & Audio
        nameText.contains("ipad") || nameText.contains("galaxy tab") || nameText.contains("matepad") ||
            nameText.contains("mi pad") || nameText.contains("tablet") || nameText.contains("تابلت") -> "tablet"
        nameText.contains("watch") || nameText.contains("fitbit") || nameText.contains("garmin") ||
            nameText.contains("ساعة") -> "watch"
        nameText.contains("airpods") || nameText.contains("earbud") || nameText.contains("headphone") ||
            nameText.contains("galaxy buds") || nameText.contains("سماعة") -> "headphones"
        nameText.contains("homepod") || nameText.contains("echo") || nameText.contains("alexa") ||
            nameText.contains("sonos") || nameText.contains("google home") || nameText.contains("nest audio") ||
            nameText.contains("soundbar") || nameText.contains("speaker") -> "speaker"

        // 2. Network Infrastructure (switches, APs, routers, servers/NAS)
        NETWORK_SWITCH_REGEX.containsMatchIn(nameText) ||
            nameText.contains("repeater") || nameText.contains("extender") ||
            nameText.contains("mesh") || nameText.contains("unifi") || nameText.contains("router") ||
            nameText.contains("access point") || device.category == DeviceCategory.ACCESS_POINT -> "router"
        nameText.contains("synology") || nameText.contains("qnap") || nameText.contains("proxmox") ||
            nameText.contains("raspberry") || nameText.contains("nas") || nameText.contains("server") ||
            nameText.contains("homelab") -> "server"

        // 3. Gaming Consoles (explicitly excludes network/light switches via updated regex)
        ClientDevice.matchesConsoleName(nameText) ||
            (device.category == DeviceCategory.CONSOLE && !NETWORK_SWITCH_REGEX.containsMatchIn(nameText)) -> "console"

        // 4. Smart Home & Appliances (specific icons instead of generic Plug)
        TAPO_CAM_REGEX.containsMatchIn(nameText) || nameText.contains("cctv") ||
            text.contains("hikvision") || text.contains("dahua") || text.contains("ezviz") ||
            text.contains("reolink") || text.contains("wyze") || nameText.contains("ipcam") ||
            nameText.contains("cam-") || nameText.contains("camera") || nameText.contains("كاميرا") -> "cctv"
        nameText.contains("doorbell") || text.contains("ring ") || nameText.contains("جرس") -> "doorbell"
        nameText.contains("smart lock") || nameText.contains("nuki") || nameText.contains("قفل") -> "smart_lock"
        nameText.contains("vacuum") || nameText.contains("roborock") || nameText.contains("roomba") ||
            nameText.contains("dreame") || nameText.contains("مكنسة") -> "vacuum"
        nameText.contains("dishwasher") || nameText.contains("dish wash") || nameText.contains("غسالة أطباق") -> "dishwasher"
        nameText.contains("washer") || nameText.contains("washing") || nameText.contains("غسالة") -> "washer"
        nameText.contains("fridge") || nameText.contains("refrigerator") || nameText.contains("ثلاجة") -> "fridge"
        nameText.contains("microwave") || nameText.contains("ميكروويف") -> "microwave"
        nameText.contains("coffee") || nameText.contains("قهوة") -> "coffee"
        WORD_AC_REGEX.containsMatchIn(nameText) || nameText.contains("تكييف") -> "ac"
        nameText.contains("thermostat") -> "thermostat"
        nameText.contains("bulb") || nameText.contains("yeelight") || text.contains("philips lighting") ||
            text.contains("signify") || nameText.contains("hue") || nameText.contains("light") ||
            nameText.contains("لمبة") -> "smart_bulb"
        nameText.contains("lamp") -> "lamp"
        nameText.contains("fan") || nameText.contains("مروحة") -> "fan"
        TAPO_PLUG_REGEX.containsMatchIn(nameText) || nameText.contains("plug") ||
            text.contains("tapo") || text.contains("kasa") || text.contains("shelly") ||
            text.contains("sonoff") || nameText.contains("smart switch") || nameText.contains("wall switch") ||
            nameText.contains("فيشة") -> "smart_plug"

        // 5. TVs & Streaming
        nameText.contains("chromecast") || nameText.contains("apple tv") || nameText.contains("apple-tv") ||
            nameText.contains("appletv") || nameText.contains("fire tv") || nameText.contains("firetv") ||
            nameText.contains("mibox") || nameText.contains("mi box") || nameText.contains("roku") ||
            nameText.contains("shield") || nameText.contains("ريسيفر") ||
            device.category == DeviceCategory.STREAMING_BOX -> "streaming"
        WORD_TV_REGEX.containsMatchIn(nameText) || nameText.contains("تلفزيون") ||
            nameText.contains("شاشة") || device.category == DeviceCategory.SMART_TV -> "tv"

        // 6. Printers
        nameText.contains("printer") || nameText.contains("laserjet") || nameText.contains("deskjet") ||
            text.contains("epson") || text.contains("brother") || nameText.contains("طابعة") ||
            device.category == DeviceCategory.PRINTER -> "printer"

        // 7. Desktops & Laptops
        nameText.contains("imac") || nameText.contains("mac mini") || nameText.contains("mac studio") ||
            nameText.contains("desktop") || nameText.contains("workstation") || nameText.contains("كمبيوتر") -> "desktop"
        nameText.contains("macbook") || nameText.contains("laptop") || nameText.contains("thinkpad") ||
            nameText.contains("surface") || nameText.contains("windows pc") || nameText.contains("لابتوب") ||
            device.category == DeviceCategory.LAPTOP -> "laptop"

        // 8. Phones
        nameText.contains("iphone") || nameText.contains("android") || nameText.contains("galaxy") ||
            nameText.contains("redmi") || nameText.contains("poco") || nameText.contains("pixel") ||
            nameText.contains("oneplus") || nameText.contains("oppo") || nameText.contains("realme") ||
            nameText.contains("honor") || nameText.contains("infinix") || nameText.contains("tecno") ||
            nameText.contains("this phone") || nameText.contains("موبايل") ||
            device.category == DeviceCategory.PHONE -> "phone"

        // 9. Generic IoT & Wi-Fi Client
        device.category == DeviceCategory.IOT || text.contains("espressif") || text.contains("tuya") ||
            text.contains("aqara") || nameText.contains("esp_") -> "iot"
        else -> "generic"
    }
}

fun categoryDefaultIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.CONSOLE -> Lucide.Gamepad2
    DeviceCategory.SMART_TV -> Lucide.Tv
    DeviceCategory.STREAMING_BOX -> Lucide.Cast
    DeviceCategory.PHONE -> Lucide.Smartphone
    DeviceCategory.LAPTOP -> Lucide.Laptop
    DeviceCategory.ACCESS_POINT -> Lucide.Router
    DeviceCategory.PRINTER -> Lucide.Printer
    DeviceCategory.IOT -> Lucide.Cpu
    else -> Lucide.Wifi
}

fun resolveDeviceIcon(customIcon: String?, category: DeviceCategory): ImageVector {
    val key = customIcon?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    if (key != null) {
        deviceIconOptions.firstOrNull { it.key == key }?.let { return it.icon }
    }
    return categoryDefaultIcon(category)
}

fun resolveDeviceIcon(device: ClientDevice): ImageVector {
    val customKey = device.customIcon?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val resolvedKey = customKey ?: inferAutoIconKey(device)
    return deviceIconOptions.firstOrNull { it.key == resolvedKey }?.icon
        ?: categoryDefaultIcon(device.category)
}

/** Animated grid picker for choosing a persistent custom icon for a device. */
@Composable
fun DeviceIconPickerGrid(
    selectedKey: String?,
    fallbackCategory: DeviceCategory,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    deviceForAutoPreview: ClientDevice? = null
) {
    val p = calm()
    val haptics = LocalHapticFeedback.current
    val normalizedSelected = selectedKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val rows = remember { deviceIconOptions.chunked(4) }
    val previewIcon = if (normalizedSelected == null && deviceForAutoPreview != null) {
        resolveDeviceIcon(deviceForAutoPreview.copy(customIcon = null))
    } else {
        resolveDeviceIcon(normalizedSelected, fallbackCategory)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.cardSoft)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconBox(
                icon = previewIcon,
                tone = p.green,
                size = 40.dp,
                corner = 13.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.device_icon_picker_preview),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.muted
                )
                val selectedOption = deviceIconOptions.firstOrNull { it.key == normalizedSelected }
                    ?: deviceIconOptions.first()
                Text(
                    text = stringResource(selectedOption.labelRes),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { option ->
                        val isSelected = normalizedSelected == option.key
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) p.sageSoft else p.cardSoft,
                            animationSpec = CalmMotion.colorTween,
                            label = "iconOptBg_${option.key}"
                        )
                        val border by animateColorAsState(
                            targetValue = if (isSelected) p.sageDeep else p.border,
                            animationSpec = CalmMotion.colorTween,
                            label = "iconOptBorder_${option.key}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) p.sageText else p.muted,
                            animationSpec = CalmMotion.colorTween,
                            label = "iconOptFg_${option.key}"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = CalmMotion.snappySpring,
                            label = "iconOptScale_${option.key}"
                        )
                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 62.dp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .calmPressScale(interactionSource, targetScale = 0.92f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(if (isSelected) 1.5.dp else 1.dp, border, RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = androidx.compose.material3.ripple(),
                                    onClick = {
                                        if (!isSelected) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelect(option.key)
                                    }
                                )
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = stringResource(option.labelRes),
                                tint = fg,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(option.labelRes),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) p.sageText else p.text,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Standalone 1-tap dialog opened when tapping a device's icon box directly. */
@Composable
fun DeviceIconPickerDialog(
    device: ClientDevice,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    var pickedKey by remember(device.mac, device.customIcon) { mutableStateOf(device.customIcon) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.device_icon_picker_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = com.routercontrol.app.core.notifications.NotificationHelper
                        .stripDuplicateIpSuffix(device.displayLabel, device.ip),
                    fontSize = 12.sp,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                DeviceIconPickerGrid(
                    selectedKey = pickedKey,
                    fallbackCategory = device.category,
                    onSelect = { pickedKey = it },
                    deviceForAutoPreview = device
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelect(pickedKey) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
