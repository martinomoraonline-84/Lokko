package com.lokko.applock

import android.app.Activity
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VaultTab(val label: String, val icon: ImageVector) {
    APPS("Apps", Icons.Filled.Apps),
    BLOQUEO("Bloqueo", Icons.Filled.Lock),
    CAMUFLAJE("Camuflaje", Icons.Filled.VisibilityOff),
    PERMISOS("Permisos", Icons.Filled.Security)
}

private data class InstalledApp(val packageName: String, val label: String)

/**
 * Pantalla principal (vault desbloqueado). Reproduce el diseño de la foto:
 * cabecera con cocodrilo, pestañas de cristal, buscador y tarjetas apiladas.
 */
@Composable
fun VaultHome(
    vault: SecurityVault,
    palette: LokkoPalette,
    nightMode: Boolean,
    onToggleNight: (Boolean) -> Unit,
    onLockNow: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    // Modo Espejo (sesión señuelo): solo Apps y Permisos, sin rastro de la
    // configuración real (huella/seguridad, camuflaje). Cero indicadores.
    val tabs = if (DecoySession.isDecoyActive) {
        listOf(VaultTab.APPS, VaultTab.PERMISOS)
    } else {
        VaultTab.entries
    }

    // ----- Firebase Remote Config: promo -----
    var promo by remember { mutableStateOf<Promo?>(null) }
    var promoDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { promo = PromoConfig.fetch() }

    LokkoBackground(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            HeaderCard(vault, palette, nightMode, onToggleNight)
            Spacer(Modifier.height(12.dp))
            TabsBar(tabs, tab, palette) { tab = it }
            Spacer(Modifier.height(12.dp))

            val activePromo = promo
            if (!promoDismissed && activePromo != null &&
                activePromo.active && activePromo.text.isNotBlank()
            ) {
                PromoBanner(
                    text = activePromo.text,
                    palette = palette,
                    onDismiss = { promoDismissed = true }
                )
                Spacer(Modifier.height(10.dp))
            }

            when (tabs[tab.coerceAtMost(tabs.size - 1)]) {
                VaultTab.APPS -> AppsTab(
                    vault = vault,
                    palette = palette,
                    onGoHuella = { tab = tabs.indexOf(VaultTab.BLOQUEO).coerceAtLeast(0) },
                    onGoCamouflage = { tab = tabs.indexOf(VaultTab.CAMUFLAJE).coerceAtLeast(0) },
                    onGoPermissions = { tab = tabs.indexOf(VaultTab.PERMISOS).coerceAtLeast(0) },
                    onLockNow = onLockNow
                )

                VaultTab.BLOQUEO -> HuellaTab(vault, palette)
                VaultTab.CAMUFLAJE -> CamouflageTab(vault, palette)
                VaultTab.PERMISOS -> PermissionsTab(palette)
            }
        }
    }
}

// =====================================================================
//  Cabecera + pestañas
// =====================================================================

