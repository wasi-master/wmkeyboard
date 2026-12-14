package com.wasimaster.wmkeyboard.app

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.sink.ServerCertificate
import java.util.Date

/**
 * A certificate Android would not accept, shown before anything is sent, with
 * the choice to accept that one certificate for this one server (#1834).
 * [trusted] is the pin the place has now: with one, the server used to show
 * another certificate, which is worth saying first.
 */
@Composable
internal fun ServerCertificateDialog(
    certificate: ServerCertificate,
    trusted: String,
    onTrust: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dates = remember(certificate) {
        val format = DateFormat.getMediumDateFormat(context)
        format.format(Date(certificate.notBeforeMs)) to format.format(Date(certificate.notAfterMs))
    }
    val changed = trusted.isNotEmpty() && trusted != certificate.pin
    val expired = remember(certificate) { certificate.outOfDate(System.currentTimeMillis()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (changed) R.string.backup_cert_changed_title else R.string.backup_cert_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (changed) R.string.backup_cert_changed_body else R.string.backup_cert_body))
                CertificateLine(stringResource(R.string.backup_cert_server), certificate.host)
                CertificateLine(stringResource(R.string.backup_cert_issued_to), certificate.subject)
                CertificateLine(stringResource(R.string.backup_cert_issued_by), certificate.issuer)
                CertificateLine(
                    stringResource(R.string.backup_cert_valid),
                    stringResource(
                        if (expired) R.string.backup_cert_dates_out else R.string.backup_cert_dates,
                        dates.first,
                        dates.second,
                    ),
                    error = expired,
                )
                CertificateLine(stringResource(R.string.backup_cert_fingerprint), certificate.fingerprint, code = true)
                if (changed) {
                    CertificateLine(
                        stringResource(R.string.backup_cert_fingerprint_before),
                        ServerCertificate.fingerprintOf(trusted),
                        code = true,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onTrust) { Text(stringResource(R.string.backup_cert_trust)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
    )
}

@Composable
private fun CertificateLine(label: String, value: String, code: Boolean = false, error: Boolean = false) {
    if (value.isBlank()) return
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
    SelectionContainer {
        Text(
            value,
            style = if (code) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
