package com.tactplan.modules.database.dao

import androidx.room.*
import com.tactplan.modules.database.entities.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query(
        """
        SELECT p.*,
            (SELECT COUNT(*) FROM layers l WHERE l.projectId = p.id) AS layerCount,
            (SELECT COUNT(*) FROM elements e WHERE e.projectId = p.id) AS elementCount
        FROM projects p
        ORDER BY p.updatedAtEpochMs DESC
        """
    )
    fun observeProjectSummaries(): Flow<List<ProjectSummaryRow>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProject(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProject(projectId: String): ProjectEntity?

    @Upsert
    suspend fun upsertProject(project: ProjectEntity)

    @Query("UPDATE projects SET name = :name, updatedAtEpochMs = :updatedAt WHERE id = :projectId")
    suspend fun renameProject(projectId: String, name: String, updatedAt: Long)

    @Query("UPDATE projects SET thumbnailPath = :thumbnailPath, updatedAtEpochMs = :updatedAt WHERE id = :projectId")
    suspend fun updateThumbnail(projectId: String, thumbnailPath: String?, updatedAt: Long)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)
}

@Dao
interface LayerDao {
    @Query("SELECT * FROM layers WHERE projectId = :projectId ORDER BY sortOrder ASC")
    fun observeLayers(projectId: String): Flow<List<LayerEntity>>

    @Query("SELECT * FROM layers WHERE projectId = :projectId ORDER BY sortOrder ASC")
    suspend fun getLayers(projectId: String): List<LayerEntity>

    @Upsert
    suspend fun upsertLayers(layers: List<LayerEntity>)

    @Query("DELETE FROM layers WHERE projectId = :projectId")
    suspend fun deleteLayersForProject(projectId: String)
}

@Dao
interface ElementDao {
    @Query("SELECT * FROM elements WHERE projectId = :projectId ORDER BY createdAtEpochMs ASC")
    fun observeElements(projectId: String): Flow<List<ElementEntity>>

    @Query("SELECT * FROM elements WHERE projectId = :projectId ORDER BY createdAtEpochMs ASC")
    suspend fun getElements(projectId: String): List<ElementEntity>

    @Upsert
    suspend fun upsertElements(elements: List<ElementEntity>)

    @Query("DELETE FROM elements WHERE projectId = :projectId")
    suspend fun deleteElementsForProject(projectId: String)
}

@Dao
interface CustomSymbolDao {
    @Query("SELECT * FROM custom_symbols ORDER BY createdAtEpochMs DESC")
    fun observeCustomSymbols(): Flow<List<CustomSymbolEntity>>

    @Query("SELECT * FROM custom_symbols ORDER BY createdAtEpochMs DESC")
    suspend fun getCustomSymbols(): List<CustomSymbolEntity>

    @Upsert
    suspend fun upsertCustomSymbol(symbol: CustomSymbolEntity)

    @Query("DELETE FROM custom_symbols WHERE id = :symbolId")
    suspend fun deleteCustomSymbol(symbolId: String)
}
