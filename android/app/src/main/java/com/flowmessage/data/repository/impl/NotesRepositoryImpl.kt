package com.flowmessage.data.repository.impl

import com.flowmessage.data.local.NoteDao
import com.flowmessage.data.local.NoteEntity
import com.flowmessage.data.model.Note
import com.flowmessage.data.repository.NotesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotesRepositoryImpl @Inject constructor(
    private val noteDao: NoteDao
) : NotesRepository {

    override fun observeNotes(): Flow<List<Note>> =
        noteDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getNotes(): List<Note> =
        noteDao.getAll().map { it.toDomain() }

    override suspend fun getNoteById(id: String): Note? =
        noteDao.getById(id)?.toDomain()

    override suspend fun upsertNote(note: Note): Note {
        noteDao.upsert(NoteEntity.fromDomain(note))
        return note
    }

    override suspend fun deleteNote(id: String) {
        noteDao.deleteById(id)
    }
}
