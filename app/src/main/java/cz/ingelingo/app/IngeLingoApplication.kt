package cz.ingelingo.app

import android.app.Application
import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.local.IngeLingoDatabase
import cz.ingelingo.app.data.local.UserSettingsRepository
import cz.ingelingo.app.data.repository.ProgressRepository
import cz.ingelingo.app.update.GitHubUpdateClient

/** Simple application-scoped dependency container. */
class AppContainer(application: Application) {
    val database: IngeLingoDatabase by lazy { IngeLingoDatabase.create(application) }
    val contentRepository: CourseContentRepository by lazy { CourseContentRepository(application) }
    val settingsRepository: UserSettingsRepository by lazy { UserSettingsRepository(application) }
    val progressRepository: ProgressRepository by lazy {
        ProgressRepository(
            progressDao = database.progressDao(),
            mistakeDao = database.mistakeDao()
        )
    }
    val updateClient: GitHubUpdateClient by lazy { GitHubUpdateClient() }
}

class IngeLingoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
