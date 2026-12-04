package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoveContactUseCaseTest {
    private val contactStore = MemoryContactStore()
    private val contactListFlow = MutableStateFlow(emptyList<Contact>())

    @Test
    fun `a removed contact is forgotten and the list published`() {
        val marie = contactStore.add("Marie", "+33600000001", null)
        val paul = contactStore.add("Paul", "+33600000002", null)

        RemoveContactUseCase(contactStore, contactListFlow).remove(marie)

        assertEquals(listOf(paul), contactStore.list())
        assertEquals(listOf(paul), contactListFlow.value)
    }
}
