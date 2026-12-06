package com.alvnote.app.ui.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alvnote.app.R
import com.alvnote.app.ui.components.AlvnotePrimaryButton
import com.alvnote.app.ui.components.AlvnoteSecondaryButton
import com.alvnote.app.ui.components.AlvnoteTextField
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.app.vault.LocalVaultStore
import com.alvnote.app.vault.VaultController
import kotlinx.coroutines.launch
import javax.crypto.AEADBadTagException

@Composable
fun LockScreen(
    vaultController: VaultController,
    isInitialized: Boolean,
    onUseServerAuth: (() -> Unit)? = null,
    onBiometricUnlock: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val colors = AlvnoteTheme.colors
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    fun submit() {
        if (isBusy) return
        errorMessage = null
        if (!isInitialized) {
            if (password.length < LocalVaultStore.MIN_PASSWORD_LENGTH) {
                errorMessage = "Password minimal ${LocalVaultStore.MIN_PASSWORD_LENGTH} karakter"
                return
            }
            if (password != confirmPassword) {
                errorMessage = "Konfirmasi password tidak cocok"
                return
            }
        } else if (password.isEmpty()) {
            errorMessage = "Masukkan master password"
            return
        }

        val entered = password
        isBusy = true
        scope.launch {
            try {
                if (isInitialized) {
                    vaultController.unlock(entered)
                } else {
                    vaultController.createAndUnlock(entered)
                }
                password = ""
                confirmPassword = ""
            } catch (_: AEADBadTagException) {
                errorMessage = "Master password salah"
            } catch (t: Throwable) {
                errorMessage = t.message ?: "Gagal membuka brankas"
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
                    text = if (isInitialized) "Vault Terkunci" else "Buat Brankas Lokal",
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

                AlvnoteTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Master Password",
                    enabled = !isBusy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isInitialized) ImeAction.Done else ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (isInitialized) submit() },
                    ),
                )

                if (!isInitialized) {
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.md))
                    AlvnoteTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "Konfirmasi Password",
                        enabled = !isBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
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

                Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))
                AlvnotePrimaryButton(
                    text = if (isInitialized) "Buka Vault" else "Buat & Buka Brankas",
                    onClick = { submit() },
                    isBusy = isBusy,
                )

                if (onBiometricUnlock != null && isInitialized) {
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                    AlvnoteSecondaryButton(
                        text = "Buka Cepat dengan Biometrik",
                        onClick = onBiometricUnlock,
                        enabled = !isBusy,
                    )
                }

                if (onUseServerAuth != null) {
                    Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                    TextButton(
                        enabled = !isBusy,
                        onClick = onUseServerAuth,
                    ) {
                        Text("Masuk / Daftar Akun Server")
                    }
                }
            }
        }
    }
}
