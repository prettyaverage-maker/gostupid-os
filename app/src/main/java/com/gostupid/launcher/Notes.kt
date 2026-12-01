package com.gostupid.launcher

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.ScreenShells.MobileTabShell
import com.gostupid.launcher.LightOSComponents.BottomNavItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Note
import com.gostupid.launcher.ScreenShells.BottomNav

@Composable
fun NotesScreen(
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    status: Status,
) {
    val prefs = LocalContext.current.getSharedPreferences("notes", Context.MODE_PRIVATE)
    var text by remember { mutableStateOf(prefs.getString("text", "") ?: "") }

    MobileTabShell(
        currentTab = currentTab,
        onTabSelect = onTabSelect,
        status = status,
        content = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 16.dp)
                    .imePadding(),
            ) {
                if (text.isEmpty()) {
                    Text(
                        "Write something…",
                        style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        prefs.edit().putString("text", it).apply()
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
    )
}