package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.CCodeTemplate
import com.example.data.CodeTemplates
import com.example.data.SavedWorkspace
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalCStudioColors

@Composable
fun NavigationDrawerContent(
    currentFileName: String,
    savedWorkspaces: List<SavedWorkspace>,
    activeWorkspaceId: String?,
    activeThemeMode: AppThemeMode,
    isCloudAiEnabled: Boolean,
    hasGeminiApiKey: Boolean,
    isCheckingUpdates: Boolean,
    availableUpdateVersion: String?,
    onCreateNewWorkspace: () -> Unit,
    onSelectWorkspace: (SavedWorkspace) -> Unit,
    onRenameWorkspace: (SavedWorkspace) -> Unit,
    onDeleteWorkspace: (SavedWorkspace) -> Unit,
    onSelectTemplate: (CCodeTemplate) -> Unit,
    onSaveExportFile: () -> Unit,
    onOpenFile: () -> Unit,
    onCopyCode: () -> Unit,
    onClearEditor: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenAboutDeveloper: () -> Unit,
    enabledLabsCount: Int = 0,
    onOpenLabs: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        drawerContentColor = colors.onSurface,
        drawerTonalElevation = 0.dp,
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
                                    colors.background.copy(alpha = 0.48f),
                                    colors.surface.copy(alpha = 0.96f)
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
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.primaryContainer,
                        border = BorderStroke(1.dp, colors.outline),
                        tonalElevation = 0.dp,
                        modifier = Modifier.testTag("drawer_developer_credit")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.developed_by_credit),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outline)

            // Scrollable Drawer Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                DrawerSectionLabel(text = stringResource(R.string.drawer_section_my_programs))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onCreateNewWorkspace)
                        .testTag("drawer_new_workspace_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_new_code_file),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.onPrimaryContainer
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ext.successContainer,
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = stringResource(R.string.workspace_autosave_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ext.success,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (savedWorkspaces.isEmpty()) {
                    Text(
                        text = stringResource(R.string.workspace_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    savedWorkspaces.forEach { workspace ->
                        val isSelected = activeWorkspaceId == workspace.id
                        val lineCount = workspace.code.count { it == '\n' } + 1
                        SavedWorkspaceRow(
                            workspace = workspace,
                            lineCount = lineCount,
                            isSelected = isSelected,
                            onSelect = { onSelectWorkspace(workspace) },
                            onRename = { onRenameWorkspace(workspace) },
                            onDelete = { onDeleteWorkspace(workspace) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = colors.outline
                )
                Spacer(modifier = Modifier.height(10.dp))

                DrawerSectionLabel(text = stringResource(R.string.drawer_section_templates))

                CodeTemplates.all.forEach { template ->
                    val isSelected = activeWorkspaceId == null && currentFileName == template.fileName
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text(
                                    text = template.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                                )
                                Text(
                                    text = template.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant
                            )
                        },
                        selected = isSelected,
                        onClick = { onSelectTemplate(template) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = colors.primaryContainer,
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
                    color = colors.outline
                )
                Spacer(modifier = Modifier.height(10.dp))

                DrawerSectionLabel(text = stringResource(R.string.drawer_section_actions))

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_save_export), color = colors.onSurface) },
                    icon = { Icon(Icons.Rounded.SaveAs, contentDescription = null, tint = colors.secondary) },
                    selected = false,
                    onClick = onSaveExportFile,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_save_export_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_open_file), color = colors.onSurface) },
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = colors.onSurfaceVariant) },
                    selected = false,
                    onClick = onOpenFile,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_open_file_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_copy_code), color = colors.onSurface) },
                    icon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.onSurfaceVariant) },
                    selected = false,
                    onClick = onCopyCode,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_copy_code_button")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.action_clear_editor), color = ext.diagnosticError) },
                    icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ext.diagnosticError) },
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
                    color = colors.outline
                )
                Spacer(modifier = Modifier.height(10.dp))

                DrawerSectionLabel(text = stringResource(R.string.drawer_section_info))

                val settingsSubtext = if (isCloudAiEnabled && hasGeminiApiKey) {
                    "${activeThemeMode.displayName} • Cloud AI active"
                } else {
                    "${activeThemeMode.displayName} • Offline C Engine"
                }

                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_settings),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface
                            )
                            Text(
                                text = settingsSubtext,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondary
                            )
                        }
                    },
                    icon = {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = colors.primary
                        )
                    },
                    selected = false,
                    onClick = onOpenSettings,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_settings_button")
                )

                if (enabledLabsCount > 0) {
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text(
                                    text = stringResource(R.string.eclipse_labs_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (enabledLabsCount == 1) {
                                        stringResource(R.string.eclipse_labs_module_count_one)
                                    } else {
                                        stringResource(R.string.eclipse_labs_module_count_many, enabledLabsCount)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondary
                                )
                            }
                        },
                        icon = {
                            Icon(
                                Icons.Rounded.Science,
                                contentDescription = null,
                                tint = colors.secondary
                            )
                        },
                        selected = false,
                        onClick = onOpenLabs,
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("drawer_labs_button")
                    )
                }

                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_check_updates),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface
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
                                color = if (availableUpdateVersion != null) ext.success else ext.textMuted
                            )
                        }
                    },
                    icon = {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (availableUpdateVersion != null) ext.success else colors.primary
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
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.developer_name),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondary
                            )
                        }
                    },
                    icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.primary) },
                    selected = false,
                    onClick = onOpenAboutDeveloper,
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("drawer_about_developer_button")
                )
            }

            // Pinned Drawer Footer
            HorizontalDivider(thickness = 1.dp, color = colors.outline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.developed_by_credit),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp
                    ),
                    color = colors.onSurfaceVariant
                )
                val displayVersion = if (BuildConfig.VERSION_NAME.startsWith("v", ignoreCase = true)) {
                    BuildConfig.VERSION_NAME
                } else {
                    "v${BuildConfig.VERSION_NAME}"
                }
                Text(
                    text = displayVersion,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondary
                )
            }
        }
    }
}

@Composable
private fun SavedWorkspaceRow(
    workspace: SavedWorkspace,
    lineCount: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current
    val containerColor = if (isSelected) colors.primaryContainer else Color.Transparent

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .testTag("drawer_workspace_${workspace.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = if (isSelected) colors.onPrimaryContainer else colors.secondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = workspace.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ext.success)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.workspace_auto_saved_subtitle, lineCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRename,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("drawer_rename_workspace_${workspace.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cd_rename_file),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("drawer_delete_workspace_${workspace.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_file),
                    tint = ext.diagnosticError.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    val ext = LocalCStudioColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.Bold
        ),
        color = ext.textMuted,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
    )
}
