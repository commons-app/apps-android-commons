package fr.free.nrw.commons.category

import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.db.InMemoryDatabaseTest
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Date

class CategoryRoomDaoTest : InMemoryDatabaseTest() {
    private val dao by lazy { roomDatabase.categoryRoomDao() }

    @Before
    fun setUp() {
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.setSingleSchedulerHandler { Schedulers.trampoline() }
    }

    @After
    fun tearDown() {
        RxJavaPlugins.reset()
    }

    @Test
    fun `recentCategories returns the newest first up to the limit`() {
        dao.insert(CategoryRoomEntity(name = "old", lastUsed = Date(1)))
        dao.insert(CategoryRoomEntity(name = "new", description = "d", thumbnail = "t", lastUsed = Date(3)))
        dao.insert(CategoryRoomEntity(name = "middle", lastUsed = Date(2)))

        dao
            .recentCategories(2)
            .test()
            .await()
            .assertValue(listOf(CategoryItem("new", "d", "t", false), CategoryItem("middle", null, null, false)))
    }

    @Test
    fun `find returns null for an unknown category`() {
        assertNull(dao.find("unknown"))
    }

    @Test
    fun `save replaces the row with the same name`() {
        dao.insert(CategoryRoomEntity(name = "cat", timesUsed = 2))

        dao.save(Category(null, "cat", "desc", "thumb", Date(5), 3))

        val saved = dao.findEntity("cat")!!
        assertEquals(3, saved.timesUsed)
        assertEquals("desc", saved.description)
        assertEquals(1, dao.getAll(10).blockingGet().size)
    }

    @Test
    fun `updateCategoryCount increments the stored count of a used category`() {
        dao.insert(CategoryRoomEntity(name = "cat", timesUsed = 12, lastUsed = Date(1)))

        CategoriesModel(mock(), dao, mock()).updateCategoryCount(CategoryItem("cat", null, null, true))

        assertEquals(13, dao.findEntity("cat")!!.timesUsed)
        assertEquals(1, dao.getAll(10).blockingGet().size)
    }

    @Test
    fun `updateCategoryCount stores a new category with count one`() {
        CategoriesModel(mock(), dao, mock()).updateCategoryCount(CategoryItem("new", "desc", "thumb", true))

        val saved = dao.findEntity("new")!!
        assertEquals(1, saved.timesUsed)
        assertEquals("desc", saved.description)
        assertEquals("thumb", saved.thumbnail)
    }
}
