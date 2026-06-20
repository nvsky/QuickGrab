package com.quickgrab.assistant.filter

import android.util.Log
import com.quickgrab.assistant.model.OrderInfo
import java.util.regex.Pattern

/**
 * 订单信息解析器
 * 从界面文本中提取订单的金额、距离等信息
 *
 * 设计思路：
 * 因为不同货运App的界面布局不一样，我们不依赖具体的控件ID，
 * 而是通过文本正则匹配来提取信息，这样兼容性更好。
 */
class OrderParser {

    companion object {
        private const val TAG = "OrderParser"
    }

    // ========== 金额匹配 ==========
    // 匹配 "¥100"、"100元"、"￥100.5"、"100.00元" 等格式
    private val amountPatterns = listOf(
        Pattern.compile("[¥￥](\\d+(?:\\.\\d{1,2})?)"),  // ¥100 或 ￥100.5
        Pattern.compile("(\\d+(?:\\.\\d{1,2})?)\\s*元")  // 100元 或 100.00 元
    )

    // ========== 距离匹配 ==========
    // 匹配 "10公里"、"10.5km"、"约5公里"、"取货距离 3.2km" 等
    private val distancePatterns = listOf(
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*公里"),
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*km", Pattern.CASE_INSENSITIVE),
        Pattern.compile("取货.*?(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*公里.*?运"),
    )

    // 运输距离匹配（全程、总距离）
    private val transportDistancePatterns = listOf(
        Pattern.compile("全程.*?(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("总距离.*?(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("运输.*?(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("约\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km).*?送达"),
    )

    // ========== 地址匹配 ==========
    // 简单匹配"取货：xxx"、"送货：xxx"格式
    private val pickupAddressPattern = Pattern.compile("取货[点址]?[：:]\\s*(.+?)(?:\\n|\\s{2,}|送货|$)")
    private val deliveryAddressPattern = Pattern.compile("(?:送货|送达)[点址]?[：:]\\s*(.+?)(?:\\n|\\s{2,}|取货|$)")

    // ========== 车型匹配 ==========
    private val vehicleTypes = listOf(
        "小面", "中面", "小货", "中货", "平板", "高栏", "厢货",
        "微型", "小型", "中型", "大型", "面包车", "货车", "金杯",
        "依维柯", "4.2米", "6.8米", "9.6米", "13米", "17.5米"
    )

    /**
     * 从一段文本中解析订单信息
     * @param text 订单卡片的完整文本
     * @return 解析后的订单信息
     */
    fun parseOrder(text: String): OrderInfo {
        if (text.isBlank()) {
            return OrderInfo()
        }

        Log.d(TAG, "开始解析订单文本: $text")

        // 提取金额
        val amount = extractAmount(text)

        // 提取取货距离（优先找"取货"相关的距离）
        val pickupDistance = extractPickupDistance(text)

        // 提取运输距离
        val transportDistance = extractTransportDistance(text)

        // 提取地址
        val pickupAddress = extractPickupAddress(text)
        val deliveryAddress = extractDeliveryAddress(text)

        // 提取车型
        val vehicleType = extractVehicleType(text)

        val order = OrderInfo(
            amount = amount,
            pickupDistance = pickupDistance,
            transportDistance = transportDistance,
            pickupAddress = pickupAddress,
            deliveryAddress = deliveryAddress,
            vehicleType = vehicleType,
            rawText = text
        )

        Log.d(TAG, "解析结果: 金额=$amount, 取货距离=$pickupDistance, 运输距离=$transportDistance")

        return order
    }

    /**
     * 从多个订单卡片中批量解析
     */
    fun parseOrders(cardTexts: List<String>): List<OrderInfo> {
        return cardTexts.map { parseOrder(it) }
    }

    // ========== 私有方法 ==========

    private fun extractAmount(text: String): Double {
        for (pattern in amountPatterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return try {
                    matcher.group(1)?.toDouble() ?: 0.0
                } catch (e: Exception) {
                    0.0
                }
            }
        }
        return 0.0
    }

    private fun extractPickupDistance(text: String): Double {
        // 优先匹配"取货距离"
        for (pattern in distancePatterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return try {
                    matcher.group(1)?.toDouble() ?: 0.0
                } catch (e: Exception) {
                    0.0
                }
            }
        }
        return 0.0
    }

    private fun extractTransportDistance(text: String): Double {
        for (pattern in transportDistancePatterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return try {
                    matcher.group(1)?.toDouble() ?: 0.0
                } catch (e: Exception) {
                    0.0
                }
            }
        }
        return 0.0
    }

    private fun extractPickupAddress(text: String): String {
        val matcher = pickupAddressPattern.matcher(text)
        return if (matcher.find()) {
            matcher.group(1)?.trim() ?: ""
        } else {
            ""
        }
    }

    private fun extractDeliveryAddress(text: String): String {
        val matcher = deliveryAddressPattern.matcher(text)
        return if (matcher.find()) {
            matcher.group(1)?.trim() ?: ""
        } else {
            ""
        }
    }

    private fun extractVehicleType(text: String): String {
        for (type in vehicleTypes) {
            if (text.contains(type)) {
                return type
            }
        }
        return ""
    }

    /**
     * 判断一段文本是不是订单卡片
     * 通过检测是否同时包含金额和距离等关键词
     */
    fun isOrderCard(text: String): Boolean {
        if (text.isBlank()) return false

        var hasAmount = false
        var hasDistance = false

        // 检查是否有金额
        for (pattern in amountPatterns) {
            if (pattern.matcher(text).find()) {
                hasAmount = true
                break
            }
        }

        // 检查是否有距离
        for (pattern in distancePatterns) {
            if (pattern.matcher(text).find()) {
                hasDistance = true
                break
            }
        }

        // 同时包含金额和距离，大概率是订单卡片
        return hasAmount && hasDistance
    }
}
