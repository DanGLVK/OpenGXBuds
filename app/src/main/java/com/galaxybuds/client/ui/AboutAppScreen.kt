package com.galaxybuds.client.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.galaxybuds.client.R
import com.galaxybuds.client.log.AppLog
import com.galaxybuds.client.state.PreferencesStore
import android.widget.Toast

import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutAppScreen(
    onBack: () -> Unit,
    onLegalInfoClick: () -> Unit,
    onLogsClick: () -> Unit,
) {
    val context = LocalContext.current
    val unlockedString = stringResource(R.string.adaptive_layout_unlocked_toast)
    val lockedString = stringResource(R.string.adaptive_layout_locked_toast)

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_app)) },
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
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))

            // App Icon Placeholder / Branding
            Surface(
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            var tapCount by remember { mutableIntStateOf(0) }
            val versionName = remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull().orEmpty().ifBlank { "1.0.0" }
            }
            Text(
                text = stringResource(R.string.app_version, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable {
                    tapCount++
                    if (tapCount in 4..6) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adaptive_layout_steps, 7 - tapCount),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else if (tapCount >= 7) {
                        PreferencesStore.isAdaptiveLayoutUnlocked = !PreferencesStore.isAdaptiveLayoutUnlocked
                        val msg = if (PreferencesStore.isAdaptiveLayoutUnlocked) 
                            unlockedString 
                        else 
                            lockedString
                        
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        tapCount = 0
                    }
                }
            )

            Spacer(Modifier.height(48.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            ) {
                if (AppLog.isEnabled) {
                    SettingRow(
                        icon = Icons.Default.BugReport,
                        title = stringResource(R.string.logs_title),
                        subtitle = stringResource(R.string.logs_subtitle),
                        onClick = onLogsClick
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                }
                SettingRow(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.legal_info),
                    onClick = onLegalInfoClick
                )
            }

            Spacer(Modifier.height(32.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.credits_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                
                Text(
                    text = stringResource(R.string.credits_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                
                CreditItem(
                    name = "Tim Schneeberger",
                    description = stringResource(R.string.credit_tim_desc),
                    onClick = {
                        val _ = runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, "https://github.com/timschneeb/GalaxyBudsClient".toUri())
                            context.startActivity(intent)
                        }
                    }
                )
                CreditItem(
                    name = stringResource(R.string.credit_community_name),
                    description = stringResource(R.string.credit_community_desc),
                )
            }
            
            Spacer(Modifier.height(48.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
private fun CreditItem(
    name: String, 
    description: String,
    onClick: (() -> Unit)? = null
) {
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        color = androidx.compose.ui.graphics.Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 8.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onClick != null) {
                Text(
                    text = "github.com/timschneeb/GalaxyBudsClient",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}
