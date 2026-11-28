package com.gostupid.launcher

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(status: Status, open: (Screen) -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 36.dp)) {
        Text(status.time, style = Type.clock)
        Spacer(Modifier.height(12.dp))
        Text(status.date, style = Type.date)
        Spacer(Modifier.weight(1f))
        ToolList(AllTools.home, Type.tool, open)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
fun ToolsScreen(open: (Screen) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 32.dp)) {
        ToolList(AllTools.all, Type.tool.copy(color = Color(0xFFD4D4D4)), open)
    }
}

@Composable
private fun ToolList(tools: List<Tool>, style: androidx.compose.ui.text.TextStyle, open: (Screen) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.toolGap)) {
        tools.forEach { tool ->
            Text(
                tool.label,
                style = style,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        when (tool) {
                            is Tool.Internal -> open(tool.screen)
                            is Tool.External -> if (!context.launch(tool)) {
                                Toast.makeText(context, "${tool.label} isn't available", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .padding(vertical = 4.dp)
            )
        }
    }
}
