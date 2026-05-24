package com.zerocost.voip.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zerocost.voip.audio.VoicePreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(
    roomName: String,
    callState: String,
    voicePreset: VoicePreset,
    pitchFactor: Float,
    isMuted: Boolean,
    isAiPartnerMode: Boolean,
    onPresetChanged: (VoicePreset) -> Unit,
    onPitchFactorChanged: (Float) -> Unit,
    onMuteToggle: () -> Unit,
    onAiToggle: () -> Unit,
    onEndCall: () -> Unit,
    onInitiateCall: () -> Unit
) {
    // Elegant Dark/Neon HSL Gradient Brush
    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0F172A), // Slate 900
            Color(0xFF1E293B), // Slate 800
            Color(0xFF020617)  // Slate 950
        )
    )

    // Glowing call orb breathing animation
    val infiniteTransition = rememberInfiniteTransition(label = "breathing")
    val orbScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "breathingScale"
    )

    val orbColor = if (isAiPartnerMode) {
        // Emerald/Mint green glow for AI agent mode
        Brush.radialGradient(
            colors = listOf(Color(0xFF34D399), Color(0xFF059669), Color.Transparent)
        )
    } else {
        // Neon Indigo/Purple glow for Human Peer WebRTC mode
        Brush.radialGradient(
            colors = listOf(Color(0xFF818CF8), Color(0xFF4F46E5), Color.Transparent)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundGradient)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            
            // Header: Status and room details
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 28.dp)
            ) {
                Text(
                    text = if (isAiPartnerMode) "Gemini Live AI Agent" else "P2P WebRTC Connection",
                    color = Color(0xFF94A3B8),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Room: $roomName",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                
                // Status Pill
                Surface(
                    color = when (callState) {
                        "CONNECTED" -> Color(0xFF059669).copy(alpha = 0.2f)
                        "DIALING", "RINGING" -> Color(0xFFD97706).copy(alpha = 0.2f)
                        else -> Color(0xFF64748B).copy(alpha = 0.2f)
                    },
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF475569))
                ) {
                    Text(
                        text = callState,
                        color = when (callState) {
                            "CONNECTED" -> Color(0xFF34D399)
                            "DIALING", "RINGING" -> Color(0xFFFBBF24)
                            else -> Color(0xFF94A3B8)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Interactive Call Orb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(240.dp)
                    .scale(if (callState == "CONNECTED") orbScale else 1.0f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(orbColor, shape = CircleShape)
                )
                
                // Overlay text inside orb
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isAiPartnerMode) "Gemini" else "Calling Peer",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (callState == "CONNECTED") "TAP TO INTERRUPT" else "Awaiting signal",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clickable {
                            if (isAiPartnerMode && callState == "CONNECTED") {
                                onAiToggle() // Signal interruption
                            }
                        }
                    )
                }
            }

            // Glassmorphism FX Controls
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF1E293B).copy(alpha = 0.5f) // Glassmorphism container
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Real-Time Local Voice Changer",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Preset chips layout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        VoicePreset.values().forEach { preset ->
                            val isSelected = voicePreset == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) Color(0xFF6366F1) else Color(0xFF334155).copy(
                                            alpha = 0.4f
                                        )
                                    )
                                    .clickable { onPresetChanged(preset) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = when (preset) {
                                        VoicePreset.NONE -> "Normal"
                                        VoicePreset.DEEP_VOICE -> "Deep"
                                        VoicePreset.CHIPMUNK -> "Chipmunk"
                                        VoicePreset.ROBOT -> "Robot"
                                        VoicePreset.RADIO -> "Radio"
                                    },
                                    color = if (isSelected) Color.White else Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Pitch Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pitch Scale: ${String.format("%.1fx", pitchFactor)}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            modifier = Modifier.width(96.dp)
                        )
                        Slider(
                            value = pitchFactor,
                            onValueChange = onPitchFactorChanged,
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF818CF8),
                                activeTrackColor = Color(0xFF6366F1),
                                inactiveTrackColor = Color(0xFF475569)
                            ),
                            modifier = Modifier.weight(1.0f)
                        )
                    }
                }
            }

            // Bottom call session dashboard buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Mute Mic Toggle
                IconButton(
                    onClick = onMuteToggle,
                    modifier = Modifier
                        .size(54.dp)
                        .background(
                            if (isMuted) Color(0xFFEF4444) else Color(0xFF334155),
                            shape = CircleShape
                        )
                ) {
                    Text(
                        text = if (isMuted) "🔇" else "🎙️",
                        color = Color.White,
                        fontSize = 20.sp
                    )
                }

                // Call Action Button
                Button(
                    onClick = {
                        if (callState == "DISCONNECTED") onInitiateCall() else onEndCall()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (callState == "DISCONNECTED") Color(0xFF10B981) else Color(0xFFEF4444)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .width(130.dp)
                ) {
                    Text(
                        text = if (callState == "DISCONNECTED") "Call Peer" else "End Call",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // AI Toggle mode switch
                IconButton(
                    onClick = onAiToggle,
                    modifier = Modifier
                        .size(54.dp)
                        .background(
                            if (isAiPartnerMode) Color(0xFF10B981) else Color(0xFF334155),
                            shape = CircleShape
                        )
                ) {
                    Text(
                        text = "🤖",
                        color = Color.White,
                        fontSize = 20.sp
                    )
                }
            }
        }
    }
}
