package com.example.remote

import android.annotation.SuppressLint
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalCStudioColors

private const val INLINE_HTML_BASE_URL = "https://eclipse-labs.local/"

@Composable
fun MaintenanceGate(
    config: EclipseRemoteConfig,
    isRefreshing: Boolean,
    onRetry: () -> Unit,
    content: @Composable () -> Unit
) {
    if (!config.maintenanceMode) {
        content()
        return
    }

    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val message = config.maintenanceMessage.ifBlank {
        stringResource(R.string.eclipse_maintenance_default_message)
    }

    Surface(
        color = colors.background,
        contentColor = colors.onBackground,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxSize()
            .testTag("eclipse_maintenance_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(ext.warningContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Text(
                        text = stringResource(R.string.eclipse_maintenance_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onRetry,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            disabledContainerColor = colors.primary.copy(alpha = 0.4f),
                            disabledContentColor = colors.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("eclipse_maintenance_retry_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                color = colors.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.eclipse_maintenance_checking),
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.eclipse_maintenance_retry),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RemoteBannerCard(
    banner: RemoteBannerConfig,
    onActionClick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val (accentColor, bgColor, iconVector) = when (banner.severity) {
        "warning", "warn" -> Triple(ext.warning, ext.warningContainer, Icons.Rounded.Warning)
        "error", "danger", "critical" -> Triple(ext.diagnosticError, ext.diagnosticErrorContainer, Icons.Rounded.ErrorOutline)
        "success" -> Triple(ext.success, ext.successContainer, Icons.Rounded.CheckCircle)
        else -> Triple(colors.primary, colors.surface, Icons.Rounded.Info)
    }

    val safeActionUrl = banner.actionUrl?.takeIf { EclipseRemoteUrlValidator.isSafeHttpsUrl(it) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("eclipse_remote_banner_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (banner.title.isNotBlank()) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (banner.message.isNotBlank()) {
                    Text(
                        text = banner.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (safeActionUrl != null) {
                TextButton(
                    onClick = { onActionClick(safeActionUrl) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("eclipse_remote_banner_action_button")
                ) {
                    Text(
                        text = banner.actionLabel?.ifBlank { null }
                            ?: stringResource(R.string.eclipse_banner_open_link),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (banner.dismissible) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("eclipse_remote_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.eclipse_banner_dismiss_cd),
                        tint = ext.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicLabsScreen(
    modules: List<DynamicLabModule>,
    onClose: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current
    var activeModuleId by remember(modules) { mutableStateOf<String?>(null) }
    val activeModule = remember(modules, activeModuleId) {
        modules.firstOrNull { it.id == activeModuleId }
    }

    if (activeModule != null) {
        DynamicLabWebViewScreen(
            module = activeModule,
            onNavigateBack = { activeModuleId = null },
            onCloseAll = onClose
        )
        return
    }

    BackHandler(enabled = true) {
        onClose()
    }

    Surface(
        color = colors.background,
        contentColor = colors.onBackground,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxSize()
            .testTag("eclipse_labs_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("eclipse_labs_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.eclipse_labs_cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.eclipse_labs_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onBackground
                        )
                        Text(
                            text = stringResource(R.string.eclipse_labs_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondary
                        )
                    }
                }
            )

            HorizontalDivider(thickness = 1.dp, color = colors.outline)

            if (modules.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = ext.textMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.eclipse_labs_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onBackground
                        )
                        Text(
                            text = stringResource(R.string.eclipse_labs_empty_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    ) {
                        items(modules, key = { it.id }) { module ->
                            DynamicLabModuleCard(
                                module = module,
                                onClick = { activeModuleId = module.id }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicLabModuleCard(
    module: DynamicLabModule,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val modeLabel = if (module.isInlineHtml) {
        stringResource(R.string.eclipse_labs_mode_inline)
    } else {
        stringResource(R.string.eclipse_labs_mode_web)
    }
    val modeIcon = if (module.isInlineHtml) Icons.Rounded.Code else Icons.Rounded.Language
    val accent = if (module.isInlineHtml) colors.secondary else colors.primary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("eclipse_lab_module_${module.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = modeIcon,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = module.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!module.badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primaryContainer,
                            border = BorderStroke(1.dp, colors.outline),
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = module.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (module.description.isNotBlank()) {
                    Text(
                        text = module.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DynamicLabWebViewScreen(
    module: DynamicLabModule,
    onNavigateBack: () -> Unit,
    onCloseAll: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current
    val webViewBgColorInt = if (ext.themeMode == AppThemeMode.AMOLED_GHOST) {
        0xFF000000.toInt()
    } else {
        0xFF07090F.toInt()
    }

    var webViewRef by remember(module.id) { mutableStateOf<WebView?>(null) }
    var loadProgress by remember(module.id) { mutableIntStateOf(0) }
    var hasLoadError by remember(module.id) { mutableStateOf(false) }
    var blockedNotice by remember(module.id) { mutableStateOf(false) }

    val loadModuleContent: (WebView) -> Unit = remember(module) {
        { wv ->
            hasLoadError = false
            blockedNotice = false
            if (module.isInlineHtml) {
                wv.loadDataWithBaseURL(
                    INLINE_HTML_BASE_URL,
                    module.inlineHtml.orEmpty(),
                    "text/html",
                    "UTF-8",
                    null
                )
            } else {
                val safeUrl = module.url?.trim()
                if (EclipseRemoteUrlValidator.isSafeHttpsUrl(safeUrl)) {
                    wv.loadUrl(safeUrl!!)
                } else {
                    hasLoadError = true
                }
            }
        }
    }

    BackHandler(enabled = true) {
        val currentWebView = webViewRef
        if (currentWebView != null && currentWebView.canGoBack()) {
            currentWebView.goBack()
        } else {
            onNavigateBack()
        }
    }

    DisposableEffect(module.id) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    Surface(
        color = colors.background,
        contentColor = colors.onBackground,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxSize()
            .testTag("eclipse_lab_webview_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground,
                    actionIconContentColor = colors.onBackground
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("eclipse_lab_webview_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.eclipse_labs_cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = module.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (module.isInlineHtml) R.string.eclipse_labs_mode_inline
                                else R.string.eclipse_labs_mode_web
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { webViewRef?.let(loadModuleContent) },
                        modifier = Modifier.testTag("eclipse_lab_webview_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.eclipse_labs_cd_reload)
                        )
                    }
                    IconButton(
                        onClick = onCloseAll,
                        modifier = Modifier.testTag("eclipse_lab_webview_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.eclipse_labs_cd_close)
                        )
                    }
                }
            )

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = colors.primary,
                    trackColor = colors.outline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            } else {
                HorizontalDivider(thickness = 1.dp, color = colors.outline)
            }

            if (blockedNotice) {
                Surface(
                    color = ext.warningContainer,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.eclipse_labs_blocked_url),
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(webViewBgColorInt)
                            configureSandboxedSettings(settings)

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val targetUrl = request?.url?.toString()
                                    if (EclipseRemoteUrlValidator.isSafeHttpsUrl(targetUrl)) {
                                        blockedNotice = false
                                        return false
                                    }
                                    blockedNotice = true
                                    return true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loadProgress = 100
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        hasLoadError = true
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress.coerceIn(0, 100)
                                }

                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String?,
                                    callback: GeolocationPermissions.Callback?
                                ) {
                                    callback?.invoke(origin, false, false)
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    request?.deny()
                                }
                            }

                            webViewRef = this
                            loadModuleContent(this)
                        }
                    },
                    update = { wv ->
                        wv.setBackgroundColor(webViewBgColorInt)
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (hasLoadError) {
                    Surface(
                        color = colors.background,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = ext.diagnosticError,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.eclipse_labs_load_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = { webViewRef?.let(loadModuleContent) },
                                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("eclipse_lab_webview_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun configureSandboxedSettings(webSettings: WebSettings) {
    webSettings.javaScriptEnabled = true
    webSettings.domStorageEnabled = true
    webSettings.allowFileAccess = false
    webSettings.allowContentAccess = false
    webSettings.allowFileAccessFromFileURLs = false
    webSettings.allowUniversalAccessFromFileURLs = false
    webSettings.javaScriptCanOpenWindowsAutomatically = false
    webSettings.setSupportMultipleWindows(false)
    webSettings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    webSettings.builtInZoomControls = false
    webSettings.displayZoomControls = false
}