@Composable
private fun HeaderCard(
    vault: SecurityVault,
    palette: LokkoPalette,
    nightMode: Boolean,
    onToggleNight: (Boolean) -> Unit
) {
    LiquidGlassCard(palette = palette, cornerRadius = 26.dp, contentPadding = 14.dp, strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            AnimatedCrocLogo(modifier = Modifier.size(62.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Lokko", color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Bóveda Liquid",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 14.sp
                )
                Text("Glass", color = palette.textSecondary, fontSize = 12.sp, lineHeight = 14.sp)
            }
            Text(
                text = if (nightMode) "NOCHE" else "DÍA",
                color = palette.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleNight(!nightMode) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun TabsBar(
    tabs: List<VaultTab>,
    selected: Int,
    palette: LokkoPalette,
    onSelect: (Int) -> Unit
) {
    LiquidGlassCard(palette = palette, cornerRadius = 22.dp, contentPadding = 6.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, item ->
                PillTab(
                    icon = item.icon,
                    text = item.label,
                    selected = index == selected,
                    palette = palette,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// =====================================================================
//  Pestaña Apps
// =====================================================================

@Composable
private fun AppsTab(
    vault: SecurityVault,
    palette: LokkoPalette,
    onGoHuella: () -> Unit,
    onGoCamouflage: () -> Unit,
    onGoPermissions: () -> Unit,
    onLockNow: () -> Unit
) {
    val context = LocalContext.current
    val decoyActive = DecoySession.isDecoyActive
    var query by remember { mutableStateOf("") }
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    // En sesión señuelo la lista vive solo en memoria (DecoySession): nunca se
    // lee ni se escribe la lista real `locked_packages`.
    var locked by remember {
        mutableStateOf(
            if (decoyActive) DecoySession.sessionLockedPackages ?: vault.getDecoyLockedPackages()
            else vault.getLockedPackages()
        )
    }
    var loaded by remember { mutableStateOf(false) }
    val accessEnabled by rememberAccessibilityEnabled()

    LaunchedEffect(Unit) {
        val list = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .asSequence()
                    .filter { it.packageName != context.packageName }
                    .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                    .map { InstalledApp(it.packageName, pm.getApplicationLabel(it).toString()) }
                    .sortedBy { it.label.lowercase() }
                    .toList()
            }.getOrDefault(emptyList())
        }
        installed = list
        loaded = true
    }

    // Modo Espejo: solo se ven las apps elegidas para el señuelo.
    val visible = remember(installed, locked, decoyActive) {
        if (decoyActive) installed.filter { locked.contains(it.packageName) } else installed
    }

    val filtered = remember(visible, query) {
        if (query.isBlank()) visible
        else visible.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 26.dp)
    ) {
        item { SearchField(query, { query = it }, palette) }

        if (!decoyActive) {
            item { FingerKeyInfoCard(vault, palette, onGoHuella) }
        }

        if (loaded && filtered.isEmpty()) {
            item {
                LiquidGlassCard(palette = palette, cornerRadius = 18.dp) {
                    Text(
                        "No se encontraron apps con ese nombre.",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }

        items(filtered, key = { it.packageName }) { app ->
            AppRow(
                app = app,
                palette = palette,
                locked = locked.contains(app.packageName),
                onOpen = if (decoyActive) {
                    { GhostPinLauncher.launchPackage(context, app.packageName) }
                } else null,
                onToggle = { value ->
                    when {
                        // Espejo: el cambio se queda en la sesión, nunca en disco.
                        decoyActive -> {
                            val current = locked.toMutableSet()
                            if (value) current.add(app.packageName) else current.remove(app.packageName)
                            DecoySession.updateSessionLocked(current)
                            locked = current
                        }
                        !accessEnabled -> {
                            // Obligatorio: no se puede guardar sin Accesibilidad.
                            showAccessibilityRequiredToast(context)
                        }
                        else -> {
                            vault.togglePackageLock(app.packageName, value)
                            locked = vault.getLockedPackages()
                        }
                    }
                }
            )
        }

        if (!decoyActive) {
            item { QuickCardCamouflage(vault, palette, onGoCamouflage) }
        }
        item { QuickCardPermissions(palette, onGoPermissions) }
        item {
            Spacer(Modifier.height(4.dp))
            LockNowButton(palette, onLockNow)
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, palette: LokkoPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.glassFill)
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = palette.textSecondary, fontSize = 17.sp)
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Buscar apps…", color = palette.textSecondary, fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                cursorBrush = Brush.verticalGradient(listOf(palette.accent, palette.accent)),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AppRow(
    app: InstalledApp,
    palette: LokkoPalette,
    locked: Boolean,
    onOpen: (() -> Unit)? = null,
    onToggle: (Boolean) -> Unit
) {
    LiquidGlassCard(
        palette = palette,
        cornerRadius = 20.dp,
        contentPadding = 13.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            InstalledAppIcon(app.packageName, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                app.label,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            LokkoSwitch(checked = locked, onCheckedChange = onToggle, palette = palette)
        }
    }
}

@Composable
private fun FingerKeyInfoCard(vault: SecurityVault, palette: LokkoPalette, onClick: () -> Unit) {
    LiquidGlassCard(palette = palette, cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Huella & Clave", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Misma huella del teléfono o dedo dedicado.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
            MiniAction("Ajustar", palette, onClick)
        }
    }
}

@Composable
private fun QuickCardCamouflage(vault: SecurityVault, palette: LokkoPalette, onClick: () -> Unit) {
    val mode = CamouflageManager.current(LocalContext.current)
    LiquidGlassCard(palette = palette, cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            DisguiseIcon(mode, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(mode.label, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(mode.subtitle, color = palette.textSecondary, fontSize = 11.sp)
            }
            StatusPill(active = true, palette = palette)
            Spacer(Modifier.width(6.dp))
            MiniAction("Ver", palette, onClick)
        }
    }
}

@Composable
private fun QuickCardPermissions(palette: LokkoPalette, onClick: () -> Unit) {
    val context = LocalContext.current
    val overlayOk = LokkoPermissions.canDrawOverlays(context)
    val accessOk = LokkoPermissions.isAccessibilityEnabled(context)

    LiquidGlassCard(palette = palette, cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Permisos de bloqueo", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Superposición ${if (overlayOk) "OK" else "pendiente"} · Accesibilidad ${if (accessOk) "OK" else "pendiente"}",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
            StatusPill(active = overlayOk && accessOk, palette = palette)
            Spacer(Modifier.width(6.dp))
            MiniAction("Revisar", palette, onClick)
        }
    }
}

@Composable
private fun LockNowButton(palette: LokkoPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accent),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "Bloquear Lokko ahora",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .clickable { onClick() }
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun MiniAction(text: String, palette: LokkoPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.accentSoft)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(text, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

// =====================================================================
//  Pestaña Huella (nivel de seguridad)
// =====================================================================

@Composable
private fun HuellaTab(vault: SecurityVault, palette: LokkoPalette) {
    val context = LocalContext.current
    var showPinDialog by remember { mutableStateOf(false) }
    var showPatternDialog by remember { mutableStateOf(false) }
    var showQuestions by remember { mutableStateOf(false) }
    var showEmail by remember { mutableStateOf(false) }
    var showDedicatedFinger by remember { mutableStateOf(false) }
    var dedicatedFinger by remember { mutableStateOf(vault.dedicatedFinger()) }
    var biometricOn by remember { mutableStateOf(vault.biometricEnabled) }
    val currentMethod = vault.primaryMethod()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AccountCard(vault, palette)

        LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
            Text("Nivel de seguridad", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Lokko admite 3 métodos. Solo se guarda una huella lógica: tu clave, tu patrón o la huella del teléfono.",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))

            LockMethod.entries.forEach { method ->
                val active = if (method == LockMethod.BIOMETRIC) {
                    biometricOn || currentMethod == LockMethod.BIOMETRIC
                } else {
                    currentMethod == method
                }
                MethodRow(method, active, palette) {
                    when (method) {
                        LockMethod.PIN -> showPinDialog = true
                        LockMethod.PATTERN -> showPatternDialog = true
                        LockMethod.BIOMETRIC -> {
                            if (BiometricHelper.isAvailable(context)) {
                                biometricOn = !biometricOn
                                vault.biometricEnabled = biometricOn
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        LiquidGlassCard(
            palette = palette,
            cornerRadius = 22.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showDedicatedFinger = true }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dedo dedicado", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        dedicatedFinger.label,
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        if (dedicatedFinger == DedicatedFinger.PHONE) {
                            "Cualquier huella registrada en el teléfono abre Lokko."
                        } else {
                            "Preferencia guardada. Android no verifica un dedo concreto: vale cualquiera registrada."
                        },
                        color = palette.textSecondary,
                        fontSize = 10.sp
                    )
                }
                MiniAction("Elegir", palette) { showDedicatedFinger = true }
            }
        }

        LiquidGlassCard(palette = palette, cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Preguntas de seguridad", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    val qs = vault.getQuestions()
                    Text(
                        if (qs.size == SecurityVault.QUESTIONS_COUNT) {
                            qs.joinToString(" · ") { it.question }
                        } else {
                            "Sin configurar"
                        },
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 2
                    )
                }
                MiniAction("Editar", palette) { showQuestions = true }
            }
        }

        LiquidGlassCard(palette = palette, cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Correo de recuperación", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        vault.getRecoveryEmail().ifBlank { "Sin correo" } +
                            if (vault.emailVerified) " · confirmado ✓" else " · sin confirmar",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
                MiniAction(if (vault.emailVerified) "Cambiar" else "Confirmar", palette) { showEmail = true }
            }
        }

        LiquidGlassCard(palette = palette, cornerRadius = 22.dp) {
            Text("Probar desbloqueo", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Comprueba que tu huella funciona. Si falla, revisa Ajustes → Seguridad → Huella.",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            MiniAction("Probar huella ahora", palette) {
                val activity = context as? androidx.fragment.app.FragmentActivity
                activity?.let {
                    val finger = vault.dedicatedFinger()
                    BiometricHelper(it).authenticate(
                        title = "Lokko · prueba de huella",
                        subtitle = if (finger == DedicatedFinger.PHONE) {
                            "Confirma tu huella"
                        } else {
                            "Preferencia: ${finger.label}. El sistema acepta cualquiera registrada."
                        },
                        onSuccess = {},
                        onError = {}
                    )
                }
            }
        }

        LockFrequencyCard(vault, palette)

        DecoyCard(vault, palette)
    }

    if (showPinDialog) {
        ChangePinDialog(vault, palette, onDismiss = { showPinDialog = false })
    }
    if (showPatternDialog) {
        ChangePatternDialog(vault, palette, onDismiss = { showPatternDialog = false })
    }
    if (showQuestions) {
        QuestionsDialog(vault, palette, onDismiss = { showQuestions = false })
    }
    if (showEmail) {
        EmailDialog(vault, palette, onDismiss = { showEmail = false })
    }
    if (showDedicatedFinger) {
        DedicatedFingerDialog(
            current = dedicatedFinger,
            palette = palette,
            onDismiss = { showDedicatedFinger = false },
            onPick = {
                dedicatedFinger = it
                vault.setDedicatedFingerId(it.id)
                showDedicatedFinger = false
            }
        )
    }
}

// =====================================================================
//  Tarjeta "Frecuencia de Bloqueo" (motor de sesiones)
// =====================================================================

@Composable
private fun LockFrequencyCard(vault: SecurityVault, palette: LokkoPalette) {
    var lockMode by remember { mutableStateOf(vault.getLockMode()) }
    var graceMinutes by remember { mutableIntStateOf(vault.getGraceMinutes()) }
    var unlockAll by remember { mutableStateOf(vault.isUnlockAllApps()) }

    LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
        Text("Frecuencia de Bloqueo", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Cuándo vuelve a pedir la clave una app ya desbloqueada.",
            color = palette.textSecondary,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))

        LockModeRadioRow(
            palette = palette,
            selected = lockMode == SecurityVault.LOCK_MODE_IMMEDIATE,
            title = "Inmediato (estricto)",
            subtitle = "Pide la clave cada vez que sales de la app"
        ) {
            vault.setLockMode(SecurityVault.LOCK_MODE_IMMEDIATE)
            lockMode = SecurityVault.LOCK_MODE_IMMEDIATE
        }
        LockModeRadioRow(
            palette = palette,
            selected = lockMode == SecurityVault.LOCK_MODE_UNTIL_APP_CLOSED,
            title = "Solo al cerrar la app",
            subtitle = "Si sigue viva en segundo plano, no vuelve a pedirla"
        ) {
            vault.setLockMode(SecurityVault.LOCK_MODE_UNTIL_APP_CLOSED)
            lockMode = SecurityVault.LOCK_MODE_UNTIL_APP_CLOSED
        }
        LockModeRadioRow(
            palette = palette,
            selected = lockMode == SecurityVault.LOCK_MODE_UNTIL_SCREEN_OFF,
            title = "Hasta apagar la pantalla",
            subtitle = "Lo desbloqueado sigue abierto hasta apagar la pantalla"
        ) {
            vault.setLockMode(SecurityVault.LOCK_MODE_UNTIL_SCREEN_OFF)
            lockMode = SecurityVault.LOCK_MODE_UNTIL_SCREEN_OFF
        }
        LockModeRadioRow(
            palette = palette,
            selected = lockMode == SecurityVault.LOCK_MODE_GRACE_TIME,
            title = "Tiempo de gracia",
            subtitle = "Reabre sin clave durante unos minutos después de salir"
        ) {
            vault.setLockMode(SecurityVault.LOCK_MODE_GRACE_TIME)
            lockMode = SecurityVault.LOCK_MODE_GRACE_TIME
        }

        if (lockMode == SecurityVault.LOCK_MODE_GRACE_TIME) {
            Spacer(Modifier.height(8.dp))
            Text("Minutos de gracia", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                        .clickable {
                            vault.setGraceMinutes(graceMinutes - 1)
                            graceMinutes = vault.getGraceMinutes()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("−", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "$graceMinutes min",
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                        .clickable {
                            vault.setGraceMinutes(graceMinutes + 1)
                            graceMinutes = vault.getGraceMinutes()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecurityVault.GRACE_OPTIONS_MINUTES.forEach { minutes ->
                    val active = graceMinutes == minutes
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) palette.accent else palette.glassFill)
                            .border(1.dp, if (active) palette.accent else palette.divider, RoundedCornerShape(12.dp))
                            .clickable {
                                vault.setGraceMinutes(minutes)
                                graceMinutes = minutes
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${minutes}m",
                            color = if (active) Color.White else palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Cuenta desde que sales de la app (Home o Recientes).", color = palette.textSecondary, fontSize = 11.sp)
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Desbloquear todas las apps a la vez", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Al desbloquear una, el resto queda abierto hasta que se cumpla la condición de re-bloqueo del modo elegido.",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
            LokkoSwitch(
                checked = unlockAll,
                onCheckedChange = {
                    vault.setUnlockAllApps(it)
                    unlockAll = it
                },
                palette = palette
            )
        }
    }
}

@Composable
private fun LockModeRadioRow(
    palette: LokkoPalette,
    selected: Boolean,
    title: String,
    subtitle: String,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.sp, color = palette.textSecondary)
        }
    }
}

// =====================================================================
//  Tarjeta "PIN Fantasma (Modo Señuelo)" — solo sesión maestra
// =====================================================================

@Composable
private fun DecoyCard(vault: SecurityVault, palette: LokkoPalette) {
    var decoyEnabled by remember { mutableStateOf(vault.isDecoyEnabled()) }
    var hasDecoyPin by remember { mutableStateOf(vault.hasDecoyPin()) }
    var editingDecoyPin by remember { mutableStateOf(!vault.hasDecoyPin()) }
    var decoyPinField by remember { mutableStateOf("") }
    var decoyPinConfirm by remember { mutableStateOf("") }
    var decoyMsg by remember { mutableStateOf("") }
    var decoyAppCount by remember { mutableIntStateOf(vault.getDecoyLockedPackages().size) }
    var showAppPicker by remember { mutableStateOf(false) }
    var decoyScope by remember { mutableStateOf(vault.getDecoyScope()) }
    var decoyFakeStyle by remember { mutableStateOf(vault.getDecoyFakeStyle()) }
    var disableBioOnDecoy by remember { mutableStateOf(vault.isDisableBiometricOnDecoy()) }

    LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
        Text("Clave fantasma", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Una segunda clave. Al teclearla se abre la app que elijas, no la bóveda real.",
            color = palette.textSecondary,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Activar clave fantasma", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            LokkoSwitch(
                checked = decoyEnabled,
                onCheckedChange = {
                    if (!hasDecoyPin) return@LokkoSwitch
                    vault.setDecoyEnabled(it)
                    decoyEnabled = it
                },
                palette = palette
            )
        }
        if (!hasDecoyPin) {
            Text("Define primero una clave fantasma para poder activarla.", color = palette.textSecondary, fontSize = 11.sp)
        }

        if (editingDecoyPin) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Clave maestra: la de esta sesión (ya está puesta).",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            DecoyPinField(decoyPinField, { if (it.length <= SecurityVault.PIN_LENGTH && it.all(Char::isDigit)) decoyPinField = it }, "Clave fantasma (6 dígitos)", palette)
            Spacer(Modifier.height(8.dp))
            DecoyPinField(decoyPinConfirm, { if (it.length <= SecurityVault.PIN_LENGTH && it.all(Char::isDigit)) decoyPinConfirm = it }, "Confirmar clave fantasma", palette)
            if (decoyMsg.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(decoyMsg, color = palette.danger, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.accent)
                    .clickable {
                        decoyMsg = when {
                            decoyPinField != decoyPinConfirm -> "La confirmación no coincide"
                            else -> {
                                val error = vault.validateDecoyPin(decoyPinField, masterPinPlain = null)
                                if (error == null) {
                                    vault.setDecoyPin(decoyPinField)
                                    vault.setDecoyEnabled(true)
                                    hasDecoyPin = true
                                    decoyEnabled = true
                                    editingDecoyPin = false
                                    decoyPinField = ""
                                    decoyPinConfirm = ""
                                    ""
                                } else error
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Guardar clave fantasma", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else {
            MiniAction("Cambiar clave fantasma", palette) { editingDecoyPin = true }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("App que se abre", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Al teclear la clave fantasma se lanza esta app (la primera de la lista).",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            MiniAction("Elegir ($decoyAppCount)", palette) { showAppPicker = true }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Si durante la clave fantasma se abre una app protegida de verdad:",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        DecoyRadioRow(
            palette = palette,
            selected = decoyScope == SecurityVault.DECOY_SCOPE_LOKKO_ONLY,
            label = "No intervenir (solo abre la app fantasma)"
        ) {
            vault.setDecoyScope(SecurityVault.DECOY_SCOPE_LOKKO_ONLY)
            decoyScope = SecurityVault.DECOY_SCOPE_LOKKO_ONLY
        }
        DecoyRadioRow(
            palette = palette,
            selected = decoyScope == SecurityVault.DECOY_SCOPE_AND_APPS,
            label = "Simular fallo de la app (también al abrir apps protegidas)"
        ) {
            vault.setDecoyScope(SecurityVault.DECOY_SCOPE_AND_APPS)
            decoyScope = SecurityVault.DECOY_SCOPE_AND_APPS
        }
        if (decoyScope == SecurityVault.DECOY_SCOPE_AND_APPS) {
            Spacer(Modifier.height(4.dp))
            DecoyRadioRow(
                palette = palette,
                selected = decoyFakeStyle == SecurityVault.DECOY_FAKE_ERROR,
                label = "Mostrar error de conexión"
            ) {
                vault.setDecoyFakeStyle(SecurityVault.DECOY_FAKE_ERROR)
                decoyFakeStyle = SecurityVault.DECOY_FAKE_ERROR
            }
            DecoyRadioRow(
                palette = palette,
                selected = decoyFakeStyle == SecurityVault.DECOY_FAKE_BLANK,
                label = "Mostrar pantalla vacía"
            ) {
                vault.setDecoyFakeStyle(SecurityVault.DECOY_FAKE_BLANK)
                decoyFakeStyle = SecurityVault.DECOY_FAKE_BLANK
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Desactivar huella al entrar con clave fantasma", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "La huella queda desactivada hasta que vuelvas a entrar con la clave maestra.",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
            LokkoSwitch(
                checked = disableBioOnDecoy,
                onCheckedChange = {
                    vault.setDisableBiometricOnDecoy(it)
                    disableBioOnDecoy = it
                },
                palette = palette
            )
        }
    }

    if (showAppPicker) {
        DecoyAppPickerDialog(
            vault = vault,
            palette = palette,
            onDismiss = { count ->
                decoyAppCount = count
                showAppPicker = false
            }
        )
    }
}

@Composable
private fun DecoyPinField(value: String, onChange: (String) -> Unit, label: String, palette: LokkoPalette) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(label, color = palette.textSecondary, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(13.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.divider,
            cursorColor = palette.accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun DecoyRadioRow(
    palette: LokkoPalette,
    selected: Boolean,
    label: String,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.sp, color = palette.textPrimary)
    }
}

@Composable
private fun DecoyAppPickerDialog(vault: SecurityVault, palette: LokkoPalette, onDismiss: (Int) -> Unit) {
    val context = LocalContext.current
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var selected by remember { mutableStateOf(vault.getDecoyLockedPackages()) }

    LaunchedEffect(Unit) {
        installed = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .asSequence()
                    .filter { it.packageName != context.packageName }
                    .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                    .map { InstalledApp(it.packageName, pm.getApplicationLabel(it).toString()) }
                    .sortedBy { it.label.lowercase() }
                    .toList()
            }.getOrDefault(emptyList())
        }
    }

    fun saveAndClose() {
        vault.setDecoyLockedPackages(selected)
        onDismiss(selected.size)
    }

    LokkoDialog(onDismiss = { saveAndClose() }, palette = palette) {
        Text("App de la clave fantasma", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "La primera marcada es la que se abre al teclear la clave fantasma.",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.height(360.dp)) {
            items(installed, key = { it.packageName }) { app ->
                val checked = selected.contains(app.packageName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selected = selected.toMutableSet().apply {
                                if (checked) remove(app.packageName) else add(app.packageName)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            selected = selected.toMutableSet().apply {
                                if (it) add(app.packageName) else remove(app.packageName)
                            }
                        }
                    )
                    Spacer(Modifier.width(4.dp))
                    InstalledAppIcon(app.packageName, size = 30.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(app.label, color = palette.textPrimary, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MiniAction("Listo (${selected.size})", palette) { saveAndClose() }
    }
}

@Composable
private fun MethodRow(method: LockMethod, active: Boolean, palette: LokkoPalette, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) palette.accentSoft else palette.glassFill)
            .border(
                1.dp,
                if (active) palette.accent else palette.divider,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(method.label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(method.subtitle, color = palette.textSecondary, fontSize = 11.sp)
        }
        StatusPill(active, palette, activeLabel = "En uso", idleLabel = "Elegir")
    }
}

// =====================================================================
//  Pestaña Camuflaje
// =====================================================================

@Composable
private fun CamouflageTab(vault: SecurityVault, palette: LokkoPalette) {
    val context = LocalContext.current
    var current by remember { mutableStateOf(CamouflageManager.current(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
            Text("Iconos de camuflaje", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Elige qué icono y nombre verás en el launcher. El paquete interno com.lokko.applock NO cambia.",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }

        DisguiseMode.entries.chunked(2).forEach { rowModes ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowModes.forEach { mode ->
                    Box(modifier = Modifier.weight(1f)) {
                        CamouflageCard(
                            mode = mode,
                            active = current == mode,
                            palette = palette,
                            onClick = {
                                CamouflageManager.applyDisguise(context, mode)
                                current = mode
                            }
                        )
                    }
                }
                if (rowModes.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        LiquidGlassCard(palette = palette, cornerRadius = 20.dp) {
            Text("¿Cómo vuelvo a abrir Lokko?", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Con el icono elegido o marcando *#*#1234#*#* en el teléfono. También desde Ajustes → Aplicaciones → Lokko.",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }

        NoteCard(
            palette,
            "El camuflaje no cambia el nombre del sistema de la app: sigue apareciendo como Lokko en Ajustes → Aplicaciones."
        )
    }
}

@Composable
private fun CamouflageCard(
    mode: DisguiseMode,
    active: Boolean,
    palette: LokkoPalette,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(if (active) palette.accentSoft else palette.glassFill)
            .border(
                width = if (active) 1.6.dp else 1.dp,
                color = if (active) palette.accent else palette.divider,
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DisguiseIcon(mode, size = 58.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            mode.label,
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Text(
            mode.subtitle,
            color = palette.textSecondary,
            fontSize = 9.sp,
            maxLines = 2,
            lineHeight = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        StatusPill(active = active, palette = palette)
    }
}

// =====================================================================
//  Pestaña Permisos
// =====================================================================

@Composable
private fun PermissionsTab(palette: LokkoPalette) {
    val context = LocalContext.current
    val activity = context as? Activity
    var items by remember { mutableStateOf(LokkoPermissions.snapshot(context)) }
    var showGuide by remember { mutableStateOf(false) }
    val accessOk = items.firstOrNull { it.kind == LokkoPermissions.Kind.ACCESSIBILITY }?.granted == true

    // Refresco en vivo: vuelve de Ajustes y el estado se actualiza solo.
    LaunchedEffect(Unit) {
        while (true) {
            items = LokkoPermissions.snapshot(context)
            delay(1200)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
            val ready = items.filter { it.critical }.all { it.granted }
            Text(
                if (ready) "Bloqueo activo" else "Faltan permisos",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (ready) "Lokko puede bloquear apps ahora mismo."
                else "Activa superposición y accesibilidad para que el bloqueo funcione.",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    active = accessOk,
                    palette = palette,
                    activeLabel = "Accesibilidad ON",
                    idleLabel = "Accesibilidad OFF"
                )
                Spacer(Modifier.weight(1f))
                MiniAction("Otros permisos", palette) { showGuide = true }
            }
        }

        AccessibilityGuideSection(
            accessOk = accessOk,
            palette = palette,
            onOpenAppInfo = { activity?.let { LokkoPermissions.openAppDetails(it) } },
            onOpenAccessibility = { activity?.let { LokkoPermissions.openAccessibilitySettings(it) } }
        )

        items.forEach { item ->
            PermissionRow(item, palette) {
                activity?.let { LokkoPermissions.toggle(it, item) }
            }
        }

        NoteCard(
            palette,
            "Si el APK se instaló a mano (Android 13+), el servicio sale en gris hasta pulsar «Permitir ajustes restringidos» en la ficha de Lokko."
        )
    }

    if (showGuide) {
        GuideDialog(palette) { showGuide = false }
    }
}

@Composable
private fun AccessibilityGuideSection(
    accessOk: Boolean,
    palette: LokkoPalette,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    LiquidGlassCard(palette = palette, cornerRadius = 22.dp, strong = true) {
        Text("Activar accesibilidad", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (accessOk) "El servicio ya está activo. Conserva estos pasos por si Android lo apaga."
            else "Tres toques. En sideload, el paso 1 es obligatorio o Lokko aparece en gris.",
            color = palette.textSecondary,
            fontSize = 12.sp
        )
    }

    AccessibilityGuideStep(
        number = "1",
        title = "Permitir ajustes restringidos",
        body = "Ajustes → Apps → Lokko → menú ⋮ → Permitir ajustes restringidos.",
        imageRes = R.drawable.guide_step_restricted,
        imageDescription = "Ficha de Lokko con Permitir ajustes restringidos",
        actionLabel = "Abrir ficha de Lokko",
        palette = palette,
        onAction = onOpenAppInfo
    )
    AccessibilityGuideStep(
        number = "2",
        title = "Aplicaciones instaladas",
        body = "Ajustes → Accesibilidad → Aplicaciones instaladas.",
        imageRes = R.drawable.guide_step_accessibility,
        imageDescription = "Pantalla Accesibilidad, fila Aplicaciones instaladas",
        actionLabel = "Abrir Accesibilidad",
        palette = palette,
        onAction = onOpenAccessibility
    )
    AccessibilityGuideStep(
        number = "3",
        title = "Activa Lokko",
        body = "Pulsa «Lokko · Bloqueo de apps» y actívalo. Si está en gris, vuelve al paso 1.",
        imageRes = R.drawable.guide_step_installed,
        imageDescription = "Lokko · Bloqueo de apps en gris hasta permitir ajustes restringidos",
        actionLabel = "Abrir Accesibilidad",
        palette = palette,
        onAction = onOpenAccessibility
    )
}

@Composable
private fun AccessibilityGuideStep(
    number: String,
    title: String,
    body: String,
    imageRes: Int,
    imageDescription: String,
    actionLabel: String,
    palette: LokkoPalette,
    onAction: () -> Unit
) {
    LiquidGlassCard(palette = palette, cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(number, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Text(title, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text(body, color = palette.textSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Image(
            painter = painterResource(imageRes),
            contentDescription = imageDescription,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.accent)
                .clickable(onClick = onAction),
            contentAlignment = Alignment.Center
        ) {
            Text(actionLabel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionRow(item: LokkoPermissions.Item, palette: LokkoPalette, onAction: () -> Unit) {
    LiquidGlassCard(palette = palette, cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (item.granted) palette.success else palette.danger)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(item.description, color = palette.textSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            MiniAction(
                if (item.granted) "Desactivar" else if (item.critical) "Activar" else "Opcional",
                palette,
                onAction
            )
            Spacer(Modifier.width(8.dp))
            LokkoSwitch(
                checked = item.granted,
                onCheckedChange = { onAction() },
                palette = palette
            )
        }
    }
}

@Composable
private fun NoteCard(palette: LokkoPalette, text: String) {
    LiquidGlassCard(palette = palette, cornerRadius = 18.dp) {
        Text("Nota", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(text, color = palette.textSecondary, fontSize = 11.sp)
    }
}

// =====================================================================
//  Diálogo genérico de cristal
// =====================================================================

@Composable
fun LokkoDialog(
    onDismiss: () -> Unit,
    palette: LokkoPalette,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(if (palette.isNight) Color(0xFF2A1D16) else Color(0xFFFFFBF7))
                .border(1.dp, palette.divider, RoundedCornerShape(26.dp))
                .padding(18.dp),
            content = content
        )
    }
}

@Composable
private fun ChangePinDialog(vault: SecurityVault, palette: LokkoPalette, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var stage by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LokkoDialog(onDismiss, palette) {
        Text(
            if (stage == 0) "Nueva clave de 6 números" else "Repite la clave",
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            PinDots(
                count = 6,
                filled = if (stage == 0) pin.length else confirm.length,
                onColor = palette.accent,
                offColor = palette.divider,
                isError = error != null
            )
            Spacer(Modifier.height(14.dp))
            NumericKeypad(
                onDigit = { digit ->
                    if (stage == 0) {
                        if (pin.length < 6) pin += digit
                    } else {
                        if (confirm.length < 6) confirm += digit
                    }
                },
                onBackspace = {
                    if (stage == 0) { if (pin.isNotEmpty()) pin = pin.dropLast(1) }
                    else { if (confirm.isNotEmpty()) confirm = confirm.dropLast(1) }
                },
                onFingerprint = null,
                keyBg = palette.glassFillStrong,
                keyText = palette.textPrimary,
                keyBorder = palette.divider,
                keySize = 58.dp,
                horizontalSpacing = 10.dp,
                verticalSpacing = 8.dp
            )
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = palette.danger, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.glassFill)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Text("Cancelar", color = palette.textPrimary, fontSize = 13.sp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable {
                        if (stage == 0) {
                            if (pin.length == 6) {
                                stage = 1
                                error = null
                            } else {
                                error = "Faltan números"
                            }
                        } else {
                            if (confirm == pin) {
                                vault.savePin(pin)
                                vault.setPrimaryMethod(LockMethod.PIN)
                                onDismiss()
                            } else {
                                error = "No coinciden"
                                confirm = ""
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (stage == 0) "Siguiente" else "Guardar",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ChangePatternDialog(vault: SecurityVault, palette: LokkoPalette, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<List<Int>>(emptyList()) }
    var stage by remember { mutableIntStateOf(0) }
    var reset by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LokkoDialog(onDismiss, palette) {
        Text(
            if (stage == 0) "Dibuja el nuevo patrón" else "Repite el patrón",
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.glassFill)
                .padding(8.dp)
        ) {
            PatternGrid(
                modifier = Modifier.fillMaxWidth(),
                activeColor = palette.accent,
                inactiveColor = palette.textSecondary.copy(alpha = 0.4f),
                lineColor = palette.accent,
                error = error != null,
                resetSignal = reset,
                onComplete = { drawn ->
                    if (stage == 0) {
                        first = drawn
                        stage = 1
                        error = null
                        reset++
                    } else {
                        if (drawn == first) {
                            vault.savePattern(first)
                            vault.setPrimaryMethod(LockMethod.PATTERN)
                            onDismiss()
                        } else {
                            error = "Los patrones no coinciden"
                            first = emptyList()
                            stage = 0
                            reset++
                        }
                    }
                }
            )
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = palette.danger, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.glassFill)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Text("Cancelar", color = palette.textPrimary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun QuestionsDialog(vault: SecurityVault, palette: LokkoPalette, onDismiss: () -> Unit) {
    val stored = vault.getQuestions()
    val questionStates = remember {
        mutableStateListOf(
            stored.getOrNull(0)?.question ?: "",
            stored.getOrNull(1)?.question ?: ""
        )
    }
    val answerStates = remember { mutableStateListOf("", "") }
    var error by remember { mutableStateOf<String?>(null) }

    LokkoDialog(onDismiss, palette) {
        Text("Preguntas de seguridad", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Elige una pregunta de la lista, escribe la tuya o cambia la respuesta. Deben ser 2.",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .height(320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(2) { slot ->
                Column {
                    Text(
                        "Pregunta ${slot + 1}",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScrollCompat(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SecurityVault.SUGGESTED_QUESTIONS.take(5).forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (questionStates[slot] == suggestion) palette.accent
                                        else palette.glassFill
                                    )
                                    .clickable { questionStates[slot] = suggestion }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    suggestion.take(22),
                                    color = if (questionStates[slot] == suggestion) Color.White else palette.textSecondary,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    DialogTextField(
                        value = questionStates[slot],
                        onChange = { questionStates[slot] = it },
                        placeholder = "Pregunta (puedes escribir la tuya)",
                        palette = palette
                    )
                    Spacer(Modifier.height(6.dp))
                    DialogTextField(
                        value = answerStates[slot],
                        onChange = { answerStates[slot] = it },
                        placeholder = "Respuesta",
                        palette = palette
                    )
                }
            }
        }

        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = palette.danger, fontSize = 11.sp)
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.glassFill)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) { Text("Cancelar", color = palette.textPrimary, fontSize = 13.sp) }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable {
                        val q1 = questionStates[0].trim()
                        val q2 = questionStates[1].trim()
                        val a1 = answerStates[0].trim()
                        val a2 = answerStates[1].trim()
                        when {
                            q1.length < 4 || q2.length < 4 -> error = "Escribe 2 preguntas"
                            q1.lowercase() == q2.lowercase() -> error = "Las preguntas deben ser distintas"
                            a1.length < 2 || a2.length < 2 -> error = "Escribe 2 respuestas"
                            else -> {
                                vault.saveQuestions(listOf(q1 to a1, q2 to a2))
                                onDismiss()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) { Text("Guardar", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun DedicatedFingerDialog(
    current: DedicatedFinger,
    palette: LokkoPalette,
    onDismiss: () -> Unit,
    onPick: (DedicatedFinger) -> Unit
) {
    LokkoDialog(onDismiss, palette) {
        Text("Dedo dedicado", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Elige el mismo del móvil (por defecto) o un dedo concreto. Android no distingue el dedo por API pública: Lokko guarda tu preferencia, pero el sensor acepta cualquiera de las huellas registradas.",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DedicatedFinger.entries.forEach { finger ->
                val selected = finger == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.accentSoft else Color.Transparent)
                        .clickable { onPick(finger) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { onPick(finger) })
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(finger.label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (finger == DedicatedFinger.PHONE) {
                            Text("Por defecto", color = palette.textSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.glassFill)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) { Text("Cerrar", color = palette.textPrimary, fontSize = 13.sp) }
    }
}

@Composable
private fun EmailDialog(vault: SecurityVault, palette: LokkoPalette, onDismiss: () -> Unit) {
    val firebaseUser = remember {
        FirebaseAccount.currentUser()?.takeIf { !it.isAnonymous && !it.email.isNullOrBlank() }
    }
    val firebaseMode = firebaseUser != null
    var email by remember {
        mutableStateOf(
            firebaseUser?.email?.trim()?.lowercase()
                ?: vault.getRecoveryEmail()
        )
    }
    var codeSent by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(vault.emailVerified || FirebaseAccount.isEmailVerified()) }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isBackend = RecoveryMailer.isBackendConfigured()
    val typo = EmailUtils.typoSuggestion(email)

    LokkoDialog(onDismiss, palette) {
        Text("Correo de recuperación", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                firebaseMode -> "Firebase te envía un enlace real a ${firebaseUser?.email}. Revisa bandeja y spam."
                isBackend -> "Te enviaremos un código de 6 dígitos a tu correo."
                else -> "Sin Firebase ni servidor: el código se muestra aquí. No sale ningún correo."
            },
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(10.dp))
        if (firebaseMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.divider, RoundedCornerShape(13.dp))
                    .padding(12.dp)
            ) {
                Text("Correo de la cuenta", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(email, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            DialogTextField(
                value = email,
                onChange = {
                    email = it
                    verified = false
                    codeSent = false
                    error = null
                },
                placeholder = "tu@correo.com",
                palette = palette,
                keyboardType = KeyboardType.Email
            )
        }
        if (typo != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "⚠ ¿Quisiste escribir $typo? Así el código no llegará.",
                color = palette.danger,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        when {
                            verified -> palette.success.copy(alpha = 0.25f)
                            sending -> palette.accent.copy(alpha = 0.5f)
                            else -> palette.accent
                        }
                    )
                    .clickable(enabled = !verified && !sending) {
                        sending = true
                        error = null
                        scope.launch {
                            when {
                                firebaseMode -> {
                                    val target = firebaseUser?.email?.trim()?.lowercase().orEmpty()
                                    vault.setRecoveryEmail(target)
                                    val verify = FirebaseAccount.sendEmailVerification()
                                    val reset = FirebaseAccount.sendPasswordReset(target)
                                    sending = false
                                    when {
                                        verify.isSuccess || reset.isSuccess -> {
                                            codeSent = true
                                            val parts = buildList {
                                                if (verify.isSuccess) add("verificación")
                                                else verify.exceptionOrNull()?.let {
                                                    add("verificación: ${FirebaseAccount.friendlyError(it)}")
                                                }
                                                if (reset.isSuccess) add("recuperación")
                                                else reset.exceptionOrNull()?.let {
                                                    add("recuperación: ${FirebaseAccount.friendlyError(it)}")
                                                }
                                            }
                                            error = if (verify.isFailure && reset.isFailure) {
                                                parts.joinToString(" · ")
                                            } else null
                                        }
                                        else -> {
                                            error = listOfNotNull(
                                                verify.exceptionOrNull()?.let { FirebaseAccount.friendlyError(it) },
                                                reset.exceptionOrNull()?.let { FirebaseAccount.friendlyError(it) }
                                            ).joinToString(" · ").ifBlank { "Firebase rechazó el envío" }
                                        }
                                    }
                                }
                                !EmailUtils.isValid(email) -> {
                                    sending = false
                                    error = EmailUtils.friendlyError(email)
                                }
                                isBackend -> {
                                    val result = RecoveryMailer.sendCode(email)
                                    sending = false
                                    if (result.ok) {
                                        vault.setRecoveryEmail(email)
                                        vault.emailVerified = false
                                        codeSent = true
                                        code = ""
                                    } else {
                                        error = result.message ?: "No se pudo enviar el código"
                                    }
                                }
                                else -> {
                                    vault.setRecoveryEmail(email)
                                    val generated = vault.generateEmailCode()
                                    RecoveryMailer.showLocalDelivery(email, generated)
                                    sending = false
                                    codeSent = true
                                    error = null
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        verified -> "Confirmado ✓"
                        sending -> "Enviando…"
                        codeSent -> if (firebaseMode) "Reenviar correo" else "Reenviar"
                        else -> if (firebaseMode) "Enviar correo" else "Enviar código"
                    },
                    color = if (verified) palette.success else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (codeSent && !verified) {
            Spacer(Modifier.height(10.dp))
            if (firebaseMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.success.copy(alpha = 0.12f))
                        .border(1.dp, palette.success.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Text("Correo pedido a Firebase", color = palette.success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Abre $email, revisa spam, pulsa el enlace y luego «Ya abrí el enlace».",
                        color = palette.textSecondary,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (verifying) palette.accent.copy(alpha = 0.5f) else palette.accent)
                        .clickable(enabled = !verifying) {
                            verifying = true
                            error = null
                            scope.launch {
                                val ok = FirebaseAccount.reloadAndIsVerified()
                                verifying = false
                                if (ok) {
                                    verified = true
                                    vault.setRecoveryEmail(email)
                                    vault.emailVerified = true
                                } else {
                                    error = "Firebase aún no marca el correo como verificado. Abre el enlace y reintenta."
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (verifying) "Comprobando…" else "Ya abrí el enlace",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (isBackend) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.success.copy(alpha = 0.12f))
                        .border(1.dp, palette.success.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Text("Código enviado a tu correo", color = palette.success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text("$email · revisa también spam. Caduca en 10 minutos.", color = palette.textSecondary, fontSize = 10.sp)
                }
                EmailCodeConfirm(
                    code = code,
                    onCode = { code = it },
                    verifying = verifying,
                    palette = palette,
                    onConfirm = {
                        verifying = true
                        error = null
                        scope.launch {
                            val result = RecoveryMailer.verifyCode(email, code)
                            verifying = false
                            if (result.ok) {
                                verified = true
                                vault.emailVerified = true
                            } else {
                                error = result.message ?: "Código incorrecto o caducado"
                            }
                        }
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.12f))
                        .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Text("MODO PRUEBA · no se ha enviado correo", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Text("El código se muestra abajo porque no hay Firebase ni servidor.", color = palette.textSecondary, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                RecoveryMailPreview(palette = palette, email = email, code = RecoveryMailer.lastGeneratedCode)
                EmailCodeConfirm(
                    code = code,
                    onCode = { code = it },
                    verifying = verifying,
                    palette = palette,
                    onConfirm = {
                        verifying = true
                        error = null
                        scope.launch {
                            val ok = vault.verifyEmailCode(code)
                            verifying = false
                            if (ok) {
                                verified = true
                                error = null
                            } else {
                                error = "Código incorrecto o caducado"
                            }
                        }
                    }
                )
            }
        }

        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = palette.danger, fontSize = 11.sp)
        }

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.glassFill)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) { Text("Cerrar", color = palette.textPrimary, fontSize = 13.sp) }
    }
}

@Composable
private fun EmailCodeConfirm(
    code: String,
    onCode: (String) -> Unit,
    verifying: Boolean,
    palette: LokkoPalette,
    onConfirm: () -> Unit
) {
    Spacer(Modifier.height(8.dp))
    DialogTextField(
        value = code,
        onChange = { if (it.length <= 6 && it.all(Char::isDigit)) onCode(it) },
        placeholder = "Código de 6 dígitos",
        palette = palette,
        keyboardType = KeyboardType.Number
    )
    Spacer(Modifier.height(8.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (verifying) palette.accent.copy(alpha = 0.5f) else palette.accent)
            .clickable(enabled = code.length == 6 && !verifying) { onConfirm() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (verifying) "Verificando…" else "Confirmar correo",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DialogTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    palette: LokkoPalette,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, color = palette.textSecondary, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(13.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.divider,
            cursorColor = palette.accent,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun GuideDialog(palette: LokkoPalette, onDismiss: () -> Unit) {
    val steps = listOf(
        "1. Superposición" to "Ajustes → Apps → Acceso especial → Superposición de otras apps → Lokko → Permitir.",
        "2. Accesibilidad" to "Ajustes → Accesibilidad → Aplicaciones descargadas → Lokko → Activar. Acepta el aviso de acceso completo.",
        "3. Uso de apps" to "Ajustes → Apps → Acceso especial → Acceso de uso → Lokko → Permitir (refuerza el bloqueo).",
        "4. Notificaciones" to "Ajustes → Apps → Lokko → Notificaciones → Permitir.",
        "5. Batería" to "Ajustes → Batería → Sin restricciones para Lokko (evita que el sistema duerma el servicio).",
        "6. Huella" to "Ajustes → Seguridad → Huella digital: registra al menos una huella.",
        "7. Administrador (opcional)" to "Desde esta pantalla: activa el administrador para impedir desinstalaciones.",
        "8. Icono oculto" to "Si ocultas el icono, abre Lokko marcando *#*#1234#*#* en el teléfono."
    )

    LokkoDialog(onDismiss, palette) {
        Text("Activar Lokko en Android 17", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Android 17 (API 37) exige activar estos accesos manualmente.",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .height(380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            steps.forEach { (title, text) ->
                Column {
                    Text(title, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(text, color = palette.textSecondary, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.accent)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) { Text("Entendido", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Modifier.horizontalScrollCompat(): Modifier =
    this.horizontalScroll(rememberScrollState())


// =====================================================================
//  Banner de promoción (Firebase Remote Config)
// =====================================================================

@Composable
private fun PromoBanner(text: String, palette: LokkoPalette, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accentSoft)
            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎁", fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Text("✕", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// =====================================================================
//  Cuenta Firebase (Auth + Firestore users)
// =====================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(vault: SecurityVault, palette: LokkoPalette) {
    var account by remember { mutableStateOf(FirebaseAccount.currentAccount()) }
    var showDialog by remember { mutableStateOf(false) }
    var nickname by remember { mutableStateOf(vault.nickname) }
    var interests by remember { mutableStateOf(vault.getInterests()) }
    var nickSaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Terreno de primer acceso: email Auth (solo lectura) + nickname + intereses.
    // Campos que aún faltarían en ese flujo: avatar, país, idioma, fecha de nacimiento,
    // bio, aceptación de términos, teléfono de recuperación, flag onboardingCompleted.
    LaunchedEffect(account?.uid) {
        val uid = account?.uid ?: return@LaunchedEffect
        val cloud = FirebaseAccount.fetchProfile(uid) ?: return@LaunchedEffect
        if (cloud.nickname.isNotBlank() && vault.nickname.isBlank()) {
            vault.nickname = cloud.nickname
            nickname = cloud.nickname
        }
        if (cloud.interests.isNotEmpty() && vault.getInterests().isEmpty()) {
            vault.setInterests(cloud.interests)
            interests = cloud.interests
        }
    }

    LaunchedEffect(nickname) {
        delay(650)
        val trimmed = nickname.trim()
        if (trimmed == vault.nickname) return@LaunchedEffect
        vault.nickname = trimmed
        scope.launch { FirebaseAccount.saveProfile(trimmed, interests) }
        nickSaved = true
        delay(1200)
        nickSaved = false
    }

    LiquidGlassCard(palette = palette, cornerRadius = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Cuenta Lokko",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (account == null) {
                MiniAction("Registrar", palette) { showDialog = true }
            } else {
                MiniAction("Salir", palette) {
                    FirebaseAccount.signOut()
                    account = null
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("Correo de inicio de sesión", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        val acc = account
        val loginEmail = when {
            acc == null -> "Sin sesión"
            acc.isAnonymous -> "Invitado · sin correo"
            acc.email.isBlank() -> "Sin correo en la cuenta"
            else -> acc.email
        }
        Text(
            loginEmail,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Solo lectura · viene de Firebase Auth",
            color = palette.textSecondary,
            fontSize = 10.sp
        )

        Spacer(Modifier.height(12.dp))
        Text("Nickname", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        DialogTextField(
            value = nickname,
            onChange = { nickname = it.take(24); nickSaved = false },
            placeholder = "Cómo te llamamos",
            palette = palette
        )
        if (nickSaved) {
            Spacer(Modifier.height(4.dp))
            Text("Guardado", color = palette.success, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(12.dp))
        Text("Intereses", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LokkoInterests.ALL.forEach { tag ->
                val selected = interests.contains(tag)
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) palette.accent else palette.glassFill)
                        .border(
                            1.dp,
                            if (selected) palette.accent else palette.divider,
                            RoundedCornerShape(50)
                        )
                        .clickable {
                            val next = interests.toMutableSet()
                            if (selected) next.remove(tag) else next.add(tag)
                            interests = next
                            vault.setInterests(next)
                            scope.launch { FirebaseAccount.saveProfile(nickname.trim(), next) }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tag,
                        color = if (selected) palette.onAccent else palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.glassFill)
                .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Versión gratuita", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Plan actual de esta cuenta", color = palette.textSecondary, fontSize = 10.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Gratis", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDialog) {
        AccountDialog(
            palette = palette,
            onDismiss = { showDialog = false },
            onAccount = {
                account = it
                showDialog = false
            }
        )
    }
}

private fun formatDate(millis: Long): String =
    java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
        .format(java.util.Date(millis))

@Composable
private fun AccountDialog(
    palette: LokkoPalette,
    onDismiss: () -> Unit,
    onAccount: (AccountInfo) -> Unit
) {
    var isRegister by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var googleLoading by remember { mutableStateOf(false) }
    var resetLoading by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val busy = loading || googleLoading || resetLoading

    fun finishSuccess() {
        loading = false
        googleLoading = false
        val account = FirebaseAccount.currentAccount()
        if (account != null) onAccount(account) else error = "No se pudo leer la cuenta"
    }

    fun handleFailure(t: Throwable) {
        loading = false
        googleLoading = false
        error = FirebaseAccount.friendlyError(t)
    }

    LokkoDialog(onDismiss, palette) {
        Text(
            if (isRegister) "Crear cuenta Lokko" else "Iniciar sesión",
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "Tu UID y la fecha de registro se guardan en Firestore (users).",
            color = palette.textSecondary,
            fontSize = 10.5.sp
        )
        Spacer(Modifier.height(10.dp))

        DialogTextField(
            value = email,
            onChange = { email = it; error = null; info = null },
            placeholder = "tu@correo.com",
            palette = palette,
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(7.dp))
        DialogTextField(
            value = password,
            onChange = { password = it; error = null; info = null },
            placeholder = "Contraseña (mínimo 6 caracteres)",
            palette = palette,
            keyboardType = KeyboardType.Password
        )

        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = palette.danger, fontSize = 10.5.sp)
        }
        if (info != null) {
            Spacer(Modifier.height(6.dp))
            Text(info!!, color = palette.success, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(11.dp))
        GradientActionButton(
            text = if (loading) "Conectando…" else if (isRegister) "Registrarme" else "Entrar",
            enabled = !busy,
            palette = palette
        ) {
            if (!EmailUtils.isValid(email)) {
                error = EmailUtils.friendlyError(email)
            } else if (password.length < 6) {
                error = "La contraseña debe tener al menos 6 caracteres"
            } else {
                loading = true
                error = null
                info = null
                scope.launch {
                    val result = if (isRegister) {
                        FirebaseAccount.registerWithEmail(email, password)
                    } else {
                        FirebaseAccount.signInWithEmail(email, password)
                    }
                    result.onSuccess { finishSuccess() }.onFailure { handleFailure(it) }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        GoogleActionButton(
            palette = palette,
            loading = googleLoading,
            enabled = !busy
        ) {
            googleLoading = true
            error = null
            info = null
            scope.launch {
                GoogleAuth.signIn(context)
                    .onSuccess { finishSuccess() }
                    .onFailure { handleFailure(it) }
            }
        }

        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(palette.glassFill)
                .border(1.dp, palette.divider, RoundedCornerShape(13.dp))
                .clickable(enabled = !busy) {
                    loading = true
                    error = null
                    info = null
                    scope.launch {
                        FirebaseAccount.signInAnonymously()
                            .onSuccess { finishSuccess() }
                            .onFailure { handleFailure(it) }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Continuar como invitado",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isRegister) "Ya tengo cuenta" else "Crear cuenta",
                color = palette.accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { isRegister = !isRegister; error = null; info = null }
                    .padding(vertical = 6.dp)
            )
            if (!isRegister) {
                Text(
                    if (resetLoading) "Enviando…" else "¿Olvidaste tu contraseña?",
                    color = palette.textSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable(enabled = !busy) {
                            if (!EmailUtils.isValid(email)) {
                                error = "Escribe tu correo para enviarte el enlace"
                            } else {
                                resetLoading = true
                                error = null
                                info = null
                                scope.launch {
                                    FirebaseAccount.sendPasswordReset(email)
                                        .onSuccess {
                                            resetLoading = false
                                            info = "Te enviamos un enlace a $email. Revisa tu correo y el spam."
                                        }
                                        .onFailure {
                                            resetLoading = false
                                            handleFailure(it)
                                        }
                                }
                            }
                        }
                        .padding(vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun GradientActionButton(
    text: String,
    enabled: Boolean,
    palette: LokkoPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (enabled) {
                    Brush.verticalGradient(listOf(Color(0xFFFFA679), Color(0xFFFF7A45)))
                } else {
                    Brush.verticalGradient(
                        listOf(
                            palette.accent.copy(alpha = 0.45f),
                            palette.accent.copy(alpha = 0.35f)
                        )
                    )
                }
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GoogleActionButton(
    palette: LokkoPalette,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(palette.glassFillStrong)
            .border(1.dp, palette.divider, RoundedCornerShape(15.dp))
            .clickable(enabled = enabled && !loading) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_google),
            contentDescription = "Google",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            if (loading) "Conectando…" else "Continuar con Google",
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
