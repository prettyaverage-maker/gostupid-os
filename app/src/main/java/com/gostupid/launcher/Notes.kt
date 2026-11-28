package com.gostupid.launcher

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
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

@Composable
fun NotesScreen() {
    val prefs = LocalContext.current.getSharedPreferences("notes", Context.MODE_PRIVATE)
    var text by remember { mutableStateOf(prefs.getString("text", "") ?: "") }

    Box(Modifier.fillMaxSize().padding(top = 12.dp).imePadding()) {
        if (text.isEmpty()) Text("Write something…", style = Type.body.copy(color = Colors.faint))
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                prefs.edit().putString("text", it).apply()
            },
            textStyle = Type.body,
            cursorBrush = SolidColor(Colors.text),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
