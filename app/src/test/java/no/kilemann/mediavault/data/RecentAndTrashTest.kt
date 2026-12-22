package no.kilemann.mediavault.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentAndTrashTest {

    private fun e(key: String, time: Long = 1) = RecentEntry(key, "$key.pdf", "application/pdf", "PDF", 10, "local", path = "/x/$key", time = time)

    @Test fun jsonRoundTrip() {
        val list = listOf(
            e("a"),
            RecentEntry("net:s1:Doc\\b.pdf", "b.pdf", "application/pdf", "PDF", 99, "net", shareId = "s1", remotePath = "Doc\\b.pdf", time = 5),
        )
        assertEquals(list, RecentEntry.listFromJson(RecentEntry.listToJson(list)))
    }

    @Test fun badJsonGivesEmptyList() {
        assertEquals(emptyList<RecentEntry>(), RecentEntry.listFromJson("ikke json"))
        assertEquals(emptyList<RecentEntry>(), RecentEntry.listFromJson(null))
    }

    @Test fun addPutsNewestFirstWithoutDuplicatesAndCaps() {
        var list = emptyList<RecentEntry>()
        for (k in listOf("a", "b", "c")) list = RecentEntry.addTo(list, e(k), 3)
        list = RecentEntry.addTo(list, e("a", 9), 3)
        assertEquals(listOf("a", "c", "b"), list.map { it.key })
        list = RecentEntry.addTo(list, e("d"), 3)
        assertEquals(listOf("d", "a", "c"), list.map { it.key })
    }

    @Test fun unknownKindFallsBackToOther() {
        assertEquals(FileKind.OTHER, e("a").copy(kind = "NOE_RART").fileKind)
        assertEquals(FileKind.PDF, e("a").fileKind)
    }

    @Test fun trashedNameIsStripped() {
        assertEquals("IMG_1234.jpg", TrashRepo.displayName(".trashed-1735000000-IMG_1234.jpg"))
        assertEquals("vanlig.pdf", TrashRepo.displayName("vanlig.pdf"))
        assertEquals(".trashed-x.pdf", TrashRepo.displayName(".trashed-x.pdf"))
    }
}
