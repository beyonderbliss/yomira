package eu.kanade.presentation.browse

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.DisplayMetrics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.extension.interactor.ExtensionSourceItem
import eu.kanade.presentation.browse.components.ExtensionIcon
import eu.kanade.presentation.browse.components.ExtensionPill
import eu.kanade.presentation.browse.components.label
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TrailingWidgetBuffer
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.displayName
import eu.kanade.tachiyomi.ui.browse.extension.details.ExtensionDetailsViewModel
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.startActivityOrToast
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Eyeglasses2
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.domain.source.health.SourceHealthAssessment
import tachiyomi.domain.source.health.SourceHealthConfidence
import tachiyomi.domain.source.health.SourceHealthStatus
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.model.legacyLang
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ExtensionDetailsScreen(
    navigateUp: () -> Unit,
    state: ExtensionDetailsViewModel.State.Success,
    onClickSourcePreferences: (sourceId: Long) -> Unit,
    onClickEnableAll: () -> Unit,
    onClickDisableAll: () -> Unit,
    onClickClearCookies: () -> Unit,
    onClickUninstall: () -> Unit,
    onClickSource: (sourceId: Long) -> Unit,
    onClickIncognito: (Boolean) -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.label_extension_info),
                navigateUp = navigateUp,
                actions = {
                    AppBarActions(
                        actions = listOf(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_enable_all),
                                onClick = onClickEnableAll,
                            ),
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_disable_all),
                                onClick = onClickDisableAll,
                            ),
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.pref_clear_cookies),
                                onClick = onClickClearCookies,
                            ),
                        ),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        ExtensionDetails(
            contentPadding = paddingValues,
            extension = state.extension,
            onClickStore = state.extension.store
                ?.contact
                ?.website
                ?.takeIf { it.isNotBlank() }
                ?.let { website -> { uriHandler.openUri(website) } },
            sources = state.sources,
            healthAssessments = state.healthAssessments,
            incognitoMode = state.isIncognito,
            onClickSourcePreferences = onClickSourcePreferences,
            onClickUninstall = onClickUninstall,
            onClickSource = onClickSource,
            onClickIncognito = onClickIncognito,
        )
    }
}

@Composable
private fun ExtensionDetails(
    contentPadding: PaddingValues,
    extension: Extension.Loaded,
    onClickStore: (() -> Unit)?,
    sources: List<ExtensionSourceItem>,
    healthAssessments: Map<Long, List<SourceHealthAssessment>>,
    incognitoMode: Boolean,
    onClickSourcePreferences: (sourceId: Long) -> Unit,
    onClickUninstall: () -> Unit,
    onClickSource: (sourceId: Long) -> Unit,
    onClickIncognito: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var showContentWarning by remember { mutableStateOf(false) }
    val contentWarning = extension.contentWarning.label

    ScrollbarLazyColumn(
        contentPadding = contentPadding,
    ) {
        if (extension.isObsolete) {
            item {
                WarningBanner(MR.strings.obsolete_extension_message)
            }
        }

        item {
            DetailsHeader(
                extension = extension,
                extIncognitoMode = incognitoMode,
                onClickUninstall = onClickUninstall,
                onClickAppInfo = {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", extension.pkgName, null)
                        context.startActivityOrToast(this)
                    }
                    Unit
                }.takeIf { extension.isShared },
                onClickStore = onClickStore,
                onClickContentWarning = {
                    showContentWarning = true
                },
                onExtIncognitoChange = onClickIncognito,
            )
        }

        items(
            items = sources,
            key = { it.source.id },
        ) { source ->
            SourceSwitchPreference(
                modifier = Modifier.animateItem(),
                source = source,
                healthAssessments = healthAssessments[source.source.id].orEmpty(),
                onClickSourcePreferences = onClickSourcePreferences,
                onClickSource = onClickSource,
            )
        }
    }
    if (showContentWarning && contentWarning != null) {
        ContentWarningDialog(
            label = contentWarning.title,
            description = contentWarning.description,
            onClickConfirm = {
                showContentWarning = false
            },
        )
    }
}

