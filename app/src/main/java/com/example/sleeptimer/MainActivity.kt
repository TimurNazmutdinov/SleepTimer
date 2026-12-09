package com.example.sleeptimer

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat

private val Bg = Color.Black
private val Amber = Color(0xFFDCBB82)
private val Cream = Color(0xFFF3E6D0)
private val Muted = Color(0xFFA8967A)
private val ChipBg = Color(0xFF1A1409)
private val OnAmber = Color(0xFF1B1200)
private val RingBg = Color(0xFF2A2216)
private val StopBg = Color(0xFF33291A)

class MainActivity : ComponentActivity() {
    private var adminOn by mutableStateOf(false)

    private val notifPerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Prefs(this).adminAsked) askNotifications()
        setContent { Root() }
    }

    override fun onResume() {
        super.onResume()
        adminOn = isAdmin()
    }

    private fun isAdmin(): Boolean {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun requestAdmin() {
        val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Нужно только для того, чтобы гасить экран, когда таймер закончится."
            )
        startActivity(i)
    }

    private fun startTimer(min: Int) {
        val i = Intent(this, TimerService::class.java)
            .setAction(TimerService.ACTION_START)
            .putExtra(TimerService.EXTRA_MS, min * 60_000L)
        ContextCompat.startForegroundService(this, i)
    }

    private fun sendToService(action: String) {
        startService(Intent(this, TimerService::class.java).setAction(action))
    }

    @Composable
    private fun Root() {
        val prefs = remember { Prefs(this) }
        var screen by remember { mutableIntStateOf(0) }
        var minutes by remember { mutableIntStateOf(prefs.lastMin) }
        var fade by remember { mutableStateOf(prefs.fade) }
        var step by remember { mutableIntStateOf(prefs.stepMin) }
        var showCustom by remember { mutableStateOf(false) }
        var showAdmin by remember { mutableStateOf(!prefs.adminAsked) }
        var upd by remember { mutableStateOf<UpdateInfo?>(null) }
        var updStage by remember { mutableIntStateOf(0) } // 1 предложение, 2 разрешение, 3 скачивание, 4 ошибка
        var progress by remember { mutableIntStateOf(0) }
        var checkMsg by remember { mutableStateOf("") }

        LaunchedEffect(Unit) {
            Thread {
                val r = Updater.check(this@MainActivity, false)
                if (r is Updater.Result.Found) runOnUiThread { upd = r.info; updStage = 1 }
            }.start()
        }

        fun doUpdate() {
            val info = upd ?: return
            if (!packageManager.canRequestPackageInstalls()) { updStage = 2; return }
            updStage = 3; progress = 0
            Thread {
                val f = Updater.download(this, info) { p -> runOnUiThread { progress = p } }
                runOnUiThread {
                    if (f == null) updStage = 4 else { updStage = 0; Updater.install(this, f) }
                }
            }.start()
        }

        Box(Modifier.fillMaxSize().background(Bg).systemBarsPadding()) {
            if (screen == 0) {
                MainScreen(
                    minutes = minutes,
                    fade = fade,
                    step = step,
                    onPick = { minutes = it; prefs.lastMin = it },
                    onCustom = { showCustom = true },
                    onFade = { fade = it; prefs.fade = it },
                    onStart = { prefs.lastMin = minutes; startTimer(minutes) },
                    onStop = { sendToService(TimerService.ACTION_STOP) },
                    onAdd = { sendToService(TimerService.ACTION_ADD) },
                    onSettings = { screen = 1 }
                )
            } else {
                BackHandler { screen = 0 }
                SettingsScreen(
                    step = step,
                    adminOn = adminOn,
                    checkMsg = checkMsg,
                    onBack = { screen = 0 },
                    onStep = { step = it; prefs.stepMin = it },
                    onAdmin = { requestAdmin() },
                    onBattery = {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    },
                    onCheck = {
                        checkMsg = "Проверяю…"
                        Thread {
                            val r = Updater.check(this@MainActivity, true)
                            runOnUiThread {
                                when (r) {
                                    is Updater.Result.Found -> { upd = r.info; updStage = 1; checkMsg = "" }
                                    is Updater.Result.UpToDate -> checkMsg = "У вас последняя версия"
                                    else -> checkMsg = "Нет связи с GitHub"
                                }
                            }
                        }.start()
                    }
                )
            }
        }

        if (showCustom) CustomDialog(
            initial = minutes,
            onOk = { minutes = it; prefs.lastMin = it; showCustom = false },
            onCancel = { showCustom = false }
        )
        if (showAdmin) InfoDialog(
            title = "Гасить экран по окончании",
            text = "Когда таймер закончится, приложение остановит музыку и погасит экран. " +
                "Чтобы Android разрешил гасить экран, нужно включить для приложения " +
                "«администратора устройства». Это даёт только одно: гасить экран. " +
                "Удалять данные или следить за вами приложение не сможет.\n\n" +
                "Сейчас откроется системное окно: нажмите «Активировать».",
            ok = "Продолжить",
            cancel = "Не сейчас",
            onOk = { showAdmin = false; prefs.adminAsked = true; askNotifications(); requestAdmin() },
            onCancel = { showAdmin = false; prefs.adminAsked = true; askNotifications() }
        )
        when (updStage) {
            1 -> InfoDialog(
                title = "Доступно обновление",
                text = "Новая версия ${upd?.version}.",
                ok = "Обновить", cancel = "Позже",
                onOk = { doUpdate() }, onCancel = { updStage = 0 }
            )
            2 -> InfoDialog(
                title = "Нужно разрешение",
                text = "Чтобы поставить обновление, Android просит разрешение «Установка из " +
                    "неизвестных источников» для этого приложения. Оно нужно только, чтобы открыть " +
                    "скачанный файл обновления. Включите переключатель, вернитесь назад и " +
                    "нажмите «Обновить» ещё раз.",
                ok = "Открыть настройку", cancel = "Отмена",
                onOk = {
                    updStage = 1
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                    )
                },
                onCancel = { updStage = 0 }
            )
            3 -> InfoDialog(
                title = "Скачиваю обновление",
                text = "$progress %",
                ok = null, cancel = null, onOk = {}, onCancel = {}
            )
            4 -> InfoDialog(
                title = "Не получилось скачать",
                text = "Проверьте интернет и попробуйте позже.",
                ok = "Понятно", cancel = null, onOk = { updStage = 0 }, onCancel = {}
            )
        }
    }
}

