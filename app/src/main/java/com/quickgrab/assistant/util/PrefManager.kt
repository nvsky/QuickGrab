package com.quickgrab.assistant.util

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.quickgrab.assistant.model.FilterConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 配置存储管理
 * 使用 DataStore 存储用户配置，比 SharedPreferences 更现代
 */
class PrefManager(private val context: Context) {

    private val Context.dataStore by preferencesDataStore(name = "quickgrab_prefs")

    companion object {
        // 配置项的 Key
        private val KEY_AUTO_GRAB = booleanPreferencesKey("auto_grab_enabled")
        private val KEY_MIN_AMOUNT = doublePreferencesKey("min_order_amount")
        private val KEY_MAX_PICKUP_DISTANCE = doublePreferencesKey("max_pickup_distance")
        private val KEY_MIN_PRICE_PER_KM = doublePreferencesKey("min_price_per_km")
        private val KEY_GRAB_DELAY = longPreferencesKey("grab_delay_ms")
        private val KEY_VIBRATE = booleanPreferencesKey("vibrate_on_success")
        private val KEY_TARGET_PACKAGE = stringPreferencesKey("target_package")
        private val KEY_TARGET_APP_TYPE = stringPreferencesKey("target_app_type")
        private val KEY_TODAY_GRABBED = intPreferencesKey("today_grabbed_count")
        private val KEY_TODAY_DATE = stringPreferencesKey("today_date")

        // TTS 配置
        private val KEY_TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        private val KEY_TTS_SPEAK_NEW_ORDER = booleanPreferencesKey("tts_speak_new_order")
        private val KEY_TTS_SPEAK_SUCCESS = booleanPreferencesKey("tts_speak_success")

        @Volatile
        private var instance: PrefManager? = null

        fun getInstance(context: Context): PrefManager {
            return instance ?: synchronized(this) {
                instance ?: PrefManager(context.applicationContext).also { instance = it }
            }
        }
    }

    /**
     * 获取筛选配置流
     */
    val filterConfig: Flow<FilterConfig> = context.dataStore.data.map { prefs ->
        FilterConfig(
            autoGrabEnabled = prefs[KEY_AUTO_GRAB] ?: true,
            minOrderAmount = prefs[KEY_MIN_AMOUNT] ?: 0.0,
            maxPickupDistance = prefs[KEY_MAX_PICKUP_DISTANCE] ?: 999.0,
            minPricePerKm = prefs[KEY_MIN_PRICE_PER_KM] ?: 0.0,
            grabDelayMs = prefs[KEY_GRAB_DELAY] ?: 100L,
            vibrateOnSuccess = prefs[KEY_VIBRATE] ?: true,
            targetPackageName = prefs[KEY_TARGET_PACKAGE] ?: "",
            targetAppType = prefs[KEY_TARGET_APP_TYPE] ?: "auto",
            ttsEnabled = prefs[KEY_TTS_ENABLED] ?: true,
            ttsSpeakNewOrder = prefs[KEY_TTS_SPEAK_NEW_ORDER] ?: false,
            ttsSpeakSuccess = prefs[KEY_TTS_SPEAK_SUCCESS] ?: true
        )
    }

    /**
     * 保存筛选配置
     */
    suspend fun saveFilterConfig(config: FilterConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_GRAB] = config.autoGrabEnabled
            prefs[KEY_MIN_AMOUNT] = config.minOrderAmount
            prefs[KEY_MAX_PICKUP_DISTANCE] = config.maxPickupDistance
            prefs[KEY_MIN_PRICE_PER_KM] = config.minPricePerKm
            prefs[KEY_GRAB_DELAY] = config.grabDelayMs
            prefs[KEY_VIBRATE] = config.vibrateOnSuccess
            prefs[KEY_TARGET_PACKAGE] = config.targetPackageName
            prefs[KEY_TARGET_APP_TYPE] = config.targetAppType
            prefs[KEY_TTS_ENABLED] = config.ttsEnabled
            prefs[KEY_TTS_SPEAK_NEW_ORDER] = config.ttsSpeakNewOrder
            prefs[KEY_TTS_SPEAK_SUCCESS] = config.ttsSpeakSuccess
        }
    }

    /**
     * 增加今日抢单计数
     */
    suspend fun incrementTodayGrabbed() {
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
            .format(java.util.Date())

        context.dataStore.edit { prefs ->
            val lastDate = prefs[KEY_TODAY_DATE] ?: ""
            if (lastDate != today) {
                // 新的一天，重置计数
                prefs[KEY_TODAY_DATE] = today
                prefs[KEY_TODAY_GRABBED] = 1
            } else {
                prefs[KEY_TODAY_GRABBED] = (prefs[KEY_TODAY_GRABBED] ?: 0) + 1
            }
        }
    }

    /**
     * 获取今日抢单数量
     */
    val todayGrabbedCount: Flow<Int> = context.dataStore.data.map { prefs ->
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
            .format(java.util.Date())
        val lastDate = prefs[KEY_TODAY_DATE] ?: ""
        if (lastDate != today) 0 else (prefs[KEY_TODAY_GRABBED] ?: 0)
    }
}
