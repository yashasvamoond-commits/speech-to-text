package com.vanilegal.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vanilegal.app.R
import com.vanilegal.app.core.LegalLexicon
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    initialTerms: String,
    onBack: () -> Unit,
    onSave: (String) -> Boolean,
    onReset: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(initialTerms) }
    var validationError by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val terms = LegalLexicon.parseCustomTerms(draft)
    val savedMessage = stringResource(R.string.terms_saved)
    val resetMessage = stringResource(R.string.terms_reset)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dictionary_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (onSave(draft)) {
                                validationError = false
                                scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                            } else {
                                validationError = true
                            }
                        },
                    ) {
                        Text(stringResource(R.string.save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.dictionary_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            validationError = false
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 340.dp),
                        label = { Text(stringResource(R.string.dictionary_label)) },
                        placeholder = { Text(stringResource(R.string.dictionary_hint)) },
                        supportingText = {
                            Column {
                                Text(
                                    text = stringResource(
                                        if (validationError) {
                                            R.string.dictionary_validation_error
                                        } else {
                                            R.string.dictionary_helper
                                        },
                                    ),
                                    color = if (validationError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = stringResource(R.string.term_count, terms.size),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        isError = validationError,
                        shape = RoundedCornerShape(20.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                if (onSave(draft)) {
                                    validationError = false
                                    scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                                } else {
                                    validationError = true
                                }
                            },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(stringResource(R.string.save_terms))
                        }
                        TextButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(stringResource(R.string.reset_terms))
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onBack) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.reset_terms)) },
            text = { Text(stringResource(R.string.dictionary_subtitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReset()
                        draft = ""
                        validationError = false
                        showResetDialog = false
                        scope.launch { snackbarHostState.showSnackbar(resetMessage) }
                    },
                ) {
                    Text(stringResource(R.string.reset_terms))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
