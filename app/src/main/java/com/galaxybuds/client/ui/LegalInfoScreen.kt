package com.galaxybuds.client.ui

import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.galaxybuds.client.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalInfoScreen(
    onBack: () -> Unit
) {
    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.legal_info)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            LegalSection(
                title = stringResource(R.string.credits_title),
                content = stringResource(R.string.legal_info_content)
            )
            
            Spacer(Modifier.height(16.dp))
            
            LegalSection(
                title = stringResource(R.string.disclaimer_title),
                content = stringResource(R.string.disclaimer_content)
            )
            
            Spacer(Modifier.height(16.dp))
            
            LegalSection(
                title = stringResource(R.string.trademarks_title),
                content = stringResource(R.string.trademarks_content)
            )
            
            Spacer(Modifier.height(16.dp))
            
            LegalSection(
                title = stringResource(R.string.privacy_title),
                content = stringResource(R.string.privacy_content)
            )
            
            Spacer(Modifier.height(16.dp))
            
            LegalSection(
                title = stringResource(R.string.manual_credits_title),
                content = stringResource(R.string.manual_credits_content)
            )
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
private fun LegalSection(
    title: String,
    content: String
) {
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    // Parsed once per content change, not on every recomposition and remeasure.
    val spanned = remember(content) { Html.fromHtml(content, Html.FROM_HTML_MODE_COMPACT) }

    SettingsGroup {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { context ->
                    TextView(context).apply {
                        textSize = 14f
                        movementMethod = LinkMovementMethod.getInstance()
                    }
                },
                update = { textView ->
                    // Also updated here, not only in factory: capturing the colour
                    // once left the text unreadable after a theme switch.
                    textView.setTextColor(onSurfaceVariant)
                    textView.text = spanned
                }
            )
        }
    }
}
