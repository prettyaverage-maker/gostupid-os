package com.gostupid.launcher.contacts

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.telephony.PhoneNumberUtils
import java.util.Locale

data class PhoneNumber(val number: String, val label: String)

data class Contact(val id: Long, val name: String, val numbers: List<PhoneNumber>, val starred: Boolean = false) {
    val initial: Char get() = name.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'
}

/** Read/write access to the phone's address book. Every call is safe without permission: it just returns nothing. */
class ContactsRepository(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    private fun can(permission: String) = app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun all(): List<Contact> {
        if (!can(Manifest.permission.READ_CONTACTS)) return emptyList()
        val byId = linkedMapOf<Long, Contact>()
        runCatching {
            resolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.STARRED),
                null, null, "${Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1) ?: continue
                    val number = c.getString(2) ?: continue
                    val label = Phone.getTypeLabel(app.resources, c.getInt(3), c.getString(4)).toString()
                    val existing = byId[id]
                    if (existing == null) {
                        byId[id] = Contact(id, name, listOf(PhoneNumber(number, label)), c.getInt(5) == 1)
                    } else if (existing.numbers.none { same(it.number, number) }) {
                        byId[id] = existing.copy(numbers = existing.numbers + PhoneNumber(number, label))
                    }
                }
            }
        }
        return byId.values.toList()
    }

    /** Name for a phone number, or null if it isn't in the address book. */
    fun nameFor(number: String): String? {
        if (number.isBlank() || !can(Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            resolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    /** What the address book calls a number ("Mobile", "Work"), or null if it isn't in it or has no kind. */
    fun labelFor(number: String): String? {
        if (number.isBlank() || !can(Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            resolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup.TYPE, ContactsContract.PhoneLookup.LABEL), null, null, null,
            )?.use { c ->
                // A kind that was never set, or "custom" with no words, is not a kind.
                if (!c.moveToFirst() || c.isNull(0) || (c.getInt(0) == Phone.TYPE_CUSTOM && c.getString(1).isNullOrBlank())) null
                else Phone.getTypeLabel(app.resources, c.getInt(0), c.getString(1)).toString()
            }
        }.getOrNull()?.ifBlank { null }
    }

    fun add(name: String, number: String): Boolean {
        if (!can(Manifest.permission.WRITE_CONTACTS)) return false
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name.trim())
                .build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                .withValue(Phone.NUMBER, number.trim())
                .withValue(Phone.TYPE, Phone.TYPE_MOBILE)
                .build(),
        )
        return runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops); true }.getOrDefault(false)
    }

    fun delete(id: Long): Boolean {
        if (!can(Manifest.permission.WRITE_CONTACTS)) return false
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id.toString())
        return runCatching { resolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    companion object {
        fun same(a: String, b: String) = PhoneNumberUtils.areSamePhoneNumber(a, b, Locale.getDefault().country.ifBlank { "AU" })

        /** Contacts whose name or number contains [query]. */
        fun filter(contacts: List<Contact>, query: String): List<Contact> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return contacts
            val digits = q.filter { it.isDigit() }
            return contacts.filter { c ->
                c.name.lowercase().contains(q) || (digits.isNotEmpty() && c.numbers.any { it.number.filter(Char::isDigit).contains(digits) })
            }
        }
    }
}
