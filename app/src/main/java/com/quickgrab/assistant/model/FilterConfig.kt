package com.quickgrab.assistant.model

/**
 * 筛选配置
 * 用户可以在设置页面调整这些参数
 */
data class FilterConfig(
    /** 是否启用自动抢单 */
    val autoGrabEnabled: Boolean = true,

    /** 最低订单金额（元） */
    val minOrderAmount: Double = 0.0,

    /** 最远取货距离（公里） */
    val maxPickupDistance: Double = 999.0,

    /** 最低每公里单价（元/公里） */
    val minPricePerKm: Double = 0.0,

    /** 抢单延迟（毫秒），设置这个可以让抢单看起来更像人工操作 */
    val grabDelayMs: Long = 100L,

    /** 抢单成功是否震动 */
    val vibrateOnSuccess: Boolean = true,

    /** 目标应用包名 */
    val targetPackageName: String = "",

    /** 当前选择的App类型（用于选择适配器） */
    val targetAppType: String = "auto",

    /** 抢单按钮的文本关键词 */
    val grabButtonKeywords: List<String> = listOf("抢单", "立即抢", "接单", "确认接单"),

    /** 订单卡片的识别关键词 */
    val orderCardKeywords: List<String> = listOf("元", "公里", "取货", "送货"),

    // ========== TTS 语音播报配置 ==========
    /** 是否启用语音播报 */
    val ttsEnabled: Boolean = true,

    /** 新订单是否播报 */
    val ttsSpeakNewOrder: Boolean = false,

    /** 抢单成功是否播报 */
    val ttsSpeakSuccess: Boolean = true
)
