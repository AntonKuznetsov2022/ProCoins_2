package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType

/**
 * Одна форма входа для приложения и инвестиций: по центру экрана, поля Email/Логин и пароль,
 * ошибка, кнопка и необязательный футер (ссылка на регистрацию). Разметка взята из входа
 * инвестиций, чтобы оба экрана выглядели одинаково.
 */
@Composable
fun AppLoginForm(
    email: String,
    password: String,
    passwordVisible: Boolean,
    loading: Boolean,
    error: UiText?,
    submitEnabled: Boolean,
    emailLabel: String,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordVisibilityToggle: () -> Unit,
    onSubmit: () -> Unit,
    inner: PaddingValues,
    emailTestTag: String,
    passwordTestTag: String,
    passwordToggleTestTag: String,
    submitTestTag: String,
    errorTestTag: String,
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(inner)
            .padding(bottom = fullScreenCenterOffset(inner))
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        ) {
            AppTextField(
                value = email,
                onValueChange = onEmailChange,
                label = emailLabel,
                enabled = !loading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                testTag = emailTestTag,
            )
            AppPasswordField(
                value = password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.login_password),
                visible = passwordVisible,
                onVisibilityToggle = onPasswordVisibilityToggle,
                enabled = !loading,
                testTag = passwordTestTag,
                toggleTestTag = passwordToggleTestTag,
            )
            error?.let { text ->
                Text(
                    text = text.resolve(context),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(errorTestTag),
                )
            }
            AppButton(
                text = stringResource(R.string.login_submit),
                onClick = onSubmit,
                enabled = submitEnabled,
                loading = loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(submitTestTag),
            )
            footer()
        }
    }
}
