package com.quickgrab.assistant.adapter

import android.util.Log
import com.quickgrab.assistant.model.OrderInfo
import java.util.regex.Pattern

/**
 * 货拉拉司机端适配器
 * 包名：com.huolala.driver / com.lalamove.driver
 */
class HuolalaAdapter : AppAdapter {

    companion object {
        private const val TAG = "HuolalaAdapter"
    }

    override val appName = "货拉拉"

    override val packageName = "com.huolala.driver"

    override val grabButtonKeywords = listOf(
        "立即抢单", "抢单", "立即接单", "接单",
        "我要抢", "马上抢", "抢"
    )

    override val orderCardKeywords = listOf(
        "元", "公里", "取货", "送货", "订单",
        "小面", "中面", "小货", "中货",
        "起点", "终点", "发货", "收货"
    )

    // 金额匹配
    private val amountPatterns = listOf(
        Pattern.compile("[¥￥](\\d+(?:\\.\\d{1,2})?)"),
        Pattern.compile("(\\d+(?:\\.\\d{1,2})?)\\s*元"),
        Pattern.compile("到手[：:]\\s*[¥￥]?(\\d+(?:\\.\\d{1,2})?)"),
        Pattern.compile("运费[：:]\\s*[¥￥]?(\\d+(?:\\.\\d{1,2})?)")
    )

    // 取货距离匹配
    private val pickupDistancePatterns = listOf(
        Pattern.compile("距您[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("离您[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("取货距离[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:公里|km).*?取货"),
        Pattern.compile("取货.*?(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)")
    )

    // 运输距离匹配
    private val transportDistancePatterns = listOf(
        Pattern.compile("全程[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("总距离[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("运输距离[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("约\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km).*?送达"),
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:公里|km).*?送货")
    )

    // 地址匹配
    private val pickupAddressPattern = Pattern.compile(
        "(?:取货|起点|发货|装货)[点址]?[：:]\\s*(.+?)(?:\\n|\\s{2,}|送货|到达|收货|$)",
        Pattern.DOTALL
    )
    private val deliveryAddressPattern = Pattern.compile(
        "(?:送货|终点|收货|到达|卸货)[点址]?[：:]\\s*(.+?)(?:\\n|\\s{2,}|取货|发货|$)",
        Pattern.DOTALL
    )

    // 车型匹配
    private val vehicleTypes = listOf(
        "小面", "中面", "小货", "中货", "平板", "高栏",
        "厢货", "依维柯", "金杯", "4.2米", "6.8米"
    )

    override fun isOrderCard(text: String): Boolean {
        if (text.isBlank()) return false

        // 同时包含金额和距离才认为是订单卡片
        var hasAmount = false
        var hasDistance = false

        for (pattern in amountPatterns) {
            if (pattern.matcher(text).find()) {
                hasAmount = true
                break
            }
        }

        for (pattern in pickupDistancePatterns) {
            if (pattern.matcher(text).find()) {
                hasDistance = true
                break
            }
        }

        if (!hasDistance) {
            for (pattern in transportDistancePatterns) {
                if (pattern.matcher(text).find()) {
                    hasDistance = true
                    break
                }
            }
        }

        return hasAmount && hasDistance
    }

    override fun parseOrder(text: String): OrderInfo {
        if (text.isBlank()) {
            return OrderInfo()
        }

        Log.d(TAG, "解析货拉拉订单: $text")

        val amount = extractAmount(text)
        val pickupDistance = extractPickupDistance(text)
        val transportDistance = extractTransportDistance(text)
        val pickupAddress = extractPickupAddress(text)
        val deliveryAddress = extractDeliveryAddress(text)
        val vehicleType = extractVehicleType(text)

        val pricePerKm = if (transportDistance > 0) {
            amount / transportDistance
        } else {
            0.0
        }

        return OrderInfo(
            amount = amount,
            pickupDistance = pickupDistance,
            transportDistance = transportDistance,
            pricePerKm = pricePerKm,
            pickupAddress = pickupAddress,
            deliveryAddress = deliveryAddress,
            vehicleType = vehicleType,
            rawText = text
        )
    }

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
        for (pattern in pickupDistancePatterns) {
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
            matcher.group(1)?.trim()?.replace("\\s+", " ") ?: ""
        } else {
            ""
        }
    }

    private fun extractDeliveryAddress(text: String): String {
        val matcher = deliveryAddressPattern.matcher(text)
        return if (matcher.find()) {
            matcher.group(1)?.trim()?.replace("\\s+", " ") ?: ""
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
}
