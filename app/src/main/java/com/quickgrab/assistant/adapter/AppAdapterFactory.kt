package com.quickgrab.assistant.adapter

import com.quickgrab.assistant.model.OrderInfo

/**
 * App 适配器工厂
 * 根据包名获取对应的适配器
 */
object AppAdapterFactory {

    /** 所有支持的App适配器 */
    private val adapters = listOf(
        HuolalaAdapter(),
        KuaigouAdapter(),
        // 更多App适配器可以在这里添加
    )

    /**
     * 根据包名获取对应的App适配器
     * @param packageName App包名
     * @return 对应的适配器，如果不支持则返回通用适配器
     */
    fun getAdapter(packageName: String): AppAdapter {
        return adapters.firstOrNull { it.packageName == packageName }
            ?: GeneralAdapter()
    }

    /**
     * 获取所有支持的App列表
     */
    fun getAllSupportedApps(): List<AppAdapter> {
        return adapters
    }

    /**
     * 通用适配器 - 当没有匹配到特定App时使用
     * 使用通用的解析规则
     */
    class GeneralAdapter : AppAdapter {
        override val appName = "通用模式"
        override val packageName = ""
        override val grabButtonKeywords = listOf(
            "抢单", "立即抢", "接单", "确认接单",
            "我要抢", "马上抢", "抢"
        )
        override val orderCardKeywords = listOf(
            "元", "公里", "取货", "送货", "订单"
        )

        // 通用解析 - 简化版本
        private val amountPattern = java.util.regex.Pattern.compile(
            "[¥￥](\\d+(?:\\.\\d{1,2})?)"
        )
        private val distancePattern = java.util.regex.Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)",
            java.util.regex.Pattern.CASE_INSENSITIVE
        )

        override fun isOrderCard(text: String): Boolean {
            val hasAmount = amountPattern.matcher(text).find()
            val hasDistance = distancePattern.matcher(text).find()
            return hasAmount && hasDistance
        }

        override fun parseOrder(text: String): OrderInfo {
            val amount = try {
                val matcher = amountPattern.matcher(text)
                if (matcher.find()) matcher.group(1)?.toDouble() ?: 0.0 else 0.0
            } catch (e: Exception) {
                0.0
            }

            var pickupDistance = 0.0
            var transportDistance = 0.0

            val distanceMatcher = distancePattern.matcher(text)
            var count = 0
            while (distanceMatcher.find() && count < 2) {
                val dist = distanceMatcher.group(1)?.toDoubleOrNull() ?: 0.0
                if (count == 0) {
                    pickupDistance = dist  // 第一个距离认为是取货距离
                } else {
                    transportDistance = dist  // 第二个认为是运输距离
                }
                count++
            }

            // 如果只有一个距离，可能是运输距离
            if (transportDistance == 0.0 && pickupDistance > 0 && count == 1) {
                // 检查文本中是否有"取货"相关关键词
                if (text.contains("取货") || text.contains("距您")) {
                    // 保持 pickupDistance
                } else {
                    transportDistance = pickupDistance
                    pickupDistance = 0.0
                }
            }

            val pricePerKm = if (transportDistance > 0) {
                amount / transportDistance
            } else {
                0.0
            }

            return com.quickgrab.assistant.model.OrderInfo(
                amount = amount,
                pickupDistance = pickupDistance,
                transportDistance = transportDistance,
                pricePerKm = pricePerKm,
                rawText = text
            )
        }
    }
}
