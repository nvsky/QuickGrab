package com.quickgrab.assistant.adapter

import com.quickgrab.assistant.model.OrderInfo

/**
 * App 适配器接口
 * 不同的货运App有不同的界面布局和关键词，通过适配器来统一处理
 *
 * 新增App适配步骤：
 * 1. 创建一个实现 AppAdapter 接口的类
 * 2. 定义该App的包名、抢单按钮关键词、订单卡片特征等
 * 3. 在 AppAdapterFactory 中注册
 */
interface AppAdapter {

    /** App名称 */
    val appName: String

    /** App包名 */
    val packageName: String

    /** 抢单按钮关键词（按优先级排序） */
    val grabButtonKeywords: List<String>

    /** 订单卡片识别关键词 */
    val orderCardKeywords: List<String>

    /** 是否为可点击的订单卡片 */
    fun isOrderCard(text: String): Boolean

    /** 从文本中解析订单信息 */
    fun parseOrder(text: String): OrderInfo

    /**
     * 判断抢单是否成功
     * 有些App抢单成功后会有特定的提示文本
     */
    fun isGrabSuccess(text: String): Boolean {
        val successKeywords = listOf(
            "抢单成功", "接单成功", "已接单", "抢单成功",
            "恭喜", "成功", "已抢到", "抢单成功，请联系客户"
        )
        return successKeywords.any { text.contains(it) }
    }
}
