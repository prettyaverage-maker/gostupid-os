package com.gostupid.launcher.contacts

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.MobileStackShell
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.InnerBack
import com.gostupid.launcher.ui.SearchField
import com.gostupid.launcher.ui.Notice
import com.gostupid.launcher.ui.PillButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contacts list with detail and add screens. Used on its own and as the Phone app's CONTACTS tab. */
@Composable
fun ContactsBrowser(onCall: (String) -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val repo = remember { ContactsRepository(context) }
    var version by remember { mutableIntStateOf(0) }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Contact?>(null) }
    var adding by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Contact?>(null) }
    LaunchedEffect(version) { contacts = withContext(Dispatchers.IO) { repo.all() } }

    InnerBack(open != null || adding) { open = null; adding = false }

    when {
        adding -> {
            MobileStackShell(
                title = "New contact",
                onBack = { adding = false },
                content = {
                    AddContactForm(onSave = { name, number ->
                        if (repo.add(name, number)) Notice.show("Saved $name") else Notice.show("Couldn't save the contact")
                        adding = false
                        version++
                    })
                },
            )
        }
        open != null -> {
            val c = open!!
            MobileStackShell(
                title = c.name,
                onBack = { open = null },
                content = {
                    ContactDetail(c, onCall, onMessage, onDelete = {
                        if (repo.delete(c.id)) Notice.show("Deleted ${c.name}")
                        open = null
                        version++
                    })
                },
            )
        }
        else -> MobileBlankShell(
            content = {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                        ContactList(ContactsRepository.filter(contacts, query), query, { query = it }, { c ->
                            // Tapping a name asks what to do; contacts with no number go straight to their card.
                            if (c.numbers.isEmpty()) open = c else asking = c
                        }, { adding = true })
                    }
                    asking?.let { c ->
                        val number = c.numbers.first().number
                        com.gostupid.launcher.ui.ContactActionSheet(
                            name = c.name, number = number,
                            onCall = { onCall(number) }, onMessage = { onMessage(number) },
                            onDismiss = { asking = null }, onView = { open = c },
                        )
                    }
                }
            },
        )
    }
}

@Composable
fun ContactList(contacts: List<Contact>, query: String, onQuery: (String) -> Unit, onOpen: (Contact) -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(query, onQuery, "Search contacts", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111)).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, "New contact", tint = MaterialTheme.colorScheme.onSurface) }
        }
        if (contacts.isEmpty()) {
            Text(if (query.isBlank()) "No contacts yet. Tap + to add one." else "No matches", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 24.dp))
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            var last: Char? = null
            contacts.forEach { c ->
                if (c.initial != last && query.isBlank()) {
                    last = c.initial
                    item(key = "h${c.initial}") {
                        Text(c.initial.toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    }
                }
                item(key = c.id) {
                    Text(
                        c.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ContactDetail(contact: Contact, onCall: (String) -> Unit, onMessage: (String) -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 12.dp)) {
        Text(contact.name, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp))
        Spacer(Modifier.height(24.dp))
        contact.numbers.forEach { n ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { onCall(n.number) }) {
                    Text(n.number, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp))
                    Text(n.label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
                }
                Icon(Icons.AutoMirrored.Filled.Message, "Message", tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clickable { onMessage(n.number) }.padding(10.dp).size(22.dp))
                Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clickable { onCall(n.number) }.padding(10.dp).size(22.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            if (confirm) "TAP AGAIN TO DELETE ${contact.name.uppercase()}" else "DELETE CONTACT",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = if (confirm) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.clickable { if (confirm) onDelete() else confirm = true }.padding(vertical = 16.dp),
        )
    }
}

@Composable
fun AddContactForm(onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Labelled("Name", name, { name = it }, KeyboardType.Text, KeyboardCapitalization.Words)
        Labelled("Phone number", number, { number = it }, KeyboardType.Phone, KeyboardCapitalization.None)
        Spacer(Modifier.height(8.dp))
        PillButton("Save", null, { if (name.isNotBlank() && number.isNotBlank()) onSave(name, number) }, filled = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Labelled(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType, caps: KeyboardCapitalization) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111)).padding(14.dp)) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = caps),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}