@Composable
private fun Pill(
    text: String, selected: Boolean = false, modifier: Modifier = Modifier,
    outline: Boolean = false, onClick: () -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .then(if (outline) Modifier.border(1.dp, Color(0xFF4A3A20), RoundedCornerShape(22.dp)) else Modifier)
            .background(if (selected) Amber else if (outline) Bg else ChipBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text,
            style = TextStyle(
                color = if (selected) OnAmber else if (outline) Amber else Cream,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clickable { onChange(!checked) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(5.dp))
                .border(2.dp, Amber, RoundedCornerShape(5.dp))
                .background(if (checked) Amber else Bg),
            contentAlignment = Alignment.Center
        ) {
            if (checked) BasicText("✓", style = TextStyle(color = OnAmber, fontSize = 15.sp, fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.width(12.dp))
        BasicText(text, style = TextStyle(color = Cream, fontSize = 16.sp))
    }
}

@Composable
private fun MainScreen(
    minutes: Int, fade: Boolean, step: Int,
    onPick: (Int) -> Unit, onCustom: () -> Unit, onFade: (Boolean) -> Unit,
    onStart: () -> Unit, onStop: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit
) {
    val running = TimerState.running
    val shown = if (running) TimerState.remainingMs else minutes * 60_000L
    val progress = if (running && TimerState.totalMs > 0)
        (TimerState.remainingMs.toFloat() / TimerState.totalMs).coerceIn(0f, 1f) else 1f

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            BasicText("Таймер сна", style = TextStyle(color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Medium))
            Box(
                Modifier.align(Alignment.CenterEnd).size(48.dp).clickable(onClick = onSettings),
                contentAlignment = Alignment.Center
            ) { BasicText("⋮", style = TextStyle(color = Muted, fontSize = 28.sp)) }
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 10.dp.toPx()
                val inset = w / 2
                val sz = Size(size.width - w, size.height - w)
                drawArc(RingBg, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
                if (running) drawArc(
                    Amber, -90f, 360f * progress, false, Offset(inset, inset), sz,
                    style = Stroke(w, cap = StrokeCap.Round)
                )
            }
            BasicText(
                formatTime(shown),
                style = TextStyle(color = Cream, fontSize = 56.sp, fontWeight = FontWeight.Light)
            )
        }
        Spacer(Modifier.height(28.dp))
        if (!running) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (m in listOf(15, 30, 45, 60)) {
                    Pill("$m", selected = minutes == m, modifier = Modifier.width(68.dp)) { onPick(m) }
                }
            }
            Spacer(Modifier.height(12.dp))
            val custom = minutes !in listOf(15, 30, 45, 60)
            Pill(if (custom) "Своё: $minutes мин" else "Своё время", selected = custom, outline = true, onClick = onCustom)
        } else {
            Pill("+$step мин", onClick = onAdd)
        }
        Spacer(Modifier.height(18.dp))
        CheckRow("Плавно убавлять звук в конце", fade, onFade)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                .background(if (running) StopBg else Amber)
                .clickable(onClick = if (running) onStop else onStart)
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                if (running) "Стоп" else "Старт",
                style = TextStyle(color = if (running) Amber else OnAmber, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    step: Int, adminOn: Boolean, checkMsg: String,
    onBack: () -> Unit, onStep: (Int) -> Unit, onAdmin: () -> Unit,
    onBattery: () -> Unit, onCheck: () -> Unit
) {
    var showBattery by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart).clickable(onClick = onBack).padding(end = 16.dp, top = 8.dp, bottom = 8.dp)) {
                BasicText("‹ Назад", style = TextStyle(color = Amber, fontSize = 16.sp))
            }
            BasicText("Настройки", style = TextStyle(color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Medium))
        }
        Spacer(Modifier.height(24.dp))
        BasicText("Кнопка «+ время» добавляет, мин", style = TextStyle(color = Cream, fontSize = 16.sp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in listOf(10, 15, 30, 45, 60)) Pill("$m", selected = step == m) { onStep(m) }
        }
        Spacer(Modifier.height(32.dp))
        BasicText("Гасить экран по окончании", style = TextStyle(color = Cream, fontSize = 16.sp))
        Spacer(Modifier.height(8.dp))
        if (adminOn) BasicText("Включено", style = TextStyle(color = Muted, fontSize = 16.sp))
        else Pill("Разрешить", outline = true, onClick = onAdmin, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(32.dp))
        Pill("Экономия батареи Samsung", outline = true, onClick = { showBattery = !showBattery })
        if (showBattery) {
            Spacer(Modifier.height(12.dp))
            BasicText(
                "Чтобы Samsung не усыплял таймер при погашенном экране:\n" +
                    "1. Настройки → Приложения → Таймер сна → Батарея → «Без ограничений».\n" +
                    "2. Настройки → Батарея → Ограничения фонового использования → " +
                    "«Никогда не спящие приложения» → «+» → Таймер сна.\n" +
                    "3. Выключите «Автоматически оптимизировать» для этого приложения.",
                style = TextStyle(color = Muted, fontSize = 15.sp, lineHeight = 22.sp)
            )
            Spacer(Modifier.height(12.dp))
            Pill("Открыть настройки батареи", outline = true, onClick = onBattery)
        }
        Spacer(Modifier.height(32.dp))
        BasicText(
            "Версия ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = TextStyle(color = Muted, fontSize = 15.sp)
        )
        Spacer(Modifier.height(8.dp))
        Pill("Проверить обновление", outline = true, onClick = onCheck)
        if (checkMsg.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            BasicText(checkMsg, style = TextStyle(color = Muted, fontSize = 15.sp))
        }
    }
}

