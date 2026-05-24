package com.zerocost.voip.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    virtualNumber: String,
    onVirtualNumberChange: (String) -> Unit,
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    targetPhoneNumber: String,
    onTargetPhoneNumberChange: (String) -> Unit,
    firestore: FirebaseFirestore?
) {
    val context = LocalContext.current
    val clipboardManager: ClipboardManager = LocalClipboardManager.current
    
    var fcmToken by remember { mutableStateOf("Fetching token...") }
    var isRegistering by remember { mutableStateOf(false) }

    // Fetch the FCM token automatically on launch
    LaunchedEffect(Unit) {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                fcmToken = task.result ?: "Token is empty"
            } else {
                fcmToken = "Failed to retrieve token: ${task.exception?.message}"
            }
        }
    }

    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0F172A),
            Color(0xFF1E293B),
            Color(0xFF020617)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundGradient)
            .padding(16.dp)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp, top = 12.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF1E293B).copy(alpha = 0.5f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Gateway Configuration",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Dynamically calibrate your local environment & SMS endpoints.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
        }

        // Configuration Inputs
        Column(
            modifier = Modifier
                .weight(1.0f)
                .fillMaxWidth()
        ) {
            // Server Tunnel URL Input
            Text(
                text = "Local Server URL (Localtunnel/ngrok/Local IP)",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            TextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                placeholder = { Text("https://your-tunnel.localtunnel.me or http://10.0.2.2:3000", color = Color(0xFF64748B)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    unfocusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color(0xFF818CF8)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )

            // Twilio Virtual Number
            Text(
                text = "Twilio Virtual Number (Allocated to your account)",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            TextField(
                value = virtualNumber,
                onValueChange = onVirtualNumberChange,
                placeholder = { Text("e.g. +18885550199", color = Color(0xFF64748B)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    unfocusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color(0xFF818CF8)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )

            // Target Mobile Number
            Text(
                text = "Outbound Destination Number (Your verified mobile)",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            TextField(
                value = targetPhoneNumber,
                onValueChange = onTargetPhoneNumberChange,
                placeholder = { Text("e.g. +1234567890", color = Color(0xFF64748B)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    unfocusedContainerColor = Color(0xFF1E293B).copy(alpha = 0.4f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color(0xFF818CF8)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )

            // FCM Token Display & Register Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF334155).copy(alpha = 0.3f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Device Routing & FCM Token",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your device token must be registered under your virtual number in Firestore so the webhook knows where to deliver incoming SMS.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = fcmToken,
                            color = Color(0xFF818CF8),
                            fontSize = 10.sp,
                            maxLines = 2,
                            modifier = Modifier.weight(1.0f)
                        )
                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(fcmToken))
                                Toast.makeText(context, "Token copied to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("📋", fontSize = 16.sp)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Button(
                        onClick = {
                            if (firestore == null) {
                                Toast.makeText(context, "Firebase not initialized. Can't register.", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (fcmToken.startsWith("Fetching") || fcmToken.startsWith("Failed")) {
                                Toast.makeText(context, "FCM token not ready yet.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (virtualNumber.isBlank()) {
                                Toast.makeText(context, "Virtual Number cannot be empty.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            isRegistering = true
                            val payload = hashMapOf(
                                "virtualNumber" to virtualNumber,
                                "deviceToken" to fcmToken,
                                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )

                            firestore.collection("users").document(virtualNumber)
                                .set(payload)
                                .addOnSuccessListener {
                                    isRegistering = false
                                    Toast.makeText(context, "Device successfully registered in Firestore! Webhook routing active.", Toast.LENGTH_LONG).show()
                                }
                                .addOnFailureListener { e ->
                                    isRegistering = false
                                    Toast.makeText(context, "Registration failed: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isRegistering
                    ) {
                        Text(
                            text = if (isRegistering) "Registering..." else "Register Device in Firestore 🚀",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
