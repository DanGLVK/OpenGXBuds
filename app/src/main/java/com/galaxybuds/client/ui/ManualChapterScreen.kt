package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.content.HelpRepository
import com.galaxybuds.client.content.Manual
import com.galaxybuds.client.content.ManualBlock
import com.galaxybuds.client.state.DeviceViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One chapter of the bundled user guide, rendered as native text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualChapterScreen(
    chapterIndex: Int,
    onBack: () -> Unit,
    viewModel: DeviceViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lang = remember(context) { HelpRepository.language(context) }
    val manual by produceState<Manual?>(initialValue = null, context, state.model, lang) {
        value = withContext(Dispatchers.IO) { HelpRepository.manual(context, state.model, lang) }
    }
    val chapter = manual?.doc?.chapters?.getOrNull(chapterIndex)

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(chapter?.title ?: stringResource(R.string.user_manual)) },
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
        if (chapter == null) {
            Text(
                text = stringResource(R.string.manual_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = 8.dp,
                // The list runs behind the transparent navigation bar.
                bottom = 48.dp + navigationBarInset(),
            ),
        ) {
            chapter.sections.forEachIndexed { sectionIndex, section ->
                // A section header that merely repeats the chapter title adds
                // nothing; the top bar already shows it.
                if (section.title.isNotBlank() &&
                    !section.title.equals(chapter.title, ignoreCase = true)
                ) {
                    item(key = "h-$sectionIndex") {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                        )
                    }
                }
                items(section.blocks) { block ->
                    BlockView(block)
                }
            }
        }
    }
}

@Composable
private fun BlockView(block: ManualBlock) {
    when (block.type) {
        "ul" -> Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 2.dp),
        ) {
            block.items.forEach { item ->
                Row {
                    Text(
                        text = "\u2022",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        "step" -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = 3.dp),
        )

        else -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 3.dp),
        )
    }
}
