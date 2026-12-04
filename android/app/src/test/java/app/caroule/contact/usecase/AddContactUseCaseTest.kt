package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class AddContactUseCaseTest {
    private val contactStore = MemoryContactStore()
    private val contactListFlow = MutableStateFlow(emptyList<Contact>())
    private val addContactUseCase = AddContactUseCase(contactStore, contactListFlow)

    @Test
    fun `an added contact is kept and published`() {
        val marie = addContactUseCase.add("Marie", "+33600000001", null)
        assertEquals(listOf(marie), contactStore.list())
        assertEquals(listOf(marie), contactListFlow.value)
    }

    @Test
    fun `a number already in the list, however written, is not added twice`() {
        val marie = addContactUseCase.add("Marie", "+33 6 00 00 00 01", null)
        assertEquals(marie, addContactUseCase.add("Marie Dupont", "+336-00-00-00-01", null))
        assertEquals(listOf(marie), contactListFlow.value)
    }
}
