package com.noor.launcher.core.search.contacts

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidContactsDirectoryTest {

    /** Stands in for the phone's contacts provider: rows per table, and a count of reads. */
    class FakeContactsProvider : ContentProvider() {
        val contacts = mutableListOf<Map<String, Any?>>()
        val phones = mutableListOf<Map<String, Any?>>()
        val data = mutableListOf<Map<String, Any?>>()
        var queries = 0

        /** Runs as a table is read, to stand for something happening meanwhile on another thread. */
        var whileReading: ((Uri) -> Unit)? = null

        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
            queries++
            whileReading?.invoke(uri)
            val rows = when (uri) {
                Phone.CONTENT_URI -> phones
                Data.CONTENT_URI -> data.filter { args == null || it[Data.MIMETYPE] == args[0] }
                Contacts.CONTENT_URI -> contacts
                else -> emptyList()
            }
            val columns = projection ?: emptyArray()
            return MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map { row[it] }) } }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val provider = Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
    private val directory = AndroidContactsDirectory(context, Dispatchers.Unconfined)

    private fun addContact(id: Long, name: String?, alternative: String? = null, starred: Boolean = false, photo: String? = null) {
        provider.contacts += mapOf(
            Contacts._ID to id, Contacts.LOOKUP_KEY to "lookup$id", Contacts.DISPLAY_NAME_PRIMARY to name,
            Contacts.DISPLAY_NAME_ALTERNATIVE to alternative, Contacts.PHOTO_THUMBNAIL_URI to photo, Contacts.STARRED to if (starred) 1 else 0,
        )
    }

    private fun addPhone(id: Long, number: String, normalized: String? = null, default: Boolean = false) {
        provider.phones += mapOf(
            Phone.CONTACT_ID to id, Phone.NUMBER to number, Phone.NORMALIZED_NUMBER to normalized, Phone.IS_SUPER_PRIMARY to if (default) 1 else 0,
        )
    }

    private fun allow() = shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)

    @Test
    fun `nothing is read before the user allows it`() = runTest {
        addContact(1, "محمد")
        assertThat(directory.canRead()).isFalse()
        assertThat(directory.contacts()).isEmpty()
        assertThat(provider.queries).isEqualTo(0)
    }

    @Test
    fun `names, nicknames and numbers are read, the default number first and each number once`() = runTest {
        allow()
        addContact(1, "محمد علي", alternative = "علي, محمد", starred = true, photo = "content://com.android.contacts/contacts/1/photo")
        addContact(2, null) // No name: nothing to show or search for.
        addContact(3, "سارة")
        addPhone(1, "0100 555 1234", normalized = "+201005551234")
        addPhone(1, "+20 100 555 1234", normalized = "+201005551234") // The same number again.
        addPhone(1, "٠١٢٢ ٠٠٠ ١١١١", default = true)
        addPhone(1, "   ")
        provider.data += mapOf(Data.CONTACT_ID to 1L, Data.MIMETYPE to Nickname.CONTENT_ITEM_TYPE, Nickname.NAME to "أبو أحمد")

        val contacts = directory.contacts()
        assertThat(contacts.map { it.name }).containsExactly("محمد علي", "سارة").inOrder()
        val first = contacts.first()
        assertThat(first.names).containsExactly("محمد علي", "علي, محمد", "ابو احمد").inOrder()
        assertThat(first.numbers.map { it.number }).containsExactly("٠١٢٢ ٠٠٠ ١١١١", "0100 555 1234").inOrder()
        assertThat(first.numbers.first().digits).isEqualTo("01220001111")
        assertThat(first.starred).isTrue()
        assertThat(first.photo).isEqualTo("content://com.android.contacts/contacts/1/photo")
        assertThat(contacts.last().numbers).isEmpty()
    }

    @Test
    fun `contacts are read once, again after they change, and forgotten when search lets go`() = runTest {
        allow()
        addContact(1, "محمد")
        assertThat(directory.contacts().map { it.name }).containsExactly("محمد")
        val reads = provider.queries
        directory.contacts()
        assertThat(provider.queries).isEqualTo(reads)

        addContact(2, "سارة")
        context.contentResolver.notifyChange(Contacts.CONTENT_URI, null)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(directory.contacts().map { it.name }).containsExactly("محمد", "سارة")

        val before = provider.queries
        directory.forget()
        directory.contacts()
        assertThat(provider.queries).isGreaterThan(before)
    }

    @Test
    fun `a read that was under way when search let go is not kept`() = runTest {
        allow()
        addContact(1, "محمد")
        // The user turns contacts off while they are being read.
        provider.whileReading = { uri -> if (uri == Contacts.CONTENT_URI) directory.forget() }
        assertThat(directory.contacts().map { it.name }).containsExactly("محمد")
        provider.whileReading = null

        val before = provider.queries
        directory.contacts()
        assertThat(provider.queries).isGreaterThan(before)
    }
}
