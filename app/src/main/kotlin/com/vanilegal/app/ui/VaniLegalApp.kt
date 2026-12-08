package com.vanilegal.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vanilegal.app.R
import com.vanilegal.app.ui.MainViewModel.PermissionStatus
import com.vanilegal.app.ui.screens.DashboardScreen
import com.vanilegal.app.ui.screens.DictionaryScreen
import com.vanilegal.app.ui.screens.SetupScreen
import kotlinx.coroutines.launch

private data class NavigationItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

@Composable
fun VaniLegalApp(
    viewModel: MainViewModel,
    onRequestOverlay: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storageError by viewModel.storageError.collectAsStateWithLifecycle()
    var permissions by remember { mutableStateOf(viewModel.currentPermissions()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val setupReady = permissions.requiredReady && !storageError && settings.hasSttKey() &&
        (!settings.legalRefinementEnabled || settings.hasLlmKey())
    val startDestination = remember { if (setupReady) "dashboard" else "setup" }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: startDestination

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                permissions = viewModel.currentPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val items = listOf(
        NavigationItem("setup", R.string.nav_setup, Icons.Default.Check),
        NavigationItem("dashboard", R.string.nav_dashboard, Icons.Default.Settings),
        NavigationItem("dictionary", R.string.nav_dictionary, Icons.Default.Edit),
    )

    fun navigate(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            restoreState = true
        }
    }

    val showMessage: (Int) -> Unit = { messageRes ->
        val message = context.getString(messageRes)
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    ) {
                        items.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = { navigate(item.route) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(stringResource(item.labelRes)) },
                            )
                        }
                    }
                    AppNavHost(
                        navController = navController,
                        startDestination = startDestination,
                        settings = settings,
                        permissions = permissions,
                        storageError = storageError,
                        setupReady = setupReady,
                        viewModel = viewModel,
                        onNavigate = ::navigate,
                        onRefreshPermissions = {
                            viewModel.refreshPermissions()
                            permissions = viewModel.currentPermissions()
                        },
                        onRequestOverlay = onRequestOverlay,
                        onRequestMicrophone = onRequestMicrophone,
                        onRequestAccessibility = onRequestAccessibility,
                        onRequestNotifications = onRequestNotifications,
                        onMessage = showMessage,
                        modifier = Modifier.weight(1f),
                    )
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                )
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        items.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = { navigate(item.route) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(stringResource(item.labelRes)) },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                AppNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    settings = settings,
                    permissions = permissions,
                    storageError = storageError,
                    setupReady = setupReady,
                    viewModel = viewModel,
                    onNavigate = ::navigate,
                    onRefreshPermissions = {
                        viewModel.refreshPermissions()
                        permissions = viewModel.currentPermissions()
                    },
                    onRequestOverlay = onRequestOverlay,
                    onRequestMicrophone = onRequestMicrophone,
                    onRequestAccessibility = onRequestAccessibility,
                    onRequestNotifications = onRequestNotifications,
                    onMessage = showMessage,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun AppNavHost(
    navController: androidx.navigation.NavHostController,
    startDestination: String,
    settings: com.vanilegal.app.data.model.AppSettings,
    permissions: PermissionStatus,
    storageError: Boolean,
    setupReady: Boolean,
    viewModel: MainViewModel,
    onNavigate: (String) -> Unit,
    onRefreshPermissions: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotifications: () -> Unit,
    onMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        composable("setup") {
            SetupScreen(
                settings = settings,
                permissions = permissions,
                storageError = storageError,
                setupReady = setupReady,
                onRefresh = onRefreshPermissions,
                onRequestOverlay = onRequestOverlay,
                onRequestMicrophone = onRequestMicrophone,
                onRequestAccessibility = onRequestAccessibility,
                onRequestNotifications = onRequestNotifications,
                onOpenDashboard = { onNavigate("dashboard") },
            )
        }
        composable("dashboard") {
            DashboardScreen(
                viewModel = viewModel,
                permissions = permissions,
                onEditDictionary = { onNavigate("dictionary") },
                onOpenSetup = { onNavigate("setup") },
                onMessage = onMessage,
            )
        }
        composable("dictionary") {
            DictionaryScreen(
                initialTerms = settings.customTerms,
                onBack = { navController.popBackStack() },
                onSave = viewModel::saveDictionary,
                onReset = viewModel::resetDictionary,
            )
        }
    }
}
