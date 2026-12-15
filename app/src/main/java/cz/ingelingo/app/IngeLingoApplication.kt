package cz.ingelingo.app

import android.app.Application
import cz.ingelingo.app.data.content.CourseContentRepository
import cz.ingelingo.app.data.local.IngeLingoDatabase
import cz.ingelingo.app.data.local.UserSettingsRepository
import cz.ingelingo.app.data.remote.FeedbackAndJudgeClient
import cz.ingelingo.app.data.repository.ProgressRepository
import cz.ingelingo.app.domain.AppErrorLogger
import cz.ingelingo.app.update.GitHubUpdateClient

/** Simple application-scoped dependency container. */
class AppContainer(application: Application) {
    val database: IngeLingoDatabase by lazy { IngeLingoDatabase.create(application) }
    val contentRepository: CourseContentRepository by lazy { CourseContentRepository(application) }
    val settingsRepository: UserSettingsRepository by lazy { UserSettingsRepository(application) }
    val progressRepository: ProgressRepository by lazy {
        ProgressRepository(
            progressDao = database.progressDao(),
            mistakeDao = database.mistakeDao(),
            bivakDao = database.bivakDao(),
            feedbackDao = database.feedbackDao(),
            exerciseHistoryDao = database.exerciseHistoryDao()
        )
    }
    val updateClient: GitHubUpdateClient by lazy { GitHubUpdateClient() }
    val feedbackClient: FeedbackAndJudgeClient by lazy { FeedbackAndJudgeClient() }
}

class IngeLingoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppErrorLogger.installCrashHandler(this)
        container = AppContainer(this)
    }
}
