package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.engine.ByoApiClient
import com.example.engine.LocalInferenceBridge
import com.example.engine.MeetingProcessor
import com.example.engine.MeetingSummaryEngine
import com.example.engine.ModelDownloadManager
import com.example.engine.RecruitmentIntelligenceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val repository: RecruitTapeRepository = RecruitTapeRepository(database)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val localBridge: LocalInferenceBridge = LocalInferenceBridge()
    val byoApiClient: ByoApiClient = ByoApiClient()
    val modelDownloadManager: ModelDownloadManager =
        ModelDownloadManager(application, repository, settingsRepository)
    val meetingProcessor: MeetingProcessor = MeetingProcessor(
        context = application,
        repository = repository,
        settingsRepository = settingsRepository,
        localBridge = localBridge,
        byoApiClient = byoApiClient,
        downloadManager = modelDownloadManager
    )
    val meetingSummaryEngine: MeetingSummaryEngine = MeetingSummaryEngine(
        repository = repository,
        settingsRepository = settingsRepository,
        localBridge = localBridge,
        byoApiClient = byoApiClient
    )
    val recruitmentEngine: RecruitmentIntelligenceEngine = RecruitmentIntelligenceEngine(
        repository = repository,
        settingsRepository = settingsRepository,
        localBridge = localBridge,
        byoApiClient = byoApiClient
    )
}

class RecruitTapeApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureModelCatalogSeeded()
            container.repository.ensureSummaryTemplatesSeeded()
        }
    }
}
