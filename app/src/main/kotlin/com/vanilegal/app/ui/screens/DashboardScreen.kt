package com.vanilegal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanilegal.app.R
import com.vanilegal.app.core.LegalLexicon
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.data.model.LlmProvider
import com.vanilegal.app.data.model.SttProvider
import com.vanilegal.app.ui.AssistantStartResult
import com.vanilegal.app.ui.MainViewModel
import com.vanilegal.app.ui.MainViewModel.PermissionStatus
import com.vanilegal.app.ui.components.ApiKeyEditor
import com.vanilegal.app.ui.components.ProviderSelector
import com.vanilegal.app.ui.components.SettingsCard
import com.vanilegal.app.ui.components.description
import com.vanilegal.app.ui.components.displayLabel
import com.vanilegal.app.ui.components.shortLabel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    permissions: PermissionStatus,
    onEditDictionary: () -> Unit,
    onOpenSetup: () -> Unit,
    onMessage: (Int) -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val running by viewModel.assistantRunning.collectAsStateWithLifecycle()
    val storageError by viewModel.storageError.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(R.string.dashboard_title))
                    Text(
                        text = stringResource(R.string.app_name_hindi),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                IconButton(onClick = onEditDictionary) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_terms),
                    )
                }
                IconButton(onClick = onOpenSetup) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = stringResource(R.string.nav_setup),
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            AssistantHero(
                running = running,
                permissionsReady = permissions.requiredReady,
                onStart = {
                    val result = viewModel.startAssistant()
                    if (result != AssistantStartResult.STARTED || running) {
                        onMessage(viewModel.messageFor(result))
                    }
                },
                onStop = viewModel::stopAssistant,
            )

            if (!permissions.requiredReady) {
                PermissionWarning(onOpenSetup = onOpenSetup)
            }

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 960.dp
                if (wide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DictationSettingsCard(
                            settings = settings,
                            viewModel = viewModel,
                            modifier = Modifier.weight(1.15f),
                        )
                        Column(
                            modifier = Modifier.weight(0.85f),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            ApiKeysCard(
                                settings = settings,
                                storageError = storageError,
                                viewModel = viewModel,
                            )
                            DictionaryCard(
                                settings = settings,
                                onEdit = onEditDictionary,
                            )
                            PrivacyCard()
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        DictationSettingsCard(settings = settings, viewModel = viewModel)
                        ApiKeysCard(settings = settings, storageError = storageError, viewModel = viewModel)
                        DictionaryCard(settings = settings, onEdit = onEditDictionary)
                        PrivacyCard()
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantHero(
    running: Boolean,
    permissionsReady: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val heroIcon: @Composable () -> Unit = {
        Surface(
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
            shape = CircleShape,
        ) {
            Icon(
                Icons.Default.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(18.dp).size(32.dp),
            )
        }
    }
    val heroDetails: @Composable (Modifier) -> Unit = { detailsModifier ->
        Column(detailsModifier) {
            Text(
                text = stringResource(R.string.assistant_status_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.assistant_status_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                shape = CircleShape,
            ) {
                Text(
                    text = stringResource(
                        when {
                            running -> R.string.assistant_running
                            permissionsReady -> R.string.assistant_stopped
                            else -> R.string.not_ready
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
    val heroAction: @Composable () -> Unit = {
        Button(
            onClick = if (running) onStop else onStart,
            shape = RoundedCornerShape(18.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.onPrimary,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(
                if (running) Icons.Default.Close else Icons.Default.PlayArrow,
                contentDescription = null,
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (running) R.string.stop_assistant else R.string.start_assistant))
        }
    }

    Card(
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Box(
            Modifier.background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f),
                    ),
                ),
            ),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(24.dp)) {
                if (maxWidth >= 620.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        heroIcon()
                        heroDetails(Modifier.weight(1f))
                        heroAction()
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            heroIcon()
                            heroDetails(Modifier.weight(1f))
                        }
                        heroAction()
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionWarning(onOpenSetup: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.setup_incomplete_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSetup) {
                Text(stringResource(R.string.nav_setup))
            }
        }
    }
}

@Composable
private fun DictationSettingsCard(
    settings: AppSettings,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    var sensitivityDraft by remember(settings.sensitivity) {
        mutableStateOf(settings.sensitivity.toFloat())
    }
    SettingsCard(
        title = stringResource(R.string.dictation_settings),
        subtitle = stringResource(R.string.dictation_settings_body),
        icon = Icons.Default.Settings,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(R.string.dictation_mode),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DictationMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.mode == mode,
                        onClick = { viewModel.updateMode(mode) },
                        label = { Text(mode.shortLabel()) },
                    )
                }
            }
            Text(
                text = settings.mode.description(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ProviderSelector(
                selected = settings.sttProvider,
                options = SttProvider.entries,
                label = { it.displayLabel() },
                onSelected = viewModel::updateSttProvider,
            )
            ProviderSelector(
                selected = settings.llmProvider,
                options = LlmProvider.entries,
                label = { it.displayLabel() },
                onSelected = viewModel::updateLlmProvider,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.microphone_sensitivity),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.microphone_sensitivity_value,
                        settings.sensitivity,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Slider(
                value = sensitivityDraft,
                onValueChange = { sensitivityDraft = it },
                onValueChangeFinished = {
                    viewModel.updateSensitivity(sensitivityDraft.roundToInt())
                },
                valueRange = 0f..100f,
            )

            SwitchRow(
                title = stringResource(R.string.auto_stop),
                body = stringResource(R.string.auto_stop_body),
                checked = settings.autoStopEnabled,
                onCheckedChange = viewModel::updateAutoStop,
            )
            SwitchRow(
                title = stringResource(R.string.auto_paste),
                body = stringResource(R.string.auto_paste_body),
                checked = settings.autoPasteFallback,
                onCheckedChange = viewModel::updateAutoPaste,
            )
            SwitchRow(
                title = stringResource(R.string.legal_refinement),
                body = stringResource(R.string.legal_refinement_body),
                checked = settings.legalRefinementEnabled,
                onCheckedChange = viewModel::updateLegalRefinement,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ApiKeysCard(
    settings: AppSettings,
    storageError: Boolean,
    viewModel: MainViewModel,
) {
    SettingsCard(
        title = stringResource(R.string.api_keys),
        subtitle = stringResource(
            if (storageError) R.string.storage_error else R.string.api_keys_body,
        ),
    ) {
        if (storageError) {
            Text(
                text = stringResource(R.string.storage_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                ApiKeyEditor(
                    label = stringResource(R.string.api_key_groq),
                    saved = settings.groqApiKey.isNotBlank(),
                    onSave = { viewModel.saveApiKey(MainViewModel.ApiKeyField.GROQ, it) },
                    onClear = { viewModel.saveApiKey(MainViewModel.ApiKeyField.GROQ, "") },
                )
                ApiKeyEditor(
                    label = stringResource(R.string.api_key_openai),
                    saved = settings.openAiApiKey.isNotBlank(),
                    onSave = { viewModel.saveApiKey(MainViewModel.ApiKeyField.OPENAI, it) },
                    onClear = { viewModel.saveApiKey(MainViewModel.ApiKeyField.OPENAI, "") },
                )
                ApiKeyEditor(
                    label = stringResource(R.string.api_key_sarvam),
                    saved = settings.sarvamApiKey.isNotBlank(),
                    onSave = { viewModel.saveApiKey(MainViewModel.ApiKeyField.SARVAM, it) },
                    onClear = { viewModel.saveApiKey(MainViewModel.ApiKeyField.SARVAM, "") },
                )
                ApiKeyEditor(
                    label = stringResource(R.string.api_key_gemini),
                    saved = settings.geminiApiKey.isNotBlank(),
                    onSave = { viewModel.saveApiKey(MainViewModel.ApiKeyField.GEMINI, it) },
                    onClear = { viewModel.saveApiKey(MainViewModel.ApiKeyField.GEMINI, "") },
                )
            }
        }
    }
}

@Composable
private fun DictionaryCard(settings: AppSettings, onEdit: () -> Unit) {
    val terms = LegalLexicon.parseCustomTerms(settings.customTerms)
    SettingsCard(
        title = stringResource(R.string.custom_dictionary),
        subtitle = stringResource(R.string.custom_dictionary_body),
        icon = Icons.Default.Edit,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.term_count, terms.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (terms.isEmpty()) {
                Text(
                    text = stringResource(R.string.dictionary_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = terms.take(6).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(onClick = onEdit, shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.edit_terms))
            }
        }
    }
}

@Composable
private fun PrivacyCard() {
    SettingsCard(
        title = stringResource(R.string.privacy_title),
        icon = Icons.Default.Info,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.privacy_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.legal_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.provider_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
