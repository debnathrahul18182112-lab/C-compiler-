package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.CCodeTemplate
import com.example.data.CodeTemplates
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedChrome
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.RunEmerald
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun NavigationDrawerContent(
    currentFileName: String,
    hasGeminiApiKey: Boolean,
    isCheckingUpdates: Boolean,
    availableUpdateVersion: String?,
    onSelectTemplate: (CCodeTemplate) -> Unit,
    onSaveExportFile: () -> Unit,
    onOpenFile: () -> Unit,
    onCopyCode: () -> Unit,
    onClearEditor: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenAboutDeveloper: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = ObsidianBase,
        drawerContentColor = TextPrimary,
        modifier = Modifier
            .width(310.dp)
            .testTag("navigation_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .navigationBarsPadding()
        ) {
            // Drawer Banner Header with App Branding & Prominent Developer Credit
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_drawer_banner),
                    contentDescription = stringResource(R.string.cd_drawer_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBase.copy(alpha = 0.45f),
                                    ObsidianBase.copy(alpha = 0.94f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_cstudio_launcher_icon),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ElectricCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("drawer_developer_credit")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.developed_by_credit),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCyan
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

            // Scrollable Drawer Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                DrawerSectionLabel(text = stringResource(R.string.drawer_section_templates))

                CodeTemplates.all.forEach { template ->
                    val isSelected = currentFileName == template.fileName
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text(
                                    text = template.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) ElectricCyan else TextPrimary
                                )
                                Text(
                                    text = template.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = if (isSelected) ElectricCyan else TextSecondary
                            )
                        },
                        selected = isSelected,
                        onClick = { onSelectTemplate(template) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.12f),
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag("drawer_template_${template.id}")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = HairlineBorder
                )
                Spacer(modifier = Modifier.height(10.dp))

                DrawerSectionLabel(text = stringResource(R.string.drawer_section_actions))

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_save_export)) },
                    icon = { Icon(Icons.Rounded.SaveAs, contentDescription = null, tint = TealAccent) },
                    selected = false,
                    onClick = onSaveExportFile,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_save_export_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_open_file)) },
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = TextSecondary) },
                    selected = false,
                    onClick = onOpenFile,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_open_file_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_copy_code)) },
                    icon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TextSecondary) },
                    selected = false,
                    onClick = onCopyCode,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_copy_code_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_clear_editor), color = ErrorCrimson) },
                    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ErrorCrimson) },
                    selected = false,
                    onClick = onClearEditor,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_clear_code_button")
                )

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = HairlineBorder
                )
                Spacer(modifier = Modifier.height(10.dp))

                DrawerSectionLabel(text = stringResource(R.string.drawer_section_info))

                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_settings),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(
                                    if (hasGeminiApiKey) R.string.settings_drawer_subtitle_cloud
                                    else R.string.settings_drawer_subtitle_offline
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasGeminiApiKey) RunEmerald else TextMuted
                            )
                        }
                    },
                    icon = {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = if (hasGeminiApiKey) RunEmerald else ElectricCyan
                        )
                    },
                    selected = false,
                    onClick = onOpenSettings,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_settings_button")
                )

                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_check_updates),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            val updateSubtitle = when {
                                isCheckingUpdates -> stringResource(R.string.update_checking_subtitle)
                                availableUpdateVersion != null -> {
                                    val ver = if (availableUpdateVersion.startsWith("v", ignoreCase = true)) {
                                        availableUpdateVersion
                                    } else {
                                        "v$availableUpdateVersion"
                                    }
                                    stringResource(R.string.update_ready_subtitle, ver)
                                }
                                else -> stringResource(R.string.update_default_subtitle)
                            }
                            Text(
                                text = updateSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (availableUpdateVersion != null) RunEmerald else TextMuted
                            )
                        }
                    },
                    icon = {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (availableUpdateVersion != null) RunEmerald else ElectricCyan
                        )
                    },
                    selected = false,
                    onClick = onCheckForUpdates,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_check_updates_button")
                )

                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_about_developer),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.developer_name),
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricCyan
                            )
                        }
                    },
                    icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = ElectricCyan) },
                    selected = false,
                    onClick = onOpenAboutDeveloper,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_about_developer_button")
                )
            }

            // Pinned Drawer Footer
            HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElevatedChrome)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.developed_by_credit),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp
                    ),
                    color = TextSecondary
                )
                val displayVersion = if (BuildConfig.VERSION_NAME.startsWith("v", ignoreCase = true)) {
                    BuildConfig.VERSION_NAME
                } else {
                    "v${BuildConfig.VERSION_NAME}"
                }
                Text(
                    text = displayVersion,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.Bold
        ),
        color = TextMuted,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
    )
}
