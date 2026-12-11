package fr.free.nrw.commons.recentlanguages

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.reactivex.Completable
import io.reactivex.Single

@Dao
abstract class RecentLanguagesRoomDao {
    @Query("SELECT * FROM recent_languages ORDER BY rowid DESC")
    abstract fun getAll(): Single<List<RecentLanguageRoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insert(language: RecentLanguageRoomEntity): Completable

    @Query("DELETE FROM recent_languages WHERE language_code = :languageCode")
    abstract fun deleteRecentLanguage(languageCode: String): Completable

    @Query("SELECT EXISTS (SELECT 1 FROM recent_languages WHERE language_code = :languageCode)")
    abstract fun findRecentLanguage(languageCode: String): Single<Boolean>

    fun getRecentLanguages(): Single<List<Language>> =
        getAll().map { entities -> entities.map { Language(it.languageName, it.languageCode) } }

    /**
     * REPLACE deletes the old row before inserting, so a language used again moves to the top.
     */
    fun addRecentLanguage(language: Language): Completable =
        insert(RecentLanguageRoomEntity(language.languageName, language.languageCode))
}
