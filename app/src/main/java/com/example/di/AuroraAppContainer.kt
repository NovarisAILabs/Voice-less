package com.example.di

import android.content.Context
import com.example.assistant.DeviceActionController
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAuroraAiRepository
import com.example.data.engines.AuroraEngineSuite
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
    val aiRepository: AiRepository by lazy {
        FirebaseAuroraAiRepository(searchAndMapRepository, realTimeCardDataRepository)
    }
    val firestoreRepository: FirestoreAuroraRepository by lazy {
        FirestoreAuroraRepository(appContext)
    }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }
    val engineSuite: AuroraEngineSuite by lazy {
        AuroraEngineSuite(appContext, aiRepository, weatherRepository, searchAndMapRepository, realTimeCardDataRepository, deviceActionController)
    }
}
