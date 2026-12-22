package com.example.data

import com.example.model.ParseImportResult
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.SelectorGroup
import com.example.model.TotpProfile
import com.example.parser.DefaultPresets
import com.example.parser.ProxyParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ClashRepository(
    private val nodeDao: ProxyNodeDao,
    private val selectorDao: SelectorGroupDao,
    private val totpDao: TotpProfileDao,
    private val settingsDao: ProfileSettingsDao
) {
    val nodes: Flow<List<ProxyNode>> = nodeDao.observeAll().map { list -> list.map { it.toDomain() } }

    val selectors: Flow<List<SelectorGroup>> =
        selectorDao.observeAll().map { list -> list.map { it.toDomain() } }

    val totpProfiles: Flow<List<TotpProfile>> =
        totpDao.observeAll().map { list -> list.map { it.toDomain() } }

    val settings: Flow<ProfileSettings> =
        settingsDao.observe().map { entity -> entity?.toDomain() ?: ProfileSettings() }

    suspend fun ensureDefaultsSeeded() {
        if (selectorDao.count() == 0) {
            selectorDao.insertAll(DefaultPresets.builtInSelectors.map { it.toEntity() })
        }
    }

    suspend fun resetSelectorsToDefault() {
        selectorDao.deleteAll()
        selectorDao.insertAll(DefaultPresets.builtInSelectors.map { it.toEntity() })
    }

    suspend fun importRawText(rawText: String): ParseImportResult {
        val result = ProxyParser.parseInput(rawText)
        if (result.nodes.isNotEmpty()) {
            nodeDao.insertAll(result.nodes.map { it.toEntity() })
        }
        return result
    }

    suspend fun loadDemoSnippet(): ParseImportResult {
        return importRawText(DefaultPresets.DEMO_IMPORT_SNIPPET)
    }

    suspend fun updateNode(node: ProxyNode) = nodeDao.update(node.toEntity())

    suspend fun setAllNodesSelected(selected: Boolean) = nodeDao.setAllSelected(selected)

    suspend fun deleteNode(id: Long) = nodeDao.deleteById(id)

    suspend fun clearAllNodes() = nodeDao.deleteAll()

    suspend fun saveSelector(group: SelectorGroup) {
        if (group.id == 0L) selectorDao.insert(group.toEntity()) else selectorDao.update(group.toEntity())
    }

    suspend fun deleteCustomSelector(id: Long) = selectorDao.deleteCustomById(id)

    suspend fun addTotpProfile(profile: TotpProfile) = totpDao.insert(profile.toEntity())

    suspend fun deleteTotpProfile(id: Long) = totpDao.deleteById(id)

    suspend fun saveSettings(settings: ProfileSettings) = settingsDao.upsert(settings.toEntity())
}
