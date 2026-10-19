package com.migrainetracker.data

import com.migrainetracker.bodymap.BodyRegions
import kotlinx.coroutines.flow.Flow

data class ImportResult(val added: Int, val skipped: Int)

class EpisodeRepository(private val dao: EpisodeDao) {

    val episodes: Flow<List<Episode>> = dao.observeAll()

    suspend fun getAll(): List<Episode> = dao.getAll()

    suspend fun get(id: Long): Episode? = dao.getById(id)

    suspend fun save(episode: Episode): Long =
        if (episode.id == 0L) dao.insert(episode) else { dao.update(episode); episode.id }

    suspend fun delete(episode: Episode) = dao.delete(episode)

    suspend fun deleteAll() = dao.deleteAll()

    /**
     * Imports episodes from a backup. With [replace] all existing data is removed first;
     * otherwise episodes are merged and exact duplicates (same type and start time) are skipped.
     */
    suspend fun import(episodes: List<Episode>, replace: Boolean): ImportResult {
        val fresh = episodes.map { it.copy(id = 0, locations = BodyRegions.upgradeIds(it.locations)) }
        if (replace) {
            dao.replaceAll(fresh)
            return ImportResult(added = fresh.size, skipped = 0)
        }
        val existing = dao.getAll().map { it.type to it.startTime }.toMutableSet()
        val toAdd = fresh.filter { existing.add(it.type to it.startTime) }
        dao.insertAll(toAdd)
        return ImportResult(added = toAdd.size, skipped = fresh.size - toAdd.size)
    }
}