@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF1D1912)).padding(24.dp)
    ) { content() }
}

@Composable
private fun InfoDialog(
    title: String, text: String, ok: String?, cancel: String?,
    onOk: () -> Unit, onCancel: () -> Unit
) {
    Dialog(onDismissRequest = { if (cancel != null) onCancel() }) {
        DialogCard {
            BasicText(title, style = TextStyle(color = Cream, fontSize = 20.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.height(12.dp))
            BasicText(text, style = TextStyle(color = Muted, fontSize = 16.sp, lineHeight = 22.sp))
            if (ok != null || cancel != null) {
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (cancel != null) {
                        Pill(cancel, onClick = onCancel)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (ok != null) Pill(ok, selected = true, onClick = onOk)
                }
            }
        }
    }
}

@Composable
private fun CustomDialog(initial: Int, onOk: (Int) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in 1..600 }
    Dialog(onDismissRequest = onCancel) {
        DialogCard {
            BasicText("Своё время, мин", style = TextStyle(color = Cream, fontSize = 20.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.height(16.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(3) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(color = Cream, fontSize = 32.sp, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Amber),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ChipBg).padding(16.dp)
            )
            Spacer(Modifier.height(6.dp))
            BasicText("От 1 до 600", style = TextStyle(color = Muted, fontSize = 14.sp))
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill("Отмена", onClick = onCancel)
                Spacer(Modifier.width(8.dp))
                Pill("Готово", selected = value != null, onClick = { value?.let(onOk) })
            }
        }
    }
}
