package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel

private val CODE_REGEX = Regex("^[A-Za-z0-9]{4}$")

class LoginViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val api = RequestsApi(container.httpClient)

    var checkingSession by mutableStateOf(true)
        private set

    var code by mutableStateOf("")
        private set

    var isLoading by mutableStateOf(false)
        private set

    var errorResId by mutableStateOf<Int?>(null)
        private set

    var loggedInEvent by mutableStateOf(false)
        private set

    val isCodeValid: Boolean
        get() = CODE_REGEX.matches(code)

    init {
        viewModelScope.launch {
            val saved = container.session.current()
            if (!saved.isNullOrEmpty()) {
                loggedInEvent = true
            } else {
                checkingSession = false
            }
        }
    }

    fun onCodeChange(newValue: String) {
        code = newValue
        if (errorResId != null) {
            errorResId = null
        }
    }

    fun submit() {
        if (!isCodeValid || isLoading) return
        isLoading = true
        errorResId = null

        val currentCode = code
        viewModelScope.launch {
            when (api.auth(currentCode)) {
                is ApiResult.Success -> {
                    container.session.save(currentCode)
                    isLoading = false
                    loggedInEvent = true
                }
                is ApiResult.Unauthorized -> {
                    isLoading = false
                    errorResId = R.string.login_error_unknown_code
                }
                is ApiResult.Network -> {
                    isLoading = false
                    errorResId = R.string.login_error_network
                }
                else -> {
                    isLoading = false
                    errorResId = R.string.login_error_other
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    container: AppContainer,
    sessionExpired: Boolean,
    onLoggedIn: () -> Unit,
) {
    val viewModel = containerViewModel { LoginViewModel(container) }

    LaunchedEffect(viewModel.loggedInEvent) {
        if (viewModel.loggedInEvent) {
            onLoggedIn()
        }
    }

    if (viewModel.checkingSession) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.login_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (sessionExpired) {
                Text(
                    text = stringResource(R.string.login_session_expired),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TestIds.AUTH_SESSION_EXPIRED),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = viewModel.code,
                onValueChange = viewModel::onCodeChange,
                label = { Text(stringResource(R.string.login_code_label)) },
                singleLine = true,
                enabled = !viewModel.isLoading,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { viewModel.submit() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestIds.AUTH_CODE),
            )

            val errorRes = viewModel.errorResId
            if (errorRes != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(errorRes),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TestIds.AUTH_ERROR),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = viewModel::submit,
                enabled = viewModel.isCodeValid && !viewModel.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestIds.AUTH_SUBMIT),
            ) {
                Text(stringResource(R.string.login_submit))
            }

            if (viewModel.isLoading) {
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(32.dp)
                        .testTag(TestIds.AUTH_LOADING),
                )
            }
        }
    }
}
