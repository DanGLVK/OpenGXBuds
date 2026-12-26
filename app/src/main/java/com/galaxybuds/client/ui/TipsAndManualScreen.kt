package com.galaxybuds.client.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.content.HelpRepository
import com.galaxybuds.client.content.Manual
import com.galaxybuds.client.content.Tip
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.state.DeviceViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class TipsAndManualData(
    val loaded: Boolean = false,
    val tips: List<Tip> = emptyList(),
    val manual: Manual? = null,
    val hasManuals: Boolean = false,
)

/**
 * Samsung's "Tips and user manual": a short list of tips for the connected
 * model, followed by the chapters of its bundled user guide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipsAndManualScreen(
    onBack: () -> Unit,
    onChapterClick: (Int) -> Unit,
    viewModel: DeviceViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lang = remember(context) { HelpRepository.language(context) }
    val spec = remember(state.model) { DeviceSpecHelper.findByModel(state.model) }
    val data by produceState(initialValue = TipsAndManualData(), context, state.model, spec, lang) {
        value = withContext(Dispatchers.IO) {
            TipsAndManualData(
                loaded = true,
                tips = HelpRepository.tipsFor(context, state.model, spec),
                manual = HelpRepository.manual(context, state.model, lang),
                hasManuals = HelpRepository.hasManuals(context),
            )
        }
    }
    val tips = data.tips
    val manual = data.manual
    val hasManuals = data.hasManuals

    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.user_manual)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = 8.dp,
                // The LazyColumn runs behind the transparent navigation bar, so
                // its last row needs the bar's height in addition to the gap.
                bottom = 32.dp + navigationBarInset(),
            ),
        ) {
            if (data.loaded && tips.isEmpty() && !hasManuals) {
                item {
                    Text(
                        text = stringResource(R.string.tips_and_manual_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }

            if (tips.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.tips),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp),
                    )
                }

                items(tips, key = { it.id }) { tip ->
                    TipCard(
                        tip = tip,
                        lang = lang,
                        expanded = expanded == tip.id,
                        onToggle = { expanded = if (expanded == tip.id) null else tip.id },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            // A build without generated guides hides this section entirely; the
            // settings entry that leads here is hidden for the same reason.
            if (hasManuals) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.user_manual),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                    )
                }

                when {
                    manual == null -> {
                        item {
                            Text(
                                text = stringResource(R.string.manual_unavailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                        val page = HelpRepository.supportPage(state.model, lang)
                        if (page != null) {
                            item {
                                TextButton(
                                    onClick = { openUrl(context, page) },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) {
                                    Text(stringResource(R.string.manual_open_online))
                                }
                            }
                        }
                    }

                    else -> {
                        item {
                            Text(
                                text = stringResource(
                                    R.string.manual_model_line,
                                    state.model.displayName,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                            )
                        }
                        if (manual.isFallback(lang)) {
                            item {
                                Text(
                                    text = stringResource(R.string.manual_language_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                                )
                            }
                        }
                        item {
                            SettingsGroup {
                                manual.doc.chapters.forEachIndexed { index, chapter ->
                                    if (index > 0) {
                                        HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                                    }
                                    SettingRow(
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        title = chapter.title,
                                        subtitle = stringResource(
                                            R.string.manual_section_count,
                                            chapter.sections.size,
                                        ),
                                        onClick = { onChapterClick(index) },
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

/** Opens a web page in whatever browser the user has; the app itself has no network access. */
private fun openUrl(context: Context, url: String) {
    val _ = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

@Composable
private fun TipCard(
    tip: Tip,
    lang: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val title = tip.title[lang] ?: tip.title["en"].orEmpty()
    val paragraphs = tip.body[lang] ?: tip.body["en"].orEmpty()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "TipChevronRotation",
    )

    SettingsGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .animateContentSize()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = HelpRepository.icon(tip.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                paragraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 38.dp, top = 4.dp),
                    )
                }
            }
        }
    }
}
