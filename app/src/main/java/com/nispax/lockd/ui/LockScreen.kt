package com.nispax.lockd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nispax.lockd.ui.background.VelvetHazeBackground

@Composable
fun LockScreen(
    appLabel: String,
    errorMessage: String?,
    biometricAvailable: Boolean,
    isStopProtection: Boolean,
    onSubmitPin: (String) -> Unit,
    onBiometric: () -> Unit,
    onForgotPin: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF08090B)) {
        Box(Modifier.fillMaxSize()) {
            VelvetHazeBackground(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(com.nispax.lockd.R.drawable.lockd_logo),
                    contentDescription = "Lockd logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(88.dp)
                )
                Spacer(Modifier.height(26.dp))
                Text("LOCKD", fontSize = 12.sp, letterSpacing = 4.sp, color = Color(0xFFF2F2F4))
                Spacer(Modifier.height(12.dp))
                Text(
                    if (isStopProtection) "Stop Lockd protection?" else "$appLabel is locked",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF7F7F8)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (isStopProtection) "Enter your Lockd PIN to turn protection off." else "Authenticate to continue",
                    color = Color(0xFFE0E0E5),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(30.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { char -> char in '0'..'9' }.take(12) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Lockd PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (pin.length in 4..12) {
                            onSubmitPin(pin)
                            pin = ""
                        }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0xEE121317),
                        unfocusedContainerColor = Color(0xEE121317),
                        focusedLabelColor = Color(0xFFE6E6EB),
                        unfocusedLabelColor = Color(0xFFBFC0C8),
                        focusedBorderColor = Color(0xFFE1E1E7),
                        unfocusedBorderColor = Color(0xFF85868F),
                        cursorColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                errorMessage?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF9A9A), fontSize = 12.sp)
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { onSubmitPin(pin); pin = "" },
                    enabled = pin.length in 4..12,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isStopProtection) "Stop protection" else "Unlock")
                }
                if (biometricAvailable) {
                    TextButton(onClick = onBiometric, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp)) {
                        Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Use biometrics")
                    }
                }
                TextButton(
                    onClick = onForgotPin,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Forgot PIN?")
                }
            }
        }
    }
}
