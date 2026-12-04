package com.noor.launcher.core.search.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A phone number as saved, and its digits alone for matching what is typed. */
data class ContactNumber(val number: String, val digits: String)

/**
 * A contact as search needs it. [names] are normalised: the display name, the name in the other
 * order (family name first) and nicknames. [numbers] start with the one the user made default.
 */
data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val names: List<String>,
    val numbers: List<ContactNumber>,
    val photo: String?,
    val starred: Boolean,
)

/** The phone's contacts, read only once the user has allowed it, and never sent anywhere. */
interface ContactsDirectory {
    /** Whether the user has allowed NOOR to read contacts. Checking never asks. */
    fun canRead(): Boolean

    /** Every contact that has a name, in the phone's contact order; empty without the permission. */
    suspend fun contacts(): List<Contact>

    /** Forgets what was read and stops watching for changes. */
    fun forget()
}

@Singleton
class AndroidContactsDirectory @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ContactsDirectory {

    private val resolver = context.contentResolver
    private val mutex = Mutex()

    @Volatile private var cached: List<Contact>? = null

    /** Bumped on every change and on [forget], so a read that either overtook is not kept. */
    @Volatile private var generation = 0

    /** Guarded by `this`: [watch] runs on a background thread, [forget] on the main one. */
    private var observing = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            generation++
            cached = null
        }
    }

    override fun canRead(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override suspend fun contacts(): List<Contact> {
        if (!canRead()) return emptyList()
        cached?.let { return it }
        return withContext(io) {
            mutex.withLock {
                cached?.let { return@withLock it }
                watch()
                val readAt = generation
                val read = read()
                if (generation == readAt) cached = read
                read
            }
        }
    }

    override fun forget() {
        generation++
        cached = null
        synchronized(this) {
            if (observing) {
                resolver.unregisterContentObserver(observer)
                observing = false
            }
        }
    }

    private fun watch() = synchronized(this) {
        if (!observing) {
            observing = try {
                resolver.registerContentObserver(Contacts.CONTENT_URI, true, observer)
                true
            } catch (e: SecurityException) {
                false
            }
        }
    }

    private fun read(): List<Contact> {
        val numbers = HashMap<Long, MutableList<Pair<ContactNumber, Boolean>>>()
        val seenNumbers = HashMap<Long, MutableSet<String>>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.IS_SUPER_PRIMARY),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.long(Phone.CONTACT_ID)
                val number = c.string(Phone.NUMBER)?.trim().orEmpty()
                val digits = digitsOf(number)
                if (digits.isEmpty()) continue
                // One number saved twice in two formats is listed once.
                val identity = c.string(Phone.NORMALIZED_NUMBER)?.let(::digitsOf)?.ifEmpty { null } ?: digits
                if (!seenNumbers.getOrPut(id) { HashSet() }.add(identity)) continue
                numbers.getOrPut(id) { ArrayList() } += ContactNumber(number, digits) to (c.int(Phone.IS_SUPER_PRIMARY) != 0)
            }
        }
        val nicknames = HashMap<Long, MutableList<String>>()
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.CONTACT_ID, Nickname.NAME),
            "${Data.MIMETYPE} = ?", arrayOf(Nickname.CONTENT_ITEM_TYPE), null,
        )?.use { c ->
            while (c.moveToNext()) {
                val nickname = c.string(Nickname.NAME)?.trim().orEmpty()
                if (nickname.isNotEmpty()) nicknames.getOrPut(c.long(Data.CONTACT_ID)) { ArrayList() } += nickname
            }
        }
        val contacts = ArrayList<Contact>()
        resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(
                Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.DISPLAY_NAME_ALTERNATIVE,
                Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED,
            ),
            null, null, Contacts.SORT_KEY_PRIMARY,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.string(Contacts.DISPLAY_NAME_PRIMARY)?.trim().orEmpty()
                val lookupKey = c.string(Contacts.LOOKUP_KEY)
                if (name.isEmpty() || lookupKey.isNullOrEmpty()) continue
                val id = c.long(Contacts._ID)
                val names = (listOf(name) + listOfNotNull(c.string(Contacts.DISPLAY_NAME_ALTERNATIVE)) + nicknames[id].orEmpty())
                    .map(ArabicText::normalize).filter { it.isNotEmpty() }.distinct()
                contacts += Contact(
                    id = id,
                    lookupKey = lookupKey,
                    name = name,
                    names = names,
                    numbers = numbers[id].orEmpty().sortedByDescending { it.second }.map { it.first },
                    photo = c.string(Contacts.PHOTO_THUMBNAIL_URI),
                    starred = c.int(Contacts.STARRED) != 0,
                )
            }
        }
        return contacts
    }

    private fun Cursor.string(column: String): String? = getColumnIndex(column).takeIf { it >= 0 }?.let(::getString)
    private fun Cursor.long(column: String): Long = getColumnIndex(column).takeIf { it >= 0 }?.let(::getLong) ?: 0L
    private fun Cursor.int(column: String): Int = getColumnIndex(column).takeIf { it >= 0 }?.let(::getInt) ?: 0

    internal companion object {
        /** The number's digits alone, Arabic-Indic digits included: "+٢٠ 100-12" is "2010012". */
        fun digitsOf(number: String): String = ArabicText.normalize(number).filter { it in '0'..'9' }
    }
}
