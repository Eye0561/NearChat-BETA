package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.preferences.AvatarBordersCatalog
import com.example.ui.i18n.appStr

data class ReportLogItem(
    val reportId: String,
    val reporterUid: String,
    val reportedUserNumber: String,
    val reason: String,
    val timestamp: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlSectionDialog(
    reportLogs: List<ReportLogItem>,
    onGrantBorder: (userNumber: String, borderId: String) -> Unit,
    onGrantBadge: (userNumber: String, badgeId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var targetUserNumber by remember { mutableStateOf("") }
    var selectedBorderId by remember { mutableStateOf(AvatarBordersCatalog.allBorders.first().id) }
    var selectedBadgeId by remember { mutableStateOf(AvatarBordersCatalog.allBadges.first().id) }
    var borderExpanded by remember { mutableStateOf(false) }
    var badgeExpanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Grants, 1 = Reports

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = appStr(R.string.control_section_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = appStr(R.string.action_cancel))
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = appStr(R.string.control_section_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = { activeTab = 0 },
                        modifier = Modifier.weight(1f),
                        enabled = activeTab != 0,
                    ) {
                        Text(appStr(R.string.grant_border_label))
                    }
                    Button(
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f),
                        enabled = activeTab != 1,
                    ) {
                        Text(appStr(R.string.report_logs_title))
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (activeTab == 0) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = targetUserNumber,
                            onValueChange = { targetUserNumber = it.take(6) },
                            label = { Text("Target User # (6 digits)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // Border dropdown
                        ExposedDropdownMenuBox(
                            expanded = borderExpanded,
                            onExpandedChange = { borderExpanded = !borderExpanded },
                        ) {
                            OutlinedTextField(
                                value = selectedBorderId,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(appStr(R.string.grant_border_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = borderExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(
                                expanded = borderExpanded,
                                onDismissRequest = { borderExpanded = false },
                            ) {
                                AvatarBordersCatalog.allBorders.forEach { spec ->
                                    DropdownMenuItem(
                                        text = { Text(appStr(spec.nameRes)) },
                                        onClick = {
                                            selectedBorderId = spec.id
                                            borderExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (targetUserNumber.length == 6) {
                                    onGrantBorder(targetUserNumber, selectedBorderId)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Grant Border")
                        }

                        Spacer(Modifier.height(8.dp))

                        // Badge dropdown
                        ExposedDropdownMenuBox(
                            expanded = badgeExpanded,
                            onExpandedChange = { badgeExpanded = !badgeExpanded },
                        ) {
                            OutlinedTextField(
                                value = selectedBadgeId,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(appStr(R.string.grant_badge_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = badgeExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(
                                expanded = badgeExpanded,
                                onDismissRequest = { badgeExpanded = false },
                            ) {
                                AvatarBordersCatalog.allBadges.forEach { badge ->
                                    DropdownMenuItem(
                                        text = { Text(appStr(badge.nameRes)) },
                                        onClick = {
                                            selectedBadgeId = badge.id
                                            badgeExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (targetUserNumber.length == 6) {
                                    onGrantBadge(targetUserNumber, selectedBadgeId)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Grant Badge")
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 350.dp),
                    ) {
                        if (reportLogs.isEmpty()) {
                            Text(
                                text = "No report logs submitted.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(reportLogs) { log ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = "Reported #: ${log.reportedUserNumber}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                                Text(
                                                    text = log.reportId,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Reason: ${log.reason}",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Reporter: ${log.reporterUid.take(8)}...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