@Composable
private fun DetailsHeader(
    extension: Extension.Installed,
    extIncognitoMode: Boolean,
    onClickStore: (() -> Unit)?,
    onClickContentWarning: () -> Unit,
    onClickUninstall: () -> Unit,
    onClickAppInfo: (() -> Unit)?,
    onExtIncognitoChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val contentWarning = extension.contentWarning.label

    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.padding.medium)
                .padding(
                    top = MaterialTheme.padding.medium,
                    bottom = MaterialTheme.padding.small,
                )
                .clickable {
                    val extDebugInfo = buildString {
                        append(
                            """
                            Extension name: ${extension.name} (lang: ${extension.lang}; package: ${extension.pkgName})
                            Extension version: ${extension.versionName} (lib: ${extension.libVersion}; version code: ${extension.versionCode})
                            Content warning: ${extension.contentWarning}
                            """.trimIndent(),
                        )

                        if (extension is Extension.Loaded) {
                            append("\n\n")
                            appendLine(
                                """
                                Update available: ${extension.hasUpdate}
                                Orphaned: ${extension.isObsolete}
                                Shared: ${extension.isShared}
                                """.trimIndent(),
                            )
                            val store = extension.store
                            if (store != null) {
                                append("Repository: ${store.indexUrl}")
                            }
                        }
                    }
                    context.copyToClipboard("Extension Debug information", extDebugInfo)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExtensionIcon(
                modifier = Modifier
                    .size(112.dp),
                extension = extension,
                density = DisplayMetrics.DENSITY_XXXHIGH,
            )

            Text(
                text = extension.name,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )

            Text(
                text = extension.pkgName,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            extension.store?.let { store ->
                Text(
                    text = store.name,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = onClickStore != null) { onClickStore?.invoke() }
                        .padding(
                            horizontal = MaterialTheme.padding.extraSmall,
                            vertical = MaterialTheme.padding.extraSmall / 2,
                        ),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if ((extension as? Extension.Loaded)?.isShared == false) {
                ExtensionPill(
                    text = stringResource(MR.strings.ext_installer_private),
                    modifier = Modifier.padding(top = MaterialTheme.padding.small),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MaterialTheme.padding.medium,
                    vertical = MaterialTheme.padding.small,
                ),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoText(
                modifier = Modifier.weight(1f),
                primaryText = extension.versionName,
                secondaryText = stringResource(MR.strings.ext_info_version),
            )

            InfoDivider()

            InfoText(
                modifier = Modifier.weight(1f),
                primaryText = LocaleHelper.getSourceDisplayName(extension.lang, context),
                secondaryText = stringResource(MR.strings.ext_info_language),
            )

            if (contentWarning != null) {
                InfoDivider()

                InfoText(
                    modifier = Modifier.weight(1f),
                    primaryText = stringResource(contentWarning.title),
                    primaryTextColor = contentWarning.color,
                    secondaryText = stringResource(MR.strings.ext_info_warning),
                    onClick = onClickContentWarning,
                )
            }
        }

        Row(
            modifier = Modifier
                .padding(horizontal = MaterialTheme.padding.medium)
                .padding(top = MaterialTheme.padding.small),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onClickUninstall,
            ) {
                Text(stringResource(MR.strings.ext_uninstall))
            }

            if (onClickAppInfo != null) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = onClickAppInfo,
                ) {
                    Text(stringResource(MR.strings.ext_app_info))
                }
            }
        }

        TextPreferenceWidget(
            modifier = Modifier.padding(horizontal = MaterialTheme.padding.small),
            title = stringResource(MR.strings.pref_incognito_mode),
            subtitle = stringResource(MR.strings.pref_incognito_mode_extension_summary),
            icon = MaterialSymbols.Rounded.Eyeglasses2,
            widget = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Switch(
                        checked = extIncognitoMode,
                        onCheckedChange = onExtIncognitoChange,
                        modifier = Modifier.padding(start = TrailingWidgetBuffer),
                    )
                }
            },
        )

        HorizontalDivider()
    }
}

