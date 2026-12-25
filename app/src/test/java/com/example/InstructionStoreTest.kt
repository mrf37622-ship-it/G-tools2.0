package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.agent.instruction.Instruction
import com.example.agent.instruction.InstructionStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstructionStoreTest {
    @Test fun savesRevisionsAndDeletes() {
        val store = InstructionStore(ApplicationProvider.getApplicationContext<Context>())
        val first = Instruction(name = "n", text = "back")
        store.save(first)
        store.save(first.edited("n", "scroll"))
        assertEquals(listOf("back"), store.all().single().revisions)
        store.delete(first.id)
        assertEquals(0, store.all().size)
    }
}
