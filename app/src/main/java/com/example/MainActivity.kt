package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cloud.GateShieldRepository
import com.example.data.local.LocalCallDatabase
import com.example.data.local.ShieldPreferences
import com.example.ui.GateShieldViewModel
import com.example.ui.UiState
import com.example.ui.screens.AlertsAndAccountTabScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GateContactTabScreen
import com.example.ui.screens.HistoryTabScreen
import com.example.ui.screens.ShieldTabScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.GateShieldTheme
import com.example.util.NotificationHelper
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class GateShieldTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SHIELD("shield", "Perisai", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_tab_shield"),
    GATE_CONTACT("gatecontact", "GateContact", Icons.Filled.Badge, Icons.Outlined.Badge, "nav_tab_gatecontact"),
    HISTORY("history", "Riwayat", Icons.Filled.History, Icons.Outlined.History, "nav_tab_history"),
    ALERTS("alerts", "Notifikasi", Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_tab_alerts")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        NotificationHelper.ensureChannels(this)
        setContent {
            GateShieldTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            GateShieldMainShell(
                currentUserId = uid,
                currentUserEmail = user.email,
                currentUserDisplayName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun GateShieldMainShell(
    currentUserId: String,
    currentUserEmail: String?,
    currentUserDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GateShieldViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = GateShieldRepository(db)
                val localDao = LocalCallDatabase.getInstance(app).screenedCallDao()
                val prefs = ShieldPreferences(app)
                GateShieldViewModel(
                    repository = repository,
                    localDao = localDao,
                    prefs = prefs,
                    currentUserId = currentUserId,
                    currentUserDisplayName = currentUserDisplayName
                )
            }
        }
    )

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val localCalls by viewModel.localCalls.collectAsStateWithLifecycle()
    val cloudCallsState by viewModel.cloudCallsState.collectAsStateWithLifecycle()
    val whitelistState by viewModel.whitelistState.collectAsStateWithLifecycle()
    val tagAlertsState by viewModel.tagAlertsState.collectAsStateWithLifecycle()
    val myNumberSummaryState by viewModel.myNumberSummaryState.collectAsStateWithLifecycle()
    val searchPhoneKey by viewModel.searchPhoneKey.collectAsStateWithLifecycle()
    val searchResultState by viewModel.searchResultState.collectAsStateWithLifecycle()
    val isSyncingContacts by viewModel.isSyncingContacts.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val isGeneratingAiScript by viewModel.isGeneratingAiScript.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(GateShieldTab.SHIELD) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (currentTab != GateShieldTab.SHIELD) {
        BackHandler {
            currentTab = GateShieldTab.SHIELD
        }
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.realtimeNotificationEvents.collect { event ->
            NotificationHelper.showRealtimeTagAlert(
                context = context,
                notificationId = event.id,
                phoneDisplay = event.phoneDisplay,
                tagName = event.tagName,
                category = event.category
            )
        }
    }

    val unreadAlertsCount = remember(tagAlertsState) {
        (tagAlertsState as? UiState.Success)?.data?.count { it.readStatus == "UNREAD" } ?: 0
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        GateShieldTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        unreadAlertsCount = unreadAlertsCount
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        GateShieldTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        unreadAlertsCount = unreadAlertsCount
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 720.dp)) {
                        when (currentTab) {
                            GateShieldTab.SHIELD -> ShieldTabScreen(
                                userProfileState = userProfileState,
                                whitelistState = whitelistState,
                                localCalls = localCalls,
                                isGeneratingAiScript = isGeneratingAiScript,
                                onUpdateSettings = viewModel::updateProtectionSettings,
                                onGenerateAiScript = viewModel::generateAiVoiceScript,
                                onAddWhitelist = viewModel::addWhitelistNumber,
                                onRemoveWhitelist = viewModel::removeWhitelistNumber
                            )

                            GateShieldTab.GATE_CONTACT -> GateContactTabScreen(
                                userProfileState = userProfileState,
                                myNumberSummaryState = myNumberSummaryState,
                                searchPhoneKey = searchPhoneKey,
                                searchResultState = searchResultState,
                                isSyncingContacts = isSyncingContacts,
                                syncProgress = syncProgress,
                                onClaimMyNumber = viewModel::claimPhoneNumber,
                                onSearchPhone = viewModel::lookupPhoneNumber,
                                onAddTag = viewModel::addCommunityTag,
                                onSyncContactsOptIn = viewModel::syncDeviceContactsToGateContact
                            )

                            GateShieldTab.HISTORY -> HistoryTabScreen(
                                localCalls = localCalls,
                                cloudCallsState = cloudCallsState,
                                onLookupInGateContact = { key ->
                                    viewModel.lookupPhoneNumber(key)
                                    currentTab = GateShieldTab.GATE_CONTACT
                                },
                                onAddWhitelist = viewModel::addWhitelistNumber
                            )

                            GateShieldTab.ALERTS -> AlertsAndAccountTabScreen(
                                userEmail = currentUserEmail,
                                userDisplayName = currentUserDisplayName,
                                tagAlertsState = tagAlertsState,
                                onMarkAlertRead = viewModel::markAlertRead,
                                onLookupPhone = { key ->
                                    viewModel.lookupPhoneNumber(key)
                                    currentTab = GateShieldTab.GATE_CONTACT
                                },
                                onSignOutClick = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: GateShieldTab,
    selected: Boolean,
    unreadAlertsCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == GateShieldTab.ALERTS && unreadAlertsCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(unreadAlertsCount.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
