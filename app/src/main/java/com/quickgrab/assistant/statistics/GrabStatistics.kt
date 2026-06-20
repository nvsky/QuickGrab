package com.quickgrab.assistant.statistics

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 抢单统计管理器
 * 记录抢单成功、失败次数，计算成功率
 */
class GrabStatistics(private val context: Context) {

    private val Context.dataStore by preferencesDataStore(name = "grab_statistics")

    companion object {
        // Key 定义
        private val KEY_TODAY_ATTEMPT = intPreferencesKey("today_attempt_count")
        private val KEY_TODAY_SUCCESS = intPreferencesKey("today_success_count")
        private val KEY_TODAY_FAILED = intPreferencesKey("today_failed_count")
        private val KEY_TODAY_DATE = stringPreferencesKey("today_date")

        private val KEY_TOTAL_ATTEMPT = intPreferencesKey("total_attempt_count")
        private val KEY_TOTAL_SUCCESS = intPreferencesKey("total_success_count")
        private val KEY_TOTAL_FAILED = intPreferencesKey("total_failed_count")

        // 历史记录（最近7天）
        private val KEY_HISTORY_DATA = stringPreferencesKey("history_data")

        @Volatile
        private var instance: GrabStatistics? = null

        fun getInstance(context: Context): GrabStatistics {
            return instance ?: synchronized(this) {
                instance ?: GrabStatistics(context.applicationContext).also { instance = it }
            }
        }
    }

    data class StatisticsData(
        val todayAttempt: Int = 0,
        val todaySuccess: Int = 0,
        val todayFailed: Int = 0,
        val todaySuccessRate: Float = 0f,

        val totalAttempt: Int = 0,
        val totalSuccess: Int = 0,
        val totalFailed: Int = 0,
        val totalSuccessRate: Float = 0f,

        val dailyHistory: List<DailyStats> = emptyList()
    )

    data class DailyStats(
        val date: String,
        val attempt: Int,
        val success: Int,
        val failed: Int
    )

    /**
     * 获取统计数据流
     */
    val statisticsData: Flow<StatisticsData> = context.dataStore.data.map { prefs ->
        val today = getTodayString()
        val savedDate = prefs[KEY_TODAY_DATE] ?: today

        // 如果日期变了，今日数据为0
        val todayAttempt = if (savedDate == today) prefs[KEY_TODAY_ATTEMPT] ?: 0 else 0
        val todaySuccess = if (savedDate == today) prefs[KEY_TODAY_SUCCESS] ?: 0 else 0
        val todayFailed = if (savedDate == today) prefs[KEY_TODAY_FAILED] ?: 0 else 0

        val todaySuccessRate = if (todayAttempt > 0) {
            todaySuccess.toFloat() / todayAttempt.toFloat()
        } else {
            0f
        }

        val totalAttempt = prefs[KEY_TOTAL_ATTEMPT] ?: 0
        val totalSuccess = prefs[KEY_TOTAL_SUCCESS] ?: 0
        val totalFailed = prefs[KEY_TOTAL_FAILED] ?: 0

        val totalSuccessRate = if (totalAttempt > 0) {
            totalSuccess.toFloat() / totalAttempt.toFloat()
        } else {
            0f
        }

        val historyJson = prefs[KEY_HISTORY_DATA] ?: ""
        val dailyHistory = parseHistoryData(historyJson)

        StatisticsData(
            todayAttempt = todayAttempt,
            todaySuccess = todaySuccess,
            todayFailed = todayFailed,
            todaySuccessRate = todaySuccessRate,
            totalAttempt = totalAttempt,
            totalSuccess = totalSuccess,
            totalFailed = totalFailed,
            totalSuccessRate = totalSuccessRate,
            dailyHistory = dailyHistory
        )
    }

    /**
     * 记录一次抢单尝试
     */
    suspend fun recordAttempt() {
        val today = getTodayString()

        context.dataStore.edit { prefs ->
            val savedDate = prefs[KEY_TODAY_DATE] ?: ""

            if (savedDate != today) {
                // 新的一天，先把昨天的数据存入历史记录
                val yesterdayStats = DailyStats(
                    date = savedDate,
                    attempt = prefs[KEY_TODAY_ATTEMPT] ?: 0,
                    success = prefs[KEY_TODAY_SUCCESS] ?: 0,
                    failed = prefs[KEY_TODAY_FAILED] ?: 0
                )
                addToHistory(prefs, yesterdayStats)

                // 重置今日数据
                prefs[KEY_TODAY_DATE] = today
                prefs[KEY_TODAY_ATTEMPT] = 1
                prefs[KEY_TODAY_SUCCESS] = 0
                prefs[KEY_TODAY_FAILED] = 0
            } else {
                prefs[KEY_TODAY_ATTEMPT] = (prefs[KEY_TODAY_ATTEMPT] ?: 0) + 1
            }

            // 累计总数
            prefs[KEY_TOTAL_ATTEMPT] = (prefs[KEY_TOTAL_ATTEMPT] ?: 0) + 1
        }
    }

    /**
     * 记录一次抢单成功
     */
    suspend fun recordSuccess() {
        val today = getTodayString()

        context.dataStore.edit { prefs ->
            val savedDate = prefs[KEY_TODAY_DATE] ?: ""

            if (savedDate == today) {
                prefs[KEY_TODAY_SUCCESS] = (prefs[KEY_TODAY_SUCCESS] ?: 0) + 1
            }

            prefs[KEY_TOTAL_SUCCESS] = (prefs[KEY_TOTAL_SUCCESS] ?: 0) + 1
        }
    }

    /**
     * 记录一次抢单失败
     */
    suspend fun recordFailed() {
        val today = getTodayString()

        context.dataStore.edit { prefs ->
            val savedDate = prefs[KEY_TODAY_DATE] ?: ""

            if (savedDate == today) {
                prefs[KEY_TODAY_FAILED] = (prefs[KEY_TODAY_FAILED] ?: 0) + 1
            }

            prefs[KEY_TOTAL_FAILED] = (prefs[KEY_TOTAL_FAILED] ?: 0) + 1
        }
    }

    /**
     * 重置所有统计数据
     */
    suspend fun resetAll() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    // ========== 私有方法 ==========

    private fun getTodayString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }

    private fun addToHistory(prefs: MutablePreferences, stats: DailyStats) {
        val historyJson = prefs[KEY_HISTORY_DATA] ?: ""
        val historyList = parseHistoryData(historyJson).toMutableList()

        // 只保留最近7天的数据
        historyList.add(0, stats)
        while (historyList.size > 7) {
            historyList.removeLast()
        }

        prefs[KEY_HISTORY_DATA] = serializeHistoryData(historyList)
    }

    private fun parseHistoryData(json: String): List<DailyStats> {
        if (json.isBlank()) return emptyList()

        return try {
            val items = json.split(";")
            items.mapNotNull { item ->
                val parts = item.split(",")
                if (parts.size == 4) {
                    DailyStats(
                        date = parts[0],
                        attempt = parts[1].toIntOrNull() ?: 0,
                        success = parts[2].toIntOrNull() ?: 0,
                        failed = parts[3].toIntOrNull() ?: 0
                    )
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun serializeHistoryData(list: List<DailyStats>): String {
        return list.joinToString(";") {
            "${it.date},${it.attempt},${it.success},${it.failed}"
        }
    }
}
