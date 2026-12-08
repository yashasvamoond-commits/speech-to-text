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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vanilegal.app.R
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.ui.MainViewModel.PermissionStatus
import com.vanilegal.app.ui.components.PermissionStepCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    settings: AppSettings,
    permissions: PermissionStatus,
    storageError: Boolean,
    setupReady: Boolean,
    onRefresh: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenDashboard: () -> Unit,
) {
    val apiReady = settings.hasSttKey() &&
        (!settings.legalRefinementEnabled || settings.hasLlmKey()) && !storageError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        LargeTopAppBar(
            title = {
                Column {
                    Text(stringResource(R.string.setup_title))
                    Text(
                        text = stringResource(R.string.app_name_hindi),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.refresh_status),
                    )
                }
            },
            colors = TopAppBarDefaults.largeTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    SetupHero(
                        ready = setupReady,
                        modifier = Modifier
                            .weight(0.85f)
                            .padding(top = 8.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1.15f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SetupSteps(
                            settings = settings,
                            permissions = permissions,
                            storageError = storageError,
                            apiReady = apiReady,
                            onRequestOverlay = onRequestOverlay,
                            onRequestMicrophone = onRequestMicrophone,
                            onRequestAccessibility = onRequestAccessibility,
                            onRequestNotifications = onRequestNotifications,
                            onOpenDashboard = onOpenDashboard,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SetupHero(ready = setupReady)
                    SetupSteps(
                        settings = settings,
                        permissions = permissions,
                        storageError = storageError,
                        apiReady = apiReady,
                        onRequestOverlay = onRequestOverlay,
                        onRequestMicrophone = onRequestMicrophone,
                        onRequestAccessibility = onRequestAccessibility,
                        onRequestNotifications = onRequestNotifications,
                        onOpenDashboard = onOpenDashboard,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHero(ready: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(
            Modifier.background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.88f),
                    ),
                ),
            ),
        ) {
            Column(Modifier.padding(28.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = if (ready) Icons.Default.Check else Icons.Default.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(18.dp).size(34.dp),
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = stringResource(
                        if (ready) R.string.setup_complete_title else R.string.setup_title,
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (ready) R.string.setup_complete_body else R.string.setup_subtitle,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(24.dp))
                Surface(
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    shape = CircleShape,
                ) {
                    Text(
                        text = stringResource(R.string.app_name_hindi),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupSteps(
    settings: AppSettings,
    permissions: PermissionStatus,
    storageError: Boolean,
    apiReady: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenDashboard: () -> Unit,
) {
    PermissionStepCard(
        step = 1,
        title = stringResource(R.string.permission_overlay_title),
        body = stringResource(R.string.permission_overlay_body),
        ready = permissions.overlayGranted,
        actionLabel = stringResource(R.string.permission_overlay_action),
        onAction = onRequestOverlay,
    )
    PermissionStepCard(
        step = 2,
        title = stringResource(R.string.permission_mic_title),
        body = stringResource(R.string.permission_mic_body),
        ready = permissions.microphoneGranted,
        actionLabel = stringResource(R.string.permission_mic_action),
        onAction = onRequestMicrophone,
    )
    PermissionStepCard(
        step = 3,
        title = stringResource(R.string.permission_accessibility_title),
        body = stringResource(R.string.permission_accessibility_body),
        ready = permissions.accessibilityEnabled,
        actionLabel = stringResource(R.string.permission_accessibility_action),
        onAction = onRequestAccessibility,
    )
    PermissionStepCard(
        step = 4,
        title = stringResource(R.string.permission_api_title),
        body = if (storageError) {
            stringResource(R.string.storage_error)
        } else {
            stringResource(R.string.permission_api_body)
        },
        ready = apiReady,
        actionLabel = stringResource(R.string.permission_api_action),
        onAction = onOpenDashboard,
    )
    PermissionStepCard(
        step = 5,
        title = stringResource(R.string.permission_notifications_title),
        body = stringResource(R.string.permission_notifications_body),
        ready = permissions.notificationsGranted,
        actionLabel = stringResource(R.string.permission_notifications_action),
        onAction = onRequestNotifications,
        recommended = true,
    )
    Spacer(Modifier.height(4.dp))
    Button(
        onClick = onOpenDashboard,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Text(stringResource(R.string.open_dashboard))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.ArrowForward, contentDescription = null)
    }
}
