package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDate
import ru.nto.guestmanagement.mobile.data.formatInterval
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

private data class FilterItem(
    val status: RequestStatus?,
    val labelRes: Int,
    val testTag: String,
)

private val FILTERS = listOf(
    FilterItem(null, R.string.filter_all, TestIds.REQUESTS_FILTER_ALL),
    FilterItem(RequestStatus.PENDING, R.string.filter_pending, TestIds.REQUESTS_FILTER_PENDING),
    FilterItem(RequestStatus.APPROVED, R.string.filter_approved, TestIds.REQUESTS_FILTER_APPROVED),
    FilterItem(RequestStatus.REJECTED, R.string.filter_rejected, TestIds.REQUESTS_FILTER_REJECTED),
    FilterItem(RequestStatus.CANCELLED, R.string.filter_cancelled, TestIds.REQUESTS_FILTER_CANCELLED),
)

class RequestListViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val api = RequestsApi(container.httpClient)
    private val refreshGate = RefreshGate()

    var selectedStatus by mutableStateOf<RequestStatus?>(null)
        private set

    var items by mutableStateOf<List<RequestSummary>?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var hasInitialError by mutableStateOf(false)
        private set

    var isOffline by mutableStateOf(false)
        private set

    var sessionExpiredEvent by mutableStateOf(false)
        private set

    var loggedOutEvent by mutableStateOf(false)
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

            when (val result = api.list(code, selectedStatus)) {
                is ApiResult.Success -> {
                    items = result.value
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
                    if (items == null) {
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

    fun selectFilter(status: RequestStatus?) {
        if (selectedStatus == status && items != null && !hasInitialError) {
            return
        }
        selectedStatus = status
        refreshGate.cancel()
        refresh()
    }

    fun logout() {
        refreshGate.cancel()
        viewModelScope.launch {
            container.session.clear()
            loggedOutEvent = true
        }
    }

    override fun onCleared() {
        refreshGate.cancel()
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val viewModel = containerViewModel { RequestListViewModel(container) }

    ResumeEffect {
        viewModel.refresh()
    }

    LaunchedEffect(viewModel.sessionExpiredEvent) {
        if (viewModel.sessionExpiredEvent) {
            onSessionExpired()
        }
    }

    LaunchedEffect(viewModel.loggedOutEvent) {
        if (viewModel.loggedOutEvent) {
            onLogout()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.list_title)) },
                actions = {
                    TextButton(
                        onClick = viewModel::refresh,
                        modifier = Modifier.testTag(TestIds.REQUESTS_REFRESH),
                    ) {
                        Text(stringResource(R.string.action_refresh))
                    }
                    TextButton(
                        onClick = viewModel::logout,
                        modifier = Modifier.testTag(TestIds.REQUESTS_LOGOUT),
                    ) {
                        Text(stringResource(R.string.action_logout))
                    }
                },
            )
        },
        bottomBar = {
            Surface(shadowElevation = 3.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Button(
                        onClick = onAddRequest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(TestIds.REQUESTS_ADD),
                    ) {
                        Text(stringResource(R.string.action_add))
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
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                FILTERS.forEach { filter ->
                    FilterChip(
                        selected = viewModel.selectedStatus == filter.status,
                        onClick = { viewModel.selectFilter(filter.status) },
                        label = {
                            Text(
                                text = stringResource(filter.labelRes),
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.testTag(filter.testTag),
                    )
                }
            }

            if (viewModel.isOffline) {
                Text(
                    text = stringResource(R.string.offline),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag(TestIds.REQUESTS_OFFLINE),
                )
            }

            val currentItems = viewModel.items
            when {
                currentItems == null && viewModel.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                currentItems == null && viewModel.hasInitialError -> {
                    Box( modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.list_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag(TestIds.REQUESTS_ERROR),
                        )
                    }
                }
                currentItems != null && currentItems.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.list_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag(TestIds.REQUESTS_EMPTY),
                        )
                    }
                }
                currentItems != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            items = currentItems,
                            key = { _, item -> item.id },
                        ) { index, item ->
                            RequestCard(
                                item = item,
                                index = index,
                                onClick = { onOpenDetails(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun RequestCard(
    item: RequestSummary,
    index: Int,
    onClick: () -> Unit,
) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TestIds.requestsPos(index))
            .pointerInput(item.id) {
                detectTapGestures(onTap = { onClick() })
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag(TestIds.REQUEST_NAME),
                )
                StatusLabel(
                    status = item.status,
                    tag = TestIds.REQUEST_STATUS,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDate(item.validFrom),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(TestIds.REQUEST_DATE),
                )
                Text(
                    text = formatInterval(item.validFrom, item.validTo),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(TestIds.REQUEST_TIME),
                )
            }
        }
    }
}
