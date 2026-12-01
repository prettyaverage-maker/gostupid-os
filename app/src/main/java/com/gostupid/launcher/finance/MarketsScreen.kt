package com.gostupid.launcher.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.Section
import com.gostupid.launcher.TextAction
import com.gostupid.launcher.ui.PillButton
import kotlinx.coroutines.launch

@Composable
fun MarketsScreen() {
    val context = LocalContext.current
    val store = remember { MarketsStore(context) }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { store.refresh() }; version++ }

    fun checked(input: String, then: (Quote) -> Unit) {
        val symbol = input.trim().uppercase()
        if (symbol.isEmpty()) return
        message = "Checking $symbol…"
        scope.launch {
            runCatching { Yahoo.quote(symbol) }
                .onSuccess { q -> store.quotes = store.quotes + (q.symbol to q); then(q); message = "Added ${q.name}" }
                .onFailure { message = "Couldn't find $symbol. ASX shares end in .AX (e.g. CBA.AX)." }
            version++
        }
    }

    androidx.compose.runtime.key(version) {
        MobileBlankShell(
            content = {
                Box(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                MarketsEditor(
                    watchlist = store.watchlist,
                    holdings = store.holdings,
                    quotes = store.quotes,
                    message = message,
                    onAddWatch = { s -> checked(s) { q -> store.watchlist = (store.watchlist + q.symbol).distinct() } },
                    onRemoveWatch = { s -> store.watchlist = store.watchlist - s; version++ },
                    onAddHolding = { s, shares -> checked(s) { q -> store.holdings = store.holdings.filter { it.symbol != q.symbol } + Holding(q.symbol, shares) } },
                    onRemoveHolding = { s -> store.holdings = store.holdings.filter { it.symbol != s }; version++ },
                )
                }
            },
        )
    }
}

@Composable
fun MarketsEditor(
    watchlist: List<String>,
    holdings: List<Holding>,
    quotes: Map<String, Quote>,
    message: String?,
    onAddWatch: (String) -> Unit,
    onRemoveWatch: (String) -> Unit,
    onAddHolding: (String, Double) -> Unit,
    onRemoveHolding: (String) -> Unit,
) {
    var watchInput by remember { mutableStateOf("") }
    var holdSymbol by remember { mutableStateOf("") }
    var holdShares by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 24.dp)) {
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp)) }

        portfolio(holdings, quotes)?.let { p ->
            Section("Portfolio")
            Text(formatMoney(p.value), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp))
            Text("${if (p.dayChange >= 0) "+" else ""}${formatMoney(p.dayChange)} (${formatPercent(p.dayChangePercent)}) today".uppercase(), style = MaterialTheme.typography.labelSmall)
        }

        Section("Watchlist")
        watchlist.forEach { s -> SymbolRow(s, quotes[s], null) { onRemoveWatch(s) } }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Field(watchInput, { watchInput = it }, "Symbol, e.g. BHP.AX or AAPL", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextAction("Add", { onAddWatch(watchInput); watchInput = "" })
        }

        Section("Holdings")
        holdings.forEach { h -> SymbolRow(h.symbol, quotes[h.symbol], h.shares) { onRemoveHolding(h.symbol) } }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Field(holdSymbol, { holdSymbol = it }, "Symbol", Modifier.weight(1.3f))
            Spacer(Modifier.width(8.dp))
            Field(holdShares, { holdShares = it.filter { c -> c.isDigit() || c == '.' } }, "Shares", Modifier.weight(1f), KeyboardType.Decimal)
            Spacer(Modifier.width(8.dp))
            TextAction("Add", {
                holdShares.toDoubleOrNull()?.takeIf { it > 0 }?.let { onAddHolding(holdSymbol, it); holdSymbol = ""; holdShares = "" }
            })
        }
        Spacer(Modifier.height(16.dp))
        Text("Prices from Yahoo Finance, delayed up to 20 minutes. US holdings are valued in AUD.", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp))
    }
}

@Composable
private fun SymbolRow(symbol: String, quote: Quote?, shares: Double?, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label(symbol), style = MaterialTheme.typography.bodyMedium)
            Text(
                listOfNotNull(
                    shares?.let { "${if (it % 1.0 == 0.0) it.toLong() else it} shares" },
                    quote?.let { "${formatPrice(it.price)} ${it.currency}" },
                ).joinToString(" · ").uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            )
        }
        quote?.let { Text(formatPercent(it.changePercent), style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface)) }
        Spacer(Modifier.width(14.dp))
        Text("✕", style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable(onClick = onRemove).padding(6.dp))
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, type: KeyboardType = KeyboardType.Ascii) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.outlineVariant), maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}