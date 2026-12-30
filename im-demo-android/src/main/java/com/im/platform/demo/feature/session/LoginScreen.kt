package com.im.platform.demo.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.im.platform.demo.AppContainer
import com.im.platform.demo.R
import com.im.platform.demo.ui.theme.Ink

@Composable
fun LoginRoute(container: AppContainer) {
    val viewModel: LoginViewModel = viewModel(factory = LoginViewModel.factory(container))
    val form by viewModel.form.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    LoginScreen(
        form = form,
        status = status,
        onFormChange = viewModel::updateForm,
        onSubmit = viewModel::submit,
    )
}

@Composable
fun LoginScreen(
    form: LoginForm,
    status: LoginStatus,
    onFormChange: ((LoginForm) -> LoginForm) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.demo_login_title),
            color = Ink,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.demo_login_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = form.host,
            onValueChange = { value -> onFormChange { it.copy(host = value) } },
            label = { Text(stringResource(R.string.demo_host)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.port,
            onValueChange = { value -> onFormChange { it.copy(port = value) } },
            label = { Text(stringResource(R.string.demo_internal_port)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.internalToken,
            onValueChange = { value -> onFormChange { it.copy(internalToken = value) } },
            label = { Text(stringResource(R.string.demo_internal_token)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.externalUserId,
            onValueChange = { value -> onFormChange { it.copy(externalUserId = value) } },
            label = { Text(stringResource(R.string.demo_external_user)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.nickname,
            onValueChange = { value -> onFormChange { it.copy(nickname = value) } },
            label = { Text(stringResource(R.string.demo_nickname)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (status is LoginStatus.Error) {
            Text(
                text = status.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onSubmit,
            enabled = status !is LoginStatus.Submitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (status is LoginStatus.Submitting) {
                CircularProgressIndicator(
                    modifier = Modifier.height(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(text = stringResource(R.string.demo_enter))
            }
        }
    }
}
