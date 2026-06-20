package com.quickgrab.assistant.filter

import com.quickgrab.assistant.model.FilterConfig
import com.quickgrab.assistant.model.OrderInfo

/**
 * 订单筛选器
 * 判断一个订单是不是"优质单"
 */
class OrderFilter(private val config: FilterConfig) {

    /**
     * 判断订单是否符合筛选条件
     * @return true = 优质单，应该抢
     */
    fun isQualityOrder(order: OrderInfo): Boolean {
        // 1. 检查最低订单金额
        if (config.minOrderAmount > 0 && order.amount < config.minOrderAmount) {
            return false
        }

        // 2. 检查最远取货距离
        if (config.maxPickupDistance < 999 && order.pickupDistance > config.maxPickupDistance) {
            return false
        }

        // 3. 检查最低每公里单价
        val pricePerKm = order.calculatePricePerKm()
        if (config.minPricePerKm > 0 && pricePerKm < config.minPricePerKm) {
            return false
        }

        // 所有条件都满足，是优质单
        return true
    }

    /**
     * 批量筛选订单，返回优质单列表
     */
    fun filterOrders(orders: List<OrderInfo>): List<OrderInfo> {
        return orders.filter { isQualityOrder(it) }
    }

    /**
     * 从订单列表中选出最优的一个（优先按每公里单价排序）
     */
    fun selectBestOrder(orders: List<OrderInfo>): OrderInfo? {
        val qualityOrders = filterOrders(orders)
        if (qualityOrders.isEmpty()) return null

        // 排序优先级：每公里单价 > 订单金额 > 取货距离近
        return qualityOrders.sortedWith(
            compareByDescending<OrderInfo> { it.calculatePricePerKm() }
                .thenByDescending { it.amount }
                .thenBy { it.pickupDistance }
        ).first()
    }
}
