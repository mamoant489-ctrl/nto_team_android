package ru.nto.guestmanagement.mobile.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDateTime
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

class RequestDetailsViewModel(
    private val container: AppContainer,
    private val requestId: Long,
) : ViewModel() {

    private val api = RequestsApi(container.httpClient)
    private val refreshGate = RefreshGate()

    var details by mutableStateOf<RequestDetails?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var hasInitialError by mutableStateOf(false)
        private set

    var isOffline by mutableStateOf(false)
        private set

    var showCancelConfirm by mutableStateOf(false)
        private set

    var isCancelling by mutableStateOf(false)
        private set

    var cancelErrorRes by mutableStateOf<Int?>(null)
        private set

    var sessionExpiredEvent by mutableStateOf(false)
        private set

    fun refresh() {
        refreshGate.launch(viewModelScope) {
            isLoading = true
            val code = container.session.current()
            if (code.isNullOrEmpty()) {
                isLoading = false
                sessionExpiredEvent = true
                return@launch
            }

            when (val result = api.get(code, requestId)) {
                is ApiResult.Success -> {
                    details = result.value
                    hasInitialError = false
                    isOffline = false
                    isLoading = false
                }
                is ApiResult.Unauthorized -> {
                    container.session.clear()
                    isLoading = false
                    sessionExpiredEvent = true
                }
                else -> {
                    isLoading = false
                    if (details == null) {
                        hasInitialError = true
                        isOffline = false
                    } else {
                        hasInitialError = false
                        isOffline = true
                    }
                }
            }
        }
    }

    fun openCancelDialog() {
        if (isCancelling) return
        showCancelConfirm = true
    }

    fun dismissCancelDialog() {
        if (isCancelling) return
        showCancelConfirm = false
    }

    fun confirmCancel() {
        if (isCancelling) return
        showCancelConfirm = false
        isCancelling = true
        cancelErrorRes = null

        viewModelScope.launch {
            val code = container.session.current()
            if (code.isNullOrEmpty()) {
                isCancelling = false
                sessionExpiredEvent = true
                return@launch
            }

            when (val result = api.cancel(code, requestId)) {
                is ApiResult.Success -> {
                    details = result.value
                    cancelErrorRes = null
                    isOffline = false
                    isCancelling = false
                }
                is ApiResult.Unauthorized -> {
                    container.session.clear()
                    isCancelling = false
                    sessionExpiredEvent = true
                }
                is ApiResult.Conflict -> {
                    isCancelling = false
                    cancelErrorRes = R.string.details_cancel_conflict
                    refreshGate.cancel()
                    refresh()
                }
                is ApiResult.Network -> {
                    isCancelling = false
                    cancelErrorRes = R.string.details_cancel_network
                }
                else -> {
                    isCancelling = false
                    cancelErrorRes = R.string.details_cancel_other
                }
            }
        }
    }

    override fun onCleared() {
        refreshGate.cancel()
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestDetailsScreen(
    container: AppContainer,
    requestId: Long,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val viewModel = containerViewModel { RequestDetailsViewModel(container, requestId) }

    ResumeEffect {
        viewModel.refresh()
    }

    BackHandler(enabled = true) {
        onBack()
    }

    LaunchedEffect(viewModel.sessionExpiredEvent) {
        if (viewModel.sessionExpiredEvent) {
            onSessionExpired()
        }
    }

    if (viewModel.showCancelConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissCancelDialog,
            title = { Text(stringResource(R.string.details_cancel_title)) },
            text = { Text(stringResource(R.string.details_cancel_text)) },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmCancel,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM),
                ) {
                    Text(stringResource(R.string.details_cancel))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissCancelDialog,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS),
                ) {
                    Text(stringResource(R.string.action_back))
                }
            },
        )
    }

    val currentDetails = viewModel.details
    val cancelErrRes = viewModel.cancelErrorRes
    val canCancel = currentDetails?.status == RequestStatus.PENDING

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.details_title)) },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.testTag(TestIds.DETAILS_BACK),
                    ) {
                        Text(stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(
                        onClick = viewModel::refresh,
                        modifier = Modifier.testTag(TestIds.DETAILS_REFRESH),
                    ) {
                        Text(stringResource(R.string.action_refresh))
                    }
                },
            )
        },
        bottomBar = {
            if (canCancel || cancelErrRes != null) {
                Surface(shadowElevation = 3.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (cancelErrRes != null) {
                            Text(
                                text = stringResource(cancelErrRes),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(TestIds.DETAILS_CANCEL_ERROR),
                            )
                        }
                        if (canCancel) {
                            Button(
                                onClick = viewModel::openCancelDialog,
                                enabled = !viewModel.isCancelling,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(TestIds.DETAILS_CANCEL),
                            ) {
                                Text(stringResource(R.string.details_cancel))
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (viewModel.isOffline) {
                Text(
                    text = stringResource(R.string.offline),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag(TestIds.DETAILS_OFFLINE),
                )
            }
            when {
                currentDetails == null && viewModel.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                currentDetails == null && viewModel.hasInitialError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.details_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag(TestIds.DETAILS_ERROR),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = viewModel::refresh,
                            modifier = Modifier.testTag(TestIds.DETAILS_RETRY),
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
                currentDetails != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DetailRow(
                            label = stringResource(R.string.details_label_id),
                            value = currentDetails.id.toString(),
                            valueTag = TestIds.DETAILS_ID,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.details_label_status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StatusLabel(
                                status = currentDetails.status,
                                tag = TestIds.DETAILS_STATUS,
                            )
                        }
                        DetailRow(
                            label = stringResource(R.string.details_label_name),
                            value = currentDetails.fullName,
                            valueTag = TestIds.DETAILS_NAME,
                        )
                        DetailRow(
                            label = stringResource(R.string.details_label_phone),
                            value = currentDetails.phone,
                            valueTag = TestIds.DETAILS_PHONE,
                        )
                        val org = currentDetails.organization
                        if (!org.isNullOrBlank()) {
                            DetailRow(
                                label = stringResource(R.string.details_label_organization),
                                value = org,
                                valueTag = TestIds.DETAILS_ORGANIZATION,
                            )
                        }
                        DetailRow(
                            label = stringResource(R.string.details_label_purpose),
                            value = currentDetails.purpose,
                            valueTag = TestIds.DETAILS_PURPOSE,
                        )
                        DetailRow(
                            label = stringResource(R.string.details_label_from),
                            value = formatDateTime(currentDetails.validFrom),
                            valueTag = TestIds.DETAILS_VALID_FROM,
                        )
                        DetailRow(
                            label = stringResource(R.string.details_label_to),
                            value = formatDateTime(currentDetails.validTo),
                            valueTag = TestIds.DETAILS_VALID_TO,
                        )
                        DetailRow(
                            label = stringResource(R.string.details_label_created),
                            value = formatDateTime(currentDetails.createdAt),
                            valueTag = TestIds.DETAILS_CREATED_AT,
                        )
                        DetailRow(
                            label = stringResource(R.string.details_label_updated),
                            value = formatDateTime(currentDetails.updatedAt),
                            valueTag = TestIds.DETAILS_UPDATED_AT,
                        )
                        val comment = currentDetails.comment
                        if (currentDetails.status == RequestStatus.REJECTED && !comment.isNullOrBlank()) {
                            DetailRow(
                                label = stringResource(R.string.details_label_comment),
                                value = comment,
                                valueTag = TestIds.DETAILS_COMMENT,
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueTag: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.testTag(valueTag),
        )
    }
}
