package com.noor.launcher.core.search.contacts

import android.content.Intent
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.BidiText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.search.SearchAction
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactsProviderTest {

    private class FakeDirectory(var contacts: List<Contact>, var allowed: Boolean = true) : ContactsDirectory {
        var reads = 0
        var forgotten = 0
        override fun canRead() = allowed
        override suspend fun contacts(): List<Contact> {
            reads++
            return if (allowed) contacts else emptyList()
        }
        override fun forget() {
            forgotten++
        }
    }

    private var nextId = 1L

    private fun contact(name: String, vararg numbers: String, nickname: String? = null, starred: Boolean = false) = Contact(
        id = nextId,
        lookupKey = "key${nextId++}",
        name = name,
        names = listOfNotNull(name, nickname).map(ArabicText::normalize),
        numbers = numbers.map { ContactNumber(it, AndroidContactsDirectory.digitsOf(it)) },
        photo = null,
        starred = starred,
    )

    private val mohamed = contact("محمد", "+20 100 123 4567")
    private val mohamedAli = contact("محمد علي", "0100 555 1234")
    private val ahmedMohamed = contact("أحمد محمد", "0122 000 1111")
    private val mohamedStar = contact("محمد سعيد", "0111 222 3333", starred = true)
    private val abuOmar = contact("خالد", nickname = "أبو عمر")
    private val sara = contact("Sara Ali")

    private val directory = FakeDirectory(listOf(mohamed, mohamedAli, ahmedMohamed, mohamedStar, abuOmar, sara))
    private val provider = ContactsProvider(directory)

    private suspend fun titles(query: String) = provider.search(SearchQuery(query)).map { it.title }

    @Test
    fun `names rank like every other source, and among equals favourites come first`() = runTest {
        val results = provider.search(SearchQuery("محمد"))
        assertThat(results.map { it.title }).containsExactly("محمد", "محمد سعيد", "محمد علي", "أحمد محمد").inOrder()
        assertThat(results.map { it.rank })
            .containsExactly(MatchRank.EXACT, MatchRank.PREFIX, MatchRank.PREFIX, MatchRank.WORD_PREFIX).inOrder()
        // Spelling variants and nicknames find the same people.
        assertThat(titles("ابو عمر")).containsExactly("خالد")
        assertThat(titles("sara")).containsExactly("Sara Ali")
        assertThat(titles("ali")).containsExactly("Sara Ali")
    }

    @Test
    fun `numbers are found by their digits, typed in either numeral system`() = runTest {
        // "01005551234" starts with 0100; "+201001234567" only contains it.
        assertThat(titles("0100")).containsExactly("محمد علي", "محمد").inOrder()
        assertThat(titles("٠١٠٠")).containsExactly("محمد علي", "محمد").inOrder()
        assertThat(titles("0100 555 1234")).containsExactly("محمد علي")
        // One or two digits are too few to mean a number.
        assertThat(titles("01")).isEmpty()
    }

    @Test
    fun `a row calls through the dialer, messages, and opens the contact`() = runTest {
        val row = provider.search(SearchQuery("0100 555")).single()
        assertThat(row.glyph).isEqualTo(SearchGlyph.CONTACT)
        assertThat(row.subtitle).isEqualTo(BidiText.ltr("0100 555 1234"))
        val open = (row.target as SearchTarget.Activity).intent
        assertThat(open.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(open.data.toString()).contains("lookup/${mohamedAli.lookupKey}")
        val (call, message) = row.actions
        assertThat(call.kind).isEqualTo(SearchAction.Kind.CALL)
        // ACTION_DIAL only fills in the number: nothing is called until the user presses call.
        assertThat((call.target as SearchTarget.Activity).intent.action).isEqualTo(Intent.ACTION_DIAL)
        assertThat((call.target as SearchTarget.Activity).intent.data.toString()).isEqualTo("tel:0100%20555%201234")
        assertThat(message.kind).isEqualTo(SearchAction.Kind.MESSAGE)
        assertThat((message.target as SearchTarget.Activity).intent.action).isEqualTo(Intent.ACTION_SENDTO)
        assertThat((message.target as SearchTarget.Activity).intent.data?.scheme).isEqualTo("smsto")

        // A contact without a number offers no buttons that could not work.
        val noNumber = provider.search(SearchQuery("خالد")).single()
        assertThat(noNumber.actions).isEmpty()
        assertThat(noNumber.subtitle).isNull()
    }

    @Test
    fun `without the permission nothing is read, and turning the source off forgets the contacts`() = runTest {
        directory.allowed = false
        assertThat(provider.search(SearchQuery("محمد"))).isEmpty()
        assertThat(directory.reads).isEqualTo(0)

        provider.release()
        assertThat(directory.forgotten).isEqualTo(1)
    }
}
