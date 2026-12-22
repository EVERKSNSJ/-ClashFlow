package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TotpProfile
import com.example.parser.DeepLinkParseOutcome
import com.example.parser.HappIncyParser
import com.example.parser.SubscriptionUserAgent
import com.example.security.TotpGenerator
import com.example.security.VaultState
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.VerifiedEmerald
import kotlinx.coroutines.delay

@Composable
fun SecretToolsSection(
    vaultState: VaultState,
    feedback: String?,
    lastHappHint: DeepLinkParseOutcome.EncryptedHapp?,
    lastFetchStatus: String?,
    savedCryptKeyCount: Int,
    isFetching: Boolean,
    totpProfiles: List<TotpProfile>,
    onUnlockVault: (String) -> Unit,
    onLockVault: () -> Unit,
    onProcessLink: (String, String, SubscriptionUserAgent) -> Unit,
    onSaveCryptKeys: (String) -> Unit,
    onClearCryptKeys: () -> Unit,
    onCreateTotp: (String) -> Unit,
    onDeleteTotp: (TotpProfile) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    fun copyText(label: String, text: String, toast: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onMessage(toast)
    }

    fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            onMessage("Не удалось открыть ссылку")
        }
    }

    when {
        vaultState.isPermanentlyLocked -> {
            Surface(
                modifier = modifier.fillMaxWidth().testTag("vault_locked_forever_card"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Секретный раздел заблокирован навсегда",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Превышен лимит из 2 неверных попыток ввода кода Google Authenticator.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        !vaultState.isUnlocked -> {
            var inputCode by remember { mutableStateOf("") }
            var showCode by remember { mutableStateOf(false) }
            val trimmed = inputCode.filter { it.isDigit() }.take(6)
            val validInputLength = trimmed.length == 6
            val labelText = "Код Google Authenticator (${trimmed.length}/6)"

            Surface(
                modifier = modifier.fillMaxWidth().testTag("vault_unlock_card"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (vaultState.failedAttempts > 0) AlertAmber.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (vaultState.failedAttempts > 0) AlertAmber else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Скрытый раздел (Happ / INCY / TOTP)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (vaultState.remainingAttempts == 1) AlertAmber.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "Попыток: ${vaultState.remainingAttempts}/2",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (vaultState.remainingAttempts == 1) AlertAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = inputCode,
                        onValueChange = { raw -> inputCode = raw.filter { it.isDigit() }.take(6) },
                        modifier = Modifier.fillMaxWidth().testTag("vault_code_input"),
                        label = { Text(labelText) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, letterSpacing = 4.sp),
                        trailingIcon = {
                            IconButton(onClick = { showCode = !showCode }) {
                                Icon(
                                    imageVector = if (showCode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Показать или скрыть код"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (!vaultState.isConfigured) {
                        Text(
                            text = "Доступ выдаёт только владелец. Чтобы активировать проверку, добавь VAULT_TOTP_SECRET (Google Authenticator) в Secrets и пересобери APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!feedback.isNullOrBlank()) {
                        Text(
                            text = feedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (vaultState.remainingAttempts == 1) AlertAmber else MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = {
                            onUnlockVault(inputCode)
                            inputCode = ""
                        },
                        enabled = validInputLength,
                        modifier = Modifier.fillMaxWidth().testTag("vault_unlock_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Открыть раздел")
                    }
                }
            }
        }

        else -> {
            // UNLOCKED SECRET TOOLS
            var linkInput by remember { mutableStateOf("") }
            var rsaPemInput by remember { mutableStateOf("") }
            var selectedUa by remember { mutableStateOf(SubscriptionUserAgent.AUTO) }
            var showPemField by remember { mutableStateOf(false) }
            var newTotpLabel by remember { mutableStateOf("") }

            val keyFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.onSuccess { text ->
                        if (!text.isNullOrBlank()) {
                            onSaveCryptKeys(text)
                        } else {
                            onMessage("Файл ключа пустой")
                        }
                    }.onFailure {
                        onMessage("Не удалось прочитать файл ключа")
                    }
                }
            }

            // Live 1-second ticker for Google Authenticator TOTP countdown
            var nowEpochSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
            LaunchedEffect(Unit) {
                while (true) {
                    nowEpochSec = System.currentTimeMillis() / 1000L
                    delay(1000L)
                }
            }

            Surface(
                modifier = modifier.fillMaxWidth().testTag("vault_unlocked_card"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = VerifiedEmerald,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Инструменты доступа",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = onLockVault,
                            modifier = Modifier.testTag("vault_relock_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Закрыть", maxLines = 1, softWrap = false)
                        }
                    }

                    // === 1. HAPP CRYPT 1-5 & INCY EXTRACTOR ===
                    Text(
                        text = "Happ (crypt 1–5) и INCY подписки",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        modifier = Modifier.fillMaxWidth().testTag("happ_incy_input"),
                        placeholder = {
                            Text(
                                "happ://crypt5/... | incy://crypt1/... | https://.../incy/...",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp)
                    )

                    // User-Agent selector chips (Авто / INCY / Happ / Mihomo)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "UA:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SubscriptionUserAgent.entries.forEach { ua ->
                            FilterChip(
                                selected = selectedUa == ua,
                                onClick = { selectedUa = ua },
                                label = { Text(ua.labelRu, maxLines = 1, softWrap = false, fontSize = 11.sp) },
                                modifier = Modifier.testTag("ua_chip_${ua.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showPemField = !showPemField },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (showPemField) "Скрыть ключ" else "Ключ PEM / JSON",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onProcessLink(linkInput, rsaPemInput, selectedUa) },
                            enabled = linkInput.isNotBlank() && !isFetching,
                            modifier = Modifier.testTag("extract_happ_incy_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isFetching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFetching) "Загрузка…" else "Достать", maxLines = 1, softWrap = false)
                        }
                    }

                    if (!lastFetchStatus.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = lastFetchStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showPemField) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = rsaPemInput,
                                onValueChange = { rsaPemInput = it },
                                modifier = Modifier.fillMaxWidth().height(104.dp),
                                label = { Text("PKCS#8 Private Key PEM или crypt5-keys.json") },
                                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { keyFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Файл ключа", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                                if (rsaPemInput.isNotBlank()) {
                                    Button(
                                        onClick = {
                                            onSaveCryptKeys(rsaPemInput)
                                            rsaPemInput = ""
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Сохранить", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                } else if (savedCryptKeyCount > 0) {
                                    TextButton(onClick = onClearCryptKeys) {
                                        Text("Очистить ($savedCryptKeyCount)", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                }
                            }
                            TextButton(onClick = { openExternalUrl(HappIncyParser.HAPP_KEYS_URL) }) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Открыть public/data (crypt5-keys.json)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // Reference helper when crypt1-5 container needs key or Happ decryptor tool
                    if (lastHappHint != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, AlertAmber.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val sizeInfo = if (lastHappHint.rsaBytes > 0) {
                                    "AEAD ${lastHappHint.payloadBytes} Б + RSA ${lastHappHint.rsaBytes} Б"
                                } else {
                                    "${lastHappHint.payloadBytes} Б"
                                }
                                val markerLabel = if (lastHappHint.markerSuffix.isNotEmpty()) " • =${lastHappHint.markerSuffix}" else ""
                                Text(
                                    text = "${lastHappHint.source} ${lastHappHint.version} • $sizeInfo$markerLabel",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AlertAmber
                                )
                                Text(
                                    text = lastHappHint.hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            copyText(
                                                "Encrypted Link",
                                                lastHappHint.originalLink,
                                                "Ссылка скопирована — вставьте её на сайте"
                                            )
                                            openExternalUrl(HappIncyParser.HAPP_DECRYPTOR_WEB)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1.25f)
                                    ) {
                                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Открыть сайт", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { keyFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1.05f)
                                    ) {
                                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Файл ключа", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { openExternalUrl(HappIncyParser.HAPP_DECRYPTOR_WEB) }) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("happ-decryptor web", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { openExternalUrl(HappIncyParser.HAPP_DECRYPTOR_GITHUB) }) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("GitHub LeeeeT", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // === 2. INTERNAL TOTP GENERATOR (GOOGLE AUTHENTICATOR) ===
                    Text(
                        text = "Генератор кодов (Google Authenticator / TOTP)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Создайте ключ для себя или другого пользователя, добавьте в Google Authenticator и сверяйте 6-значные коды.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTotpLabel,
                            onValueChange = { newTotpLabel = it },
                            placeholder = { Text("Метка (например: Друг / ПК)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("totp_label_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = {
                                onCreateTotp(newTotpLabel)
                                newTotpLabel = ""
                            },
                            modifier = Modifier.height(52.dp).testTag("create_totp_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Создать ключ TOTP")
                        }
                    }

                    val secondsLeft = TotpGenerator.secondsRemaining(nowEpochSec)
                    val progress = secondsLeft / 30f

                    totpProfiles.forEach { profile ->
                        val code = remember(profile.base32Secret, nowEpochSec / 30L) {
                            TotpGenerator.generateCode(profile.base32Secret, nowEpochSec)
                        }
                        val formattedCode = "${code.take(3)} ${code.drop(3)}"
                        val otpAuthUri = TotpGenerator.buildOtpAuthUri(profile.label, profile.base32Secret, profile.issuer)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = formattedCode,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 26.sp,
                                            letterSpacing = 2.sp,
                                            color = VerifiedEmerald
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${secondsLeft}с",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (secondsLeft <= 5) AlertAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(onClick = { copyText("TOTP", code, "Код $formattedCode скопирован") }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать код", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteTotp(profile) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Удалить ключ",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                    color = if (secondsLeft <= 5) AlertAmber else VerifiedEmerald,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainer
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { copyText("Base32 Key", profile.base32Secret, "Ключ Base32 скопирован для Google Authenticator") },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Ключ Base32", maxLines = 1, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { openExternalUrl(otpAuthUri) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        )
                                    ) {
                                        Text("В Authenticator", maxLines = 1, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
