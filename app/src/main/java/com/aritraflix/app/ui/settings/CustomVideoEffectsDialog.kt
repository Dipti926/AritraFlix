package com.aritraflix.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aritraflix.app.domain.model.CustomVideoEffect
import com.aritraflix.app.engine.player.VideoEffectShaderCompiler
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.ensureReadableTextColor
import java.util.UUID

@Composable
fun CustomVideoEffectsDialog(
    effects: List<CustomVideoEffect>,
    onSaveEffect: (CustomVideoEffect) -> Unit,
    onDeleteEffect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalAritraTheme.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val bg = tokens.modalBackground
    val onBg = ensureReadableTextColor(bg)
    val onMuted = onBg.copy(alpha = 0.7f)

    var editingId by remember { mutableStateOf<String?>(null) }
    var isEditing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf(VideoEffectShaderCompiler.DEFAULT_CUSTOM_EFFECT_BODY) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val validation = remember(body) { VideoEffectShaderCompiler.validateCustomShaderSyntax(body) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = bg,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    text = if (isEditing) {
                        if (editingId == null) "New Custom Effect" else "Edit Custom Effect"
                    } else {
                        "Edit Video Effects"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = onBg
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Define vec3 customEffect(vec2 uv) using GLSL ES 3.0.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onMuted
                )

                Spacer(Modifier.height(12.dp))

                if (!isEditing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(VideoEffectShaderCompiler.AI_PROMPT_TEMPLATE))
                                statusMsg = "AI prompt template copied!"
                                isError = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy AI Prompt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                editingId = null
                                name = ""
                                body = VideoEffectShaderCompiler.DEFAULT_CUSTOM_EFFECT_BODY
                                statusMsg = null
                                isEditing = true
                            }
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    if (!statusMsg.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = statusMsg.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isError) cs.error else Color(0xFF4ADE80)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    if (effects.isEmpty()) {
                        Surface(
                            color = onBg.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No custom shaders yet. Tap Add or Copy AI Prompt to generate one.",
                                color = onMuted,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                        ) {
                            items(effects, key = { it.id }) { effect ->
                                Surface(
                                    color = onBg.copy(alpha = 0.06f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    editingId = effect.id
                                                    name = effect.name
                                                    body = effect.glslBody
                                                    statusMsg = null
                                                    isEditing = true
                                                }
                                        ) {
                                            Text(
                                                text = effect.name,
                                                color = onBg,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (effect.usesTime) "Animated (uTime)" else "Static GLSL shader",
                                                color = onMuted,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        IconButton(onClick = {
                                            editingId = effect.id
                                            name = effect.name
                                            body = effect.glslBody
                                            statusMsg = null
                                            isEditing = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, "Edit", tint = onBg, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteEffect(effect.id) }) {
                                            Icon(Icons.Rounded.Delete, "Delete", tint = cs.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Effect Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("GLSL Body") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 220.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    val errText = validation.exceptionOrNull()?.message
                    Text(
                        text = if (errText == null) "✓ Syntax valid" else "✗ $errText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (errText == null) Color(0xFF4ADE80) else cs.error
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(VideoEffectShaderCompiler.AI_PROMPT_TEMPLATE))
                                statusMsg = "AI prompt template copied!"
                                isError = false
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI Prompt")
                        }
                        Row {
                            TextButton(onClick = { isEditing = false }) {
                                Text("Cancel")
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(
                                enabled = name.isNotBlank() && validation.isSuccess,
                                onClick = {
                                    val saved = CustomVideoEffect(
                                        id = editingId ?: UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        glslBody = body.trim(),
                                        usesTime = VideoEffectShaderCompiler.detectsTimeUsage(body)
                                    )
                                    onSaveEffect(saved)
                                    statusMsg = "Saved \"${saved.name}\"."
                                    isError = false
                                    isEditing = false
                                }
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }
            }
        }
    }
}
