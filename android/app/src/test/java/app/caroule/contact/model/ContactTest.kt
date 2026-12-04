package app.caroule.contact.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactTest {
    @Test
    fun `the face shows the first word of the name`() {
        assertEquals("Marie", Contact("1", " Marie Dupont", "+33", null).firstName)
        assertEquals("Paul", Contact("1", "Paul", "+33", null).firstName)
    }
}
