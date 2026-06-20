package com.quickgrab.assistant.model

/**
 * 订单信息数据类
 * 从界面上解析出来的订单信息都存在这里
 */
data class OrderInfo(
    /** 订单ID（如果能获取到的话） */
    val orderId: String = "",

    /** 订单金额（元） */
    val amount: Double = 0.0,

    /** 取货距离（公里） */
    val pickupDistance: Double = 0.0,

    /** 运输距离（公里） */
    val transportDistance: Double = 0.0,

    /** 每公里单价（元/公里） = 金额 / 运输距离 */
    val pricePerKm: Double = 0.0,

    /** 取货地址 */
    val pickupAddress: String = "",

    /** 送货地址 */
    val deliveryAddress: String = "",

    /** 货物类型 */
    val cargoType: String = "",

    /** 车型要求 */
    val vehicleType: String = "",

    /** 订单发布时间 */
    val publishTime: Long = 0L,

    /** 原始文本（用于调试） */
    val rawText: String = "",

    /** 对应的界面节点（用于点击抢单） */
    var nodeId: String = ""
) {
    /**
     * 计算每公里单价
     */
    fun calculatePricePerKm(): Double {
        return if (transportDistance > 0) {
            amount / transportDistance
        } else {
            0.0
        }
    }
}
