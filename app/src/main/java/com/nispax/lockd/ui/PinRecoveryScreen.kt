package com.nispax.lockd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nispax.lockd.ui.background.VelvetHazeBackground

@Composable
fun PinRecoveryScreen(
    warningMessage: String?,
    errorMessage: String?,
    onSaveNewPin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onCancel: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var confirmRemoval by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color(0xFF08090B))) {
        VelvetHazeBackground(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "Recover your Lockd PIN",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF2F2F4)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Choose a new Lockd PIN. Your protected-app list will stay saved.",
                color = Color(0xFFE0E0E5),
                fontSize = 14.sp
            )

            if (warningMessage != null) {
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth()
                        .background(Color(0xE6332A18), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text(warningMessage, color = Color(0xFFFFDCA8), fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(22.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = {
                    pin = it.filter { char -> char in '0'..'9' }.take(12)
                    validationError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("New Lockd PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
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
                )
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = confirmation,
                onValueChange = {
                    confirmation = it.filter { char -> char in '0'..'9' }.take(12)
                    validationError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Confirm new PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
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
                )
            )

            (validationError ?: errorMessage)?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Color(0xFFFF9A9A), fontSize = 13.sp)
            }

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = {
                    when {
                        pin.length !in 4..12 -> validationError = "Choose a PIN between 4 and 12 digits."
                        pin != confirmation -> validationError = "The PINs do not match."
                        else -> onSaveNewPin(pin)
                    }
                },
                enabled = pin.length in 4..12 && confirmation.length in 4..12,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save new PIN")
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { confirmRemoval = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Remove PIN and turn off protection")
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    }

    if (confirmRemoval) {
        AlertDialog(
            onDismissRequest = { confirmRemoval = false },
            title = { Text("Remove Lockd PIN?") },
            text = {
                Text("This removes your Lockd PIN and turns off protection. Your protected-app list stays saved.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoval = false
                    onRemovePin()
                }) {
                    Text("Remove PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoval = false }) {
                    Text("Keep PIN")
                }
            }
        )
    }
}
