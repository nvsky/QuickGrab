package com.quickgrab.assistant.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import com.quickgrab.assistant.model.OrderInfo
import java.util.Locale

/**
 * 语音播报管理器
 * 使用系统 TTS 引擎播报订单信息
 */
class TtsManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "TtsManager"

        @Volatile
        private var instance: TtsManager? = null

        fun getInstance(context: Context): TtsManager {
            return instance ?: synchronized(this) {
                instance ?: TtsManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isEnabled = true
    private var speakSuccessOrder = true
    private var speakNewOrder = false

    /**
     * 初始化 TTS
     */
    fun init() {
        if (isInitialized) return

        try {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    // 设置中文
                    val result = tts?.setLanguage(Locale.CHINESE)
                    if (result == TextToSpeech.LANG_MISSING_DATA ||
                        result == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        Log.e(TAG, "TTS 不支持中文，尝试使用默认语言")
                        tts?.language = Locale.getDefault()
                    }
                    isInitialized = true
                    Log.d(TAG, "TTS 初始化成功")
                } else {
                    Log.e(TAG, "TTS 初始化失败: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS 初始化异常: ${e.message}", e)
        }
    }

    /**
     * 设置是否启用语音播报
     */
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    /**
     * 设置是否播报新订单
     */
    fun setSpeakNewOrder(speak: Boolean) {
        speakNewOrder = speak
    }

    /**
     * 设置是否播报抢单成功
     */
    fun setSpeakSuccessOrder(speak: Boolean) {
        speakSuccessOrder = speak
    }

    /**
     * 播报新订单信息
     */
    fun speakNewOrder(order: OrderInfo) {
        if (!isEnabled || !speakNewOrder || !isInitialized) return

        val text = buildString {
            append("新订单。")
            if (order.amount > 0) {
                append("${order.amount.toInt()}元。")
            }
            if (order.pickupDistance > 0) {
                append("取货距离${order.pickupDistance}公里。")
            }
            if (order.transportDistance > 0) {
                append("全程${order.transportDistance}公里。")
            }
            if (order.vehicleType.isNotEmpty()) {
                append("${order.vehicleType}。")
            }
        }

        speak(text)
    }

    /**
     * 播报抢单成功
     */
    fun speakGrabSuccess(order: OrderInfo) {
        if (!isEnabled || !speakSuccessOrder || !isInitialized) return

        val text = buildString {
            append("抢单成功！")
            if (order.amount > 0) {
                append("${order.amount.toInt()}元。")
            }
            if (order.pickupAddress.isNotEmpty()) {
                append("取货：${order.pickupAddress}。")
            }
            if (order.deliveryAddress.isNotEmpty()) {
                append("送货：${order.deliveryAddress}。")
            }
        }

        speak(text)
    }

    /**
     * 播报抢单失败
     */
    fun speakGrabFailed(reason: String) {
        if (!isEnabled || !isInitialized) return
        speak("抢单失败。$reason")
    }

    /**
     * 播放提示音（文字形式）
     */
    fun speakAlert() {
        if (!isEnabled || !isInitialized) return
        speak("叮，有新订单")
    }

    /**
     * 播报指定文本
     */
    fun speak(text: String) {
        if (!isInitialized || !isEnabled) {
            Log.d(TAG, "TTS 未就绪或未启用，跳过播报: $text")
            return
        }

        try {
            val params = HashMap<String, String>()
            params[TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID] = System.currentTimeMillis().toString()

            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params)
            Log.d(TAG, "TTS 播报: $text")
        } catch (e: Exception) {
            Log.e(TAG, "TTS 播报异常: ${e.message}", e)
        }
    }

    /**
     * 停止播报
     */
    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "TTS 停止异常: ${e.message}", e)
        }
    }

    /**
     * 释放资源
     */
    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e(TAG, "TTS 释放异常: ${e.message}", e)
        }
    }
}
