package com.tactplan.app

import android.app.Application
import android.content.Context
import com.tactplan.modules.database.ProjectRepository
import com.tactplan.modules.database.RoomProjectRepository
import com.tactplan.modules.database.SettingsRepository
import com.tactplan.modules.database.TactPlanDatabase
import com.tactplan.modules.drive.GoogleDriveAuthManager
import com.tactplan.modules.export.ProjectExporter
import com.tactplan.modules.project.ProjectUseCases
import org.maplibre.android.MapLibre

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: TactPlanDatabase by lazy { TactPlanDatabase.getInstance(appContext) }
    val projectRepository: ProjectRepository by lazy { RoomProjectRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val projectExporter: ProjectExporter by lazy { ProjectExporter(appContext) }
    val driveAuthManager: GoogleDriveAuthManager by lazy { GoogleDriveAuthManager(appContext) }
    val projectUseCases: ProjectUseCases by lazy {
        ProjectUseCases(
            context = appContext,
            repository = projectRepository,
            exporter = projectExporter
        )
    }
}

class TactPlanApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        container = AppContainer(this)
    }
}