@Composable
private fun InfoText(
    primaryText: String,
    secondaryText: String,
    modifier: Modifier = Modifier,
    primaryTextColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(interactionSource = null, indication = null, onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier.then(clickableModifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = primaryText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall,
            color = primaryTextColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = secondaryText + if (onClick != null) " ⓘ" else "",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun InfoDivider() {
    VerticalDivider(
        modifier = Modifier
            .padding(horizontal = MaterialTheme.padding.small)
            .height(24.dp),
    )
}

@Composable
private fun SourceSwitchPreference(
    source: ExtensionSourceItem,
    healthAssessments: List<SourceHealthAssessment>,
    onClickSourcePreferences: (sourceId: Long) -> Unit,
    onClickSource: (sourceId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val noObservations = stringResource(MR.strings.source_health_no_observations)
    val statusLabels = mapOf(
        SourceHealthStatus.HEALTHY to stringResource(MR.strings.source_health_status_healthy),
        SourceHealthStatus.DEGRADED to stringResource(MR.strings.source_health_status_degraded),
        SourceHealthStatus.NETWORK_RESTRICTED to stringResource(MR.strings.source_health_status_network_restricted),
        SourceHealthStatus.CHALLENGE_PROTECTED to stringResource(MR.strings.source_health_status_challenge),
        SourceHealthStatus.SOURCE_FAILURE to stringResource(MR.strings.source_health_status_source_failure),
        SourceHealthStatus.UNKNOWN to stringResource(MR.strings.source_health_status_unknown),
    )
    val confidenceLabels = mapOf(
        SourceHealthConfidence.LOW to stringResource(MR.strings.source_health_confidence_low),
        SourceHealthConfidence.MEDIUM to stringResource(MR.strings.source_health_confidence_medium),
        SourceHealthConfidence.HIGH to stringResource(MR.strings.source_health_confidence_high),
    )
    val recommendationLabels = mapOf(
        "healthy" to stringResource(MR.strings.source_health_recommendation_healthy),
        "degraded" to stringResource(MR.strings.source_health_recommendation_degraded),
        "network_restricted" to stringResource(MR.strings.source_health_recommendation_network_restricted),
        "challenge" to stringResource(MR.strings.source_health_recommendation_challenge),
        "source_failure" to stringResource(MR.strings.source_health_recommendation_source_failure),
        "unknown" to stringResource(MR.strings.source_health_recommendation_unknown),
        "stale" to stringResource(MR.strings.source_health_recommendation_stale),
        "image_decode" to stringResource(MR.strings.source_health_recommendation_image_decode),
        "local_cache" to stringResource(MR.strings.source_health_recommendation_local_cache),
        "rate_limited" to stringResource(MR.strings.source_health_recommendation_rate_limited),
        "network" to stringResource(MR.strings.source_health_recommendation_network),
    )

    val healthSummary = healthAssessments
        .sortedWith(compareBy({ it.operation.name }, { it.networkContext?.transport?.name.orEmpty() }))
        .joinToString(separator = "\n") { assessment ->
            val operation = assessment.operation.name.lowercase().replace('_', ' ')
                .replaceFirstChar { it.uppercase() }
            val context = assessment.networkContext?.let {
                val vpn = when (it.isVpnActive) {
                    true -> "VPN on"
                    false -> "VPN off"
                    null -> "VPN unknown"
                }
                "${it.transport.name.lowercase()}, $vpn"
            } ?: "network context unknown"
            val recommendationKey = when {
                assessment.isStale -> "stale"
                assessment.operation == SourceOperation.IMAGE_DECODE -> "image_decode"
                assessment.operation in setOf(
                    SourceOperation.PAGE_LIST_CACHE_READ,
                    SourceOperation.PAGE_LIST_CACHE_WRITE,
                    SourceOperation.IMAGE_CACHE_READ,
                    SourceOperation.IMAGE_CACHE_WRITE,
                ) -> "local_cache"
                "RATE_LIMITED" in assessment.reasonCodes -> "rate_limited"
                assessment.status == SourceHealthStatus.NETWORK_RESTRICTED -> "network_restricted"
                assessment.status == SourceHealthStatus.CHALLENGE_PROTECTED -> "challenge"
                assessment.status == SourceHealthStatus.SOURCE_FAILURE -> "source_failure"
                assessment.status == SourceHealthStatus.DEGRADED -> "degraded"
                "NETWORK_ERROR" in assessment.reasonCodes -> "network"
                assessment.status == SourceHealthStatus.HEALTHY -> "healthy"
                else -> "unknown"
            }
            val statusLabel = statusLabels.getValue(assessment.status)
            val confidenceLabel = confidenceLabels.getValue(assessment.confidence)
            val recommendationLabel = recommendationLabels.getValue(recommendationKey)
            "$operation: $statusLabel ($confidenceLabel) · $context\n$recommendationLabel"
        }.ifEmpty {
            noObservations
        }

    TextPreferenceWidget(
        modifier = modifier,
        title = if (source.labelAsName) {
            source.source.displayName
        } else {
            LocaleHelper.getSourceDisplayName(source.source.legacyLang, context)
        },
        subtitle = stringResource(MR.strings.source_health) + "\n" + healthSummary,
        widget = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (source.source is ConfigurableSource) {
                    IconButton(onClick = { onClickSourcePreferences(source.source.id) }) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Settings,
                            contentDescription = stringResource(MR.strings.label_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Switch(
                    checked = source.enabled,
                    onCheckedChange = null,
                    modifier = Modifier.padding(start = TrailingWidgetBuffer),
                )
            }
        },
        onPreferenceClick = { onClickSource(source.source.id) },
    )
}

@Composable
private fun ContentWarningDialog(
    label: StringResource,
    description: StringResource,
    onClickConfirm: () -> Unit,
) {
    AlertDialog(
        title = {
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(text = stringResource(description))
        },
        confirmButton = {
            TextButton(onClick = onClickConfirm) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        onDismissRequest = onClickConfirm,
    )
}
