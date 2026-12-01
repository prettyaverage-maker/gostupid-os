package com.gostupid.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.ToolCard
import com.gostupid.launcher.ui.Notice

@Composable
fun HomeScreen(
    status: Status,
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    open: (Screen) -> Unit,
) {
    MobileTabShell(
        currentTab = currentTab,
        onTabSelect = onTabSelect,
        status = status,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // Clock
                Text(
                    text = status.time,
                    style = MaterialTheme.typography.displayLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Date
                Text(
                    text = status.date,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Tools grid
                ToolGrid(AllTools.home, open)

                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        },
    )
}

@Composable
fun ToolsScreen(
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    status: Status,
    open: (Screen) -> Unit,
) {
    MobileTabShell(
        currentTab = currentTab,
        onTabSelect = onTabSelect,
        status = status,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 32.dp),
            ) {
                ToolGrid(AllTools.all, open)
            }
        },
    )
}

@Composable
private fun ToolGrid(tools: List<Tool>, open: (Screen) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tools.forEach { tool ->
            ToolCard(
                label = tool.label,
                icon = tool.icon,
                onClick = {
                    when (tool) {
                        is Tool.Internal -> open(tool.screen)
                        is Tool.External -> {
                            if (!context.launch(tool)) {
                                Notice.show("${tool.label} isn't available")
                            }
                        }
                    }
                },
            )
        }
    }
}

// Keep Tool data class for reference
// See Tools.kt for actual definition