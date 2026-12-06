package com.alvnote.app.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alvnote.app.R
import com.alvnote.app.auth.AuthController
import com.alvnote.app.ui.components.AlvnotePrimaryButton
import com.alvnote.app.ui.components.AlvnoteSecondaryButton
import com.alvnote.app.ui.components.AlvnoteTextField
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import kotlinx.coroutines.launch

private enum class AuthTab { LOGIN, REGISTER }

@Composable
fun AuthScreen(
    authController: AuthController,
    serverUrl: String,
    onUseOfflineVault: () -> Unit,
    onBiometricUnlock: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val savedSession by authController.session.collectAsState()
    val pendingEmail by authController.pendingEmail.collectAsState()
    val colors = AlvnoteTheme.colors

    var activeTab by remember { mutableStateOf(AuthTab.LOGIN) }
    var email by remember(savedSession?.email) { mutableStateOf(savedSession?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submitCredentials() {
        if (isBusy) return
        errorMessage = null
        statusMessage = null

        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            errorMessage = "Masukkan alamat email"
            return
        }
        if (activeTab == AuthTab.REGISTER) {
            if (password.length < 8) {
                errorMessage = "Master password minimal 8 karakter"
                return
            }
            if (password != confirmPassword) {
                errorMessage = "Konfirmasi master password tidak cocok"
                return
            }
        } else if (password.isEmpty()) {
            errorMessage = "Masukkan master password"
            return
        }

        val enteredPassword = password
        isBusy = true
        scope.launch {
            try {
                if (activeTab == AuthTab.LOGIN) {
                    authController.login(trimmedEmail, enteredPassword)
                    password = ""
                } else {
                    val pending = authController.register(trimmedEmail, enteredPassword)
                    password = ""
                    confirmPassword = ""
                    statusMessage = "Kode OTP dikirim ke ${pending.email}"
                }
            } catch (t: Throwable) {
                errorMessage = t.message ?: "Autentikasi gagal"
            } finally {
                isBusy = false
            }
        }
    }

    fun submitOtp() {
        if (isBusy) return
        errorMessage = null
        statusMessage = null
        if (otp.trim().length != 6) {
            errorMessage = "Masukkan 6 digit kode OTP"
            return
        }

        isBusy = true
        scope.launch {
            try {
                authController.verifyRegisterOtp(otp.trim())
                otp = ""
            } catch (t: Throwable) {
                errorMessage = t.message ?: "Verifikasi OTP gagal"
            } finally {
                isBusy = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgSidebar)
            .verticalScroll(rememberScrollState())
            .padding(AlvnoteSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = colors.bgApp),
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(AlvnoteSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header ala web: logo horizontal v2, kotak gembok, "Vault Terkunci", badge perisai E2EE
                Image(
                    painter = painterResource(R.drawable.alvnote_logo_horizontal),
                    contentDescription = "alvnote. Your notes. Only yours.",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(64.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )

                Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))

                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = MaterialTheme.shapes.large,
                    color = colors.bgSurface,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AlvnoteSpacing.md))

                Text(
                    text = when {
                        pendingEmail != null -> "Verifikasi Email"
                        savedSession != null -> "Vault Terkunci"
                        activeTab == AuthTab.REGISTER -> "Buat Akun Baru"
                        else -> "Masuk ke Vault"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )

                Spacer(modifier = Modifier.height(AlvnoteSpacing.xs))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shield_check),
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "End-to-End Encrypted",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(AlvnoteSpacing.xl))

                if (pendingEmail != null) {
                    Text(
                        text = "Verifikasi Email",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                    Text(
                        text = "Masukkan 6 digit kode OTP yang dikirim ke $pendingEmail",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))

                    AlvnoteTextField(
                        value = otp,
                        onValueChange = { otp = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = "Kode OTP (6 digit)",
                        enabled = !isBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitOtp() }),
                    )
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))

                    AlvnotePrimaryButton(
                        text = "Verifikasi & Masuk",
                        onClick = ::submitOtp,
                        isBusy = isBusy,
                    )
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    try {
                                        authController.resendRegisterOtp()
                                        statusMessage = "Kode OTP baru telah dikirim"
                                    } catch (t: Throwable) {
                                        errorMessage = t.message ?: "Gagal mengirim ulang OTP"
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                        ) {
                            Text("Kirim Ulang OTP")
                        }
                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                authController.cancelPendingRegistration()
                                otp = ""
                                errorMessage = null
                                statusMessage = null
                            },
                        ) {
                            Text("Batal")
                        }
                    }
                } else {
                    // Segmented tab Masuk / Daftar ala AuthView.vue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(colors.bgSurface)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AuthSegmentItem(
                            label = "Masuk",
                            selected = activeTab == AuthTab.LOGIN,
                            onClick = {
                                activeTab = AuthTab.LOGIN
                                errorMessage = null
                                statusMessage = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AuthSegmentItem(
                            label = "Daftar",
                            selected = activeTab == AuthTab.REGISTER,
                            onClick = {
                                activeTab = AuthTab.REGISTER
                                errorMessage = null
                                statusMessage = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))

                    AlvnoteTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = "Email",
                        enabled = !isBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.md))

                    AlvnoteTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Master Password",
                        enabled = !isBusy,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    painter = painterResource(
                                        id = if (showPassword) R.drawable.ic_eye_off else R.drawable.ic_eye,
                                    ),
                                    contentDescription = if (showPassword) "Tutup" else "Lihat",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (activeTab == AuthTab.REGISTER) ImeAction.Next else ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (activeTab == AuthTab.LOGIN) submitCredentials() },
                        ),
                    )

                    if (activeTab == AuthTab.REGISTER) {
                        Spacer(modifier = Modifier.height(AlvnoteSpacing.md))
                        AlvnoteTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = "Konfirmasi Master Password",
                            enabled = !isBusy,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitCredentials() }),
                        )
                    }

                    Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))

                    AlvnotePrimaryButton(
                        text = if (activeTab == AuthTab.LOGIN) "Masuk & Buka Brankas" else "Daftar Akun",
                        onClick = ::submitCredentials,
                        isBusy = isBusy,
                    )

                    if (onBiometricUnlock != null) {
                        Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                        AlvnoteSecondaryButton(
                            text = "Buka Cepat dengan Biometrik",
                            onClick = onBiometricUnlock,
                            enabled = !isBusy,
                        )
                    }

                    if (savedSession != null) {
                        Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                authController.logout()
                                email = ""
                                password = ""
                                errorMessage = null
                                statusMessage = "Sesi akun dihapus"
                            },
                        ) {
                            Text("Ganti Akun (${savedSession?.email})")
                        }
                    }

                    Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                    AlvnoteSecondaryButton(
                        text = "Gunakan Brankas Lokal (Offline)",
                        onClick = onUseOfflineVault,
                        enabled = !isBusy,
                    )
                }

                if (statusMessage != null) {
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.md))
                    Text(
                        text = statusMessage!!,
                        color = colors.primary,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.md))
                    Text(
                        text = errorMessage!!,
                        color = colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthSegmentItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AlvnoteTheme.colors
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.bgApp else colors.bgSurface)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.textPrimary else colors.textSecondary,
        )
    }
}
