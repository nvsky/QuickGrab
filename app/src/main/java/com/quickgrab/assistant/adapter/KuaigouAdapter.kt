package com.quickgrab.assistant.adapter

import android.util.Log
import com.quickgrab.assistant.model.OrderInfo
import java.util.regex.Pattern

/**
 * 快狗打车司机端适配器
 * 包名：com.daojia.worker 或 com.kuaigou.daji
 */
class KuaigouAdapter : AppAdapter {

    companion object {
        private const val TAG = "KuaigouAdapter"
    }

    override val appName = "快狗打车"

    override val packageName = "com.daojia.worker"

    override val grabButtonKeywords = listOf(
        "立即抢", "抢单", "接单", "立即接单",
        "我要抢", "马上抢", "确认抢单"
    )

    override val orderCardKeywords = listOf(
        "元", "公里", "发货", "收货", "订单",
        "小型", "中型", "大型", "金杯", "厢货",
        "出发地", "目的地"
    )

    private val amountPatterns = listOf(
        Pattern.compile("[¥￥](\\d+(?:\\.\\d{1,2})?)"),
        Pattern.compile("(\\d+(?:\\.\\d{1,2})?)\\s*元"),
        Pattern.compile("收入[：:]\\s*[¥￥]?(\\d+(?:\\.\\d{1,2})?)"),
        Pattern.compile("费用[：:]\\s*[¥￥]?(\\d+(?:\\.\\d{1,2})?)")
    )

    private val pickupDistancePatterns = listOf(
        Pattern.compile("距您[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("离您[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("取货距离[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:公里|km).*?出发")
    )

    private val transportDistancePatterns = listOf(
        Pattern.compile("全程[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("总里程[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("运输距离[：:]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)"),
        Pattern.compile("约\\s*(\\d+(?:\\.\\d+)?)\\s*(?:公里|km)")
    )

    private val pickupAddressPattern = Pattern.compile(
        "(?:出发地|发货地|装货地|起点)[：:]?\\s*(.+?)(?:\\n|\\s{2,}|目的地|到达|收货|$)",
        Pattern.DOTALL
    )
    private val deliveryAddressPattern = Pattern.compile(
        "(?:目的地|收货地|卸货地|终点)[：:]?\\s*(.+?)(?:\\n|\\s{2,}|出发地|发货|$)",
        Pattern.DOTALL
    )

    private val vehicleTypes = listOf(
        "小型", "中型", "大型", "金杯", "厢货",
        "平板", "小面", "中面", "小货", "中货",
        "4.2米", "6.8米"
    )

    override fun isOrderCard(text: String): Boolean {
        if (text.isBlank()) return false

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

        Log.d(TAG, "解析快狗订单: $text")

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
