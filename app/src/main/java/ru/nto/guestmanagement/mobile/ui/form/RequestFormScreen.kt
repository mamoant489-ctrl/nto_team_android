package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.toApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel

private val PHONE_REGEX = Regex("^\\+7[0-9]{10}$")
private val STRICT_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val STRICT_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

data class ClientValidationResult(
    val fullNameErrorRes: Int? = null,
    val phoneErrorRes: Int? = null,
    val organizationErrorRes: Int? = null,
    val purposeErrorRes: Int? = null,
    val dateErrorRes: Int? = null,
    val validFromErrorRes: Int? = null,
    val validToErrorRes: Int? = null,
    val body: CreateRequestBody? = null,
) {
    val isValid: Boolean
        get() = fullNameErrorRes == null &&
                phoneErrorRes == null &&
                organizationErrorRes == null &&
                purposeErrorRes == null &&
                dateErrorRes == null &&
                validFromErrorRes == null &&
                validToErrorRes == null &&
                body != null
}

class RequestFormViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val api = RequestsApi(container.httpClient)

    var fullName by mutableStateOf("")
        private set
    var phone by mutableStateOf("")
        private set
    var organization by mutableStateOf("")
        private set
    var purpose by mutableStateOf("")
        private set
    var date by mutableStateOf("")
        private set
    var timeFrom by mutableStateOf("")
        private set
    var timeTo by mutableStateOf("")
        private set

    var attemptedSubmit by mutableStateOf(false)
        private set
    var isSubmitting by mutableStateOf(false)
        private set

    var serverFieldErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var commonErrorRes by mutableStateOf<Int?>(null)
        private set

    var createdEvent by mutableStateOf(false)
        private set
    var sessionExpiredEvent by mutableStateOf(false)
        private set

    fun onFullNameChange(value: String) {
        fullName = value
        clearServerFieldError("fullName")
    }

    fun onPhoneChange(value: String) {
        phone = value
        clearServerFieldError("phone")
    }

    fun onOrganizationChange(value: String) {
        organization = value
        clearServerFieldError("organization")
    }

    fun onPurposeChange(value: String) {
        purpose = value
        clearServerFieldError("purpose")
    }

    fun onDateChange(value: String) {
        date = value
        commonErrorRes = null
    }

    fun onTimeFromChange(value: String) {
        timeFrom = value
        clearServerFieldError("validFrom")
    }

    fun onTimeToChange(value: String) {
        timeTo = value
        clearServerFieldError("validTo")
    }

    private fun clearServerFieldError(key: String) {
        if (serverFieldErrors.containsKey(key)) {
            serverFieldErrors = serverFieldErrors - key
        }
        if (commonErrorRes != null) {
            commonErrorRes = null
        }
    }

    private fun validate(): ClientValidationResult {
        val trimmedName = fullName.trim()
        val nameErr = if (trimmedName.length !in 5..150) R.string.form_error_full_name else null

        val trimmedPhone = phone.trim()
        val phoneErr = if (!PHONE_REGEX.matches(trimmedPhone)) R.string.form_error_phone else null

        val trimmedOrg = organization.trim()
        val orgErr = if (trimmedOrg.length > 150) R.string.form_error_organization else null

        val trimmedPurpose = purpose.trim()
        val purposeErr = if (trimmedPurpose.length !in 5..200) R.string.form_error_purpose else null

        val parsedDate = try {
            LocalDate.parse(date.trim(), STRICT_DATE_FORMATTER)
        } catch (_: Exception) {
            null
        }
        val dateErr = if (parsedDate == null) R.string.form_error_date else null

        val parsedFrom = try {
            LocalTime.parse(timeFrom.trim(), STRICT_TIME_FORMATTER)
        } catch (_: Exception) {
            null
        }
        val parsedTo = try {
            LocalTime.parse(timeTo.trim(), STRICT_TIME_FORMATTER)
        } catch (_: Exception) {
            null
        }

        val now = container.timeProvider.now()
        val fromDateTime = if (parsedDate != null && parsedFrom != null) {
            LocalDateTime.of(parsedDate, parsedFrom)
        } else {
            null
        }

        val fromErr = when {
            parsedFrom == null -> R.string.form_error_time_from_format
            fromDateTime != null && fromDateTime.isBefore(now) -> R.string.form_error_time_from_past
            else -> null
        }

        val toDateTime = if (parsedDate != null && parsedTo != null) {
            LocalDateTime.of(parsedDate, parsedTo)
        } else {
            null
        }

        val toErr = when {
            parsedTo == null -> R.string.form_error_time_to_format
            parsedFrom != null && !parsedTo.isAfter(parsedFrom) -> R.string.form_error_time_to_order
            else -> null
        }

        val body = if (
            nameErr == null &&
            phoneErr == null &&
            orgErr == null &&
            purposeErr == null &&
            dateErr == null &&
            fromErr == null &&
            toErr == null &&
            fromDateTime != null &&
            toDateTime != null
        ) {
            CreateRequestBody(
                fullName = trimmedName,
                phone = trimmedPhone,
                organization = trimmedOrg.ifEmpty { null },
                purpose = trimmedPurpose,
                validFrom = fromDateTime.toApi(),
                validTo = toDateTime.toApi(),
            )
        } else {
            null
        }

        return ClientValidationResult(
            fullNameErrorRes = nameErr,
            phoneErrorRes = phoneErr,
            organizationErrorRes = orgErr,
            purposeErrorRes = purposeErr,
            dateErrorRes = dateErr,
            validFromErrorRes = fromErr,
            validToErrorRes = toErr,
            body = body,
        )
    }

    @Composable
    fun resolveFieldError(clientErrorRes: Int?, serverKey: String): String? {
        if (attemptedSubmit && clientErrorRes != null) {
            return stringResource(clientErrorRes)
        }
        return serverFieldErrors[serverKey]
    }

    fun currentValidation(): ClientValidationResult = validate()

    fun submit() {
        if (isSubmitting) return
        attemptedSubmit = true
        commonErrorRes = null
        serverFieldErrors = emptyMap()

        val validation = validate()
        val requestBody = validation.body ?: return

        isSubmitting = true
        viewModelScope.launch {
            val code = container.session.current()
            if (code.isNullOrEmpty()) {
                isSubmitting = false
                sessionExpiredEvent = true
                return@launch
            }

            when (val result = api.create(code, requestBody)) {
                is ApiResult.Success -> {
                    isSubmitting = false
                    createdEvent = true
                }
                is ApiResult.Unauthorized -> {
                    container.session.clear()
                    isSubmitting = false
                    sessionExpiredEvent = true
                }
                is ApiResult.FieldErrors -> {
                    isSubmitting = false
                    serverFieldErrors = result.errors
                }
                is ApiResult.Conflict -> {
                    isSubmitting = false
                    commonErrorRes = R.string.form_error_duplicate
                }
                is ApiResult.Network -> {
                    isSubmitting = false
                    commonErrorRes = R.string.form_error_network
                }
                else -> {
                    isSubmitting = false
                    commonErrorRes = R.string.form_error_other
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestFormScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val viewModel = containerViewModel { RequestFormViewModel(container) }
    LaunchedEffect(viewModel.createdEvent) {
        if (viewModel.createdEvent) {
            onCreated()
        }
    }
    LaunchedEffect(viewModel.sessionExpiredEvent) {
        if (viewModel.sessionExpiredEvent) {
            onSessionExpired()
        }
    }
    val validation = viewModel.currentValidation()
    val fullNameError = viewModel.resolveFieldError(validation.fullNameErrorRes, "fullName")
    val phoneError = viewModel.resolveFieldError(validation.phoneErrorRes, "phone")
    val organizationError = viewModel.resolveFieldError(validation.organizationErrorRes, "organization")
    val purposeError = viewModel.resolveFieldError(validation.purposeErrorRes, "purpose")
    val dateError = if (viewModel.attemptedSubmit && validation.dateErrorRes != null) {
        stringResource(validation.dateErrorRes)
    } else {
        null
    }
    val validFromError = viewModel.resolveFieldError(validation.validFromErrorRes, "validFrom")
    val validToError = viewModel.resolveFieldError(validation.validToErrorRes, "validTo")
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.form_title)) },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.testTag(TestIds.FORM_BACK),
                    ) {
                        Text(stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FormField(
                value = viewModel.fullName,
                onValueChange = viewModel::onFullNameChange,
                label = stringResource(R.string.form_full_name),
                fieldTag = TestIds.FORM_FULL_NAME,
                errorText = fullNameError,
                errorTag = TestIds.FORM_ERROR_FULL_NAME,
                enabled = !viewModel.isSubmitting,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.phone,
                onValueChange = viewModel::onPhoneChange,
                label = stringResource(R.string.form_phone),
                fieldTag = TestIds.FORM_PHONE,
                errorText = phoneError,
                errorTag = TestIds.FORM_ERROR_PHONE,
                enabled = !viewModel.isSubmitting,
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.organization,
                onValueChange = viewModel::onOrganizationChange,
                label = stringResource(R.string.form_organization),
                fieldTag = TestIds.FORM_ORGANIZATION,
                errorText = organizationError,
                errorTag = TestIds.FORM_ERROR_ORGANIZATION,
                enabled = !viewModel.isSubmitting,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.purpose,
                onValueChange = viewModel::onPurposeChange,
                label = stringResource(R.string.form_purpose),
                fieldTag = TestIds.FORM_PURPOSE,
                errorText = purposeError,
                errorTag = TestIds.FORM_ERROR_PURPOSE,
                enabled = !viewModel.isSubmitting,
                singleLine = false,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.date,
                onValueChange = viewModel::onDateChange,
                label = stringResource(R.string.form_date),
                fieldTag = TestIds.FORM_DATE,
                errorText = dateError,
                errorTag = TestIds.FORM_ERROR_DATE,
                enabled = !viewModel.isSubmitting,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.timeFrom,
                onValueChange = viewModel::onTimeFromChange,
                label = stringResource(R.string.form_time_from),
                fieldTag = TestIds.FORM_TIME_FROM,
                errorText = validFromError,
                errorTag = TestIds.FORM_ERROR_VALID_FROM,
                enabled = !viewModel.isSubmitting,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            )
            FormField(
                value = viewModel.timeTo,
                onValueChange = viewModel::onTimeToChange,
                label = stringResource(R.string.form_time_to),
                fieldTag = TestIds.FORM_TIME_TO,
                errorText = validToError,
                errorTag = TestIds.FORM_ERROR_VALID_TO,
                enabled = !viewModel.isSubmitting,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            )
            val commonErr = viewModel.commonErrorRes
            if (commonErr != null) {
                Text(
                    text = stringResource(commonErr),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TestIds.FORM_ERROR_COMMON),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = viewModel::submit,
                enabled = !viewModel.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestIds.FORM_SUBMIT),
            ) {
                Text(stringResource(R.string.form_submit))
            }
            if (viewModel.isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(32.dp)
                        .testTag(TestIds.FORM_LOADING),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    fieldTag: String,
    errorText: String?,
    errorTag: String,
    enabled: Boolean,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = singleLine,
            enabled = enabled,
            isError = errorText != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(fieldTag),
        )
        if (errorText != null) {
            Text(
                text = errorText,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag(errorTag),
            )
        }
    }
}
