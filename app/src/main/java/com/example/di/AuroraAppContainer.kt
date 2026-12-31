package com.example.di

import android.content.Context
import com.example.assistant.AuroraCapabilityRegistry
import com.example.assistant.ActionWeaveAgencyCoordinator
import com.example.assistant.DeviceActionController
import com.example.data.agents.AgencyAgentSyncService
import com.example.data.agents.JarvisAgencyDirector
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAuroraAiRepository
import com.example.data.engines.AuroraEngineSuite
import com.example.data.mcp.AuroraMcpClient
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.realtime.RealTimeCardDataRepository
import com.example.data.remote.FirestoreAuroraRepository
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository

class AuroraAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val weatherRepository: WeatherRepository by lazy { WeatherRepository() }
    val searchAndMapRepository: RealSearchAndMapRepository by lazy { RealSearchAndMapRepository() }
    val realTimeCardDataRepository: RealTimeCardDataRepository by lazy {
        RealTimeCardDataRepository(weatherRepository, searchAndMapRepository)
    }
    val deviceActionController: DeviceActionController by lazy {
        DeviceActionController(appContext)
    }
    val mcpClient: AuroraMcpClient by lazy {
        AuroraMcpClient(
            context = appContext,
            weatherRepository = weatherRepository,
            searchAndMapRepository = searchAndMapRepository,
            realTimeCardDataRepository = realTimeCardDataRepository,
            deviceActionController = deviceActionController
        )
    }
    val capabilityRegistry: AuroraCapabilityRegistry by lazy {
        AuroraCapabilityRegistry(appContext, mcpClient)
    }
    val aiRepository: AiRepository by lazy {
        FirebaseAuroraAiRepository(searchAndMapRepository, realTimeCardDataRepository, mcpClient, appContext = appContext, capabilityRegistry = capabilityRegistry)
    }
    val firestoreRepository: FirestoreAuroraRepository by lazy {
        FirestoreAuroraRepository(appContext)
    }
    val agencyAgentSyncService: AgencyAgentSyncService by lazy {
        AgencyAgentSyncService()
    }
    val jarvisAgencyDirector: JarvisAgencyDirector by lazy {
        JarvisAgencyDirector()
    }
    val actionWeaveAgencyCoordinator: ActionWeaveAgencyCoordinator by lazy {
        ActionWeaveAgencyCoordinator(jarvisAgencyDirector)
    }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }
    val engineSuite: AuroraEngineSuite by lazy {
        AuroraEngineSuite(appContext, aiRepository, weatherRepository, searchAndMapRepository, realTimeCardDataRepository, deviceActionController)
    }

    companion object {
        @Volatile
        private var instance: AuroraAppContainer? = null

        fun getInstance(context: Context): AuroraAppContainer =
            instance ?: synchronized(this) {
                instance ?: AuroraAppContainer(context.applicationContext).also { instance = it }
            }
    }
}
