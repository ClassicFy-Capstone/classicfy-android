package com.classicfy.app.ui.screen.my

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.theme.ClassicFyPrimaryButton
import com.classicfy.app.ui.validation.MIN_PASSWORD_LENGTH

internal enum class AccountValidation {
    VALID, EMPTY_NICKNAME, INCOMPLETE_PASSWORD, SHORT_PASSWORD, PASSWORD_MISMATCH
}

internal fun validateAccountChanges(
    nickname: String,
    newPassword: String,
    confirmation: String
): AccountValidation = when {
    nickname.isBlank() -> AccountValidation.EMPTY_NICKNAME
    newPassword.isEmpty() && confirmation.isEmpty() -> AccountValidation.VALID
    newPassword.isEmpty() || confirmation.isEmpty() -> AccountValidation.INCOMPLETE_PASSWORD
    newPassword.length < MIN_PASSWORD_LENGTH -> AccountValidation.SHORT_PASSWORD
    newPassword != confirmation -> AccountValidation.PASSWORD_MISMATCH
    else -> AccountValidation.VALID
}

/**
 * @param passwordChangeEnabled the password fields are the earlier mock UI. The app keeps them
 *   hidden (false) because no real password change exists yet; only screen tests turn them on.
 * @param errorMessage fixed wording for a failed save; the previous nickname stays in place.
 */
@Composable
internal fun AccountManagementScreen(
    savedNickname: String,
    savedId: String,
    onBackClick: () -> Unit,
    onSaveClick: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
    passwordChangeEnabled: Boolean = false,
    isSaving: Boolean = false,
    errorMessage: String? = null
) {
    var nickname by remember(savedNickname) { mutableStateOf(savedNickname) }
    var newPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var attemptedSave by remember { mutableStateOf(false) }
    var showDataCredits by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val validation = validateAccountChanges(nickname, newPassword, confirmation)

    Column(
        modifier = modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(48.dp).testTag("account_back")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.password_change_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.account_management_title),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 22.sp, lineHeight = 28.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.height(32.dp))
            Column(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 24.dp)
            ) {
                AccountField(
                    label = stringResource(R.string.my_nickname_label),
                    value = nickname,
                    onValueChange = { nickname = it; attemptedSave = false },
                    tag = "account_nickname"
                )
                Spacer(Modifier.height(24.dp))
                AccountField(
                    label = stringResource(R.string.my_id_label),
                    value = savedId,
                    onValueChange = {},
                    readOnly = true,
                    tag = "account_id"
                )
                Text(
                    text = stringResource(R.string.account_management_id_read_only),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
                if (passwordChangeEnabled) {
                Spacer(Modifier.height(24.dp))
                AccountField(
                    label = stringResource(R.string.password_change_new_label),
                    value = newPassword,
                    onValueChange = { newPassword = it; attemptedSave = false },
                    password = true,
                    tag = "account_new_password"
                )
                Spacer(Modifier.height(24.dp))
                AccountField(
                    label = stringResource(R.string.password_change_confirm_label),
                    value = confirmation,
                    onValueChange = { confirmation = it; attemptedSave = false },
                    password = true,
                    tag = "account_confirmation"
                )
                }
                if (attemptedSave && validation != AccountValidation.VALID) {
                    val message = when (validation) {
                        AccountValidation.EMPTY_NICKNAME -> R.string.account_management_nickname_required
                        AccountValidation.INCOMPLETE_PASSWORD -> R.string.account_management_password_pair_required
                        AccountValidation.SHORT_PASSWORD -> R.string.password_change_min_length
                        AccountValidation.PASSWORD_MISMATCH -> R.string.password_change_mismatch
                        AccountValidation.VALID -> error("Validation error message is unreachable")
                    }
                    Text(
                        text = if (validation == AccountValidation.SHORT_PASSWORD) {
                            stringResource(message, MIN_PASSWORD_LENGTH)
                        } else stringResource(message),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp)
                    )
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp)
                    )
                }
                Spacer(Modifier.height(32.dp))
                ClassicFyPrimaryButton(
                    onClick = {
                        attemptedSave = true
                        if (validation == AccountValidation.VALID && !isSaving) {
                            onSaveClick(
                                nickname.trim(),
                                newPassword.takeIf { passwordChangeEnabled && it.isNotEmpty() }
                            )
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth().height(56.dp).testTag("account_save"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.my_save),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { showDataCredits = true },
                    modifier = Modifier.testTag("account_data_credits")
                ) {
                    Text(
                        text = "데이터 출처 및 라이선스",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 16.sp, lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showDataCredits) {
        AlertDialog(
            onDismissRequest = { showDataCredits = false },
            title = { Text("데이터 출처 및 라이선스") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("ATEPP 1.2 · ISMIR 2022\n\n" +
                        "ATEPP: A Dataset of Automatically Transcribed Expressive Piano Performance\n\n" +
                        "Huan Zhang, Jingjing Tang, Syed Rifat Mahmud Rafee, Simon Dixon, George Fazekas\n\n" +
                        "CC BY 4.0. 연주자·연주 식별자·앨범명·트랙 길이·영상 연결 메타데이터 일부를 선별하여 사용하며, " +
                        "앱 표시용 작품명은 한국어로 제공합니다.\n\n" +
                        "원 데이터는 정확성 등에 대한 보증 없이 제공됩니다. " +
                        "제공자의 면책 및 책임 제한은 아래 원문에서 확인할 수 있습니다. " +
                        "이 데이터 라이선스는 YouTube 영상 자체의 이용 허락을 의미하지 않습니다.")
                    TextButton(onClick = { uriHandler.openUri("https://github.com/tangjjbetsy/ATEPP") }) {
                        Text("원 데이터 및 출처")
                    }
                    TextButton(onClick = { uriHandler.openUri("https://creativecommons.org/licenses/by/4.0/") }) {
                        Text("CC BY 4.0 라이선스")
                    }
                    TextButton(onClick = { uriHandler.openUri("https://github.com/tangjjbetsy/ATEPP/blob/master/disclaimer.md") }) {
                        Text("원 데이터 면책 고지")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDataCredits = false }) { Text("닫기") } }
        )
    }
}

@Composable
private fun AccountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    readOnly: Boolean = false,
    password: Boolean = false
) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 12.dp)
    )
    Spacer(Modifier.height(4.dp))
    TextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        modifier = Modifier.fillMaxWidth().height(58.dp).testTag(tag),
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (password) PasswordVisualTransformation()
            else VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Text
        ),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = if (readOnly) MaterialTheme.colorScheme.surfaceVariant
                else Color(0xFF464646),
            unfocusedContainerColor = if (readOnly) MaterialTheme.colorScheme.surfaceVariant
                else Color(0xFF464646),
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
}
