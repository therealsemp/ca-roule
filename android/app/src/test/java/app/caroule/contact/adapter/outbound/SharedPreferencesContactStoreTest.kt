package app.caroule.contact.adapter.outbound

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesContactStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `no contact at first`() {
        assertEquals(emptyList<Any>(), SharedPreferencesContactStore(context).list())
    }

    @Test
    fun `contacts are kept in the order they were added, with a copy of their photo`() {
        val marie = SharedPreferencesContactStore(context).add("Marie Dupont", "+33600000001", byteArrayOf(1, 2, 3))
        val paul = SharedPreferencesContactStore(context).add("Paul", "+33600000002", null)

        assertEquals(listOf(marie, paul), SharedPreferencesContactStore(context).list())
        assertArrayEquals(byteArrayOf(1, 2, 3), File(marie.photoPath!!).readBytes())
        assertNull(paul.photoPath)
    }

    @Test
    fun `removing a contact also deletes its photo`() {
        val marie = SharedPreferencesContactStore(context).add("Marie", "+33600000001", byteArrayOf(1))
        val paul = SharedPreferencesContactStore(context).add("Paul", "+33600000002", null)

        SharedPreferencesContactStore(context).remove(marie.id)

        assertEquals(listOf(paul), SharedPreferencesContactStore(context).list())
        assertFalse(File(marie.photoPath!!).exists())
    }
}
