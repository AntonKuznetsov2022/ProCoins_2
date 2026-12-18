package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType

/** Единый экран ошибки: текст + повтор. Не собирать свой `Column` в экране. */
@Composable
fun ErrorState(
    text: UiText,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(dimensionResource(R.dimen.space_2xl))
            .testTag("error_state"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text.resolve(LocalContext.current),
            style = AppType.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
        AppButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
            modifier = Modifier.testTag("action_retry"),
        )
    }
}
