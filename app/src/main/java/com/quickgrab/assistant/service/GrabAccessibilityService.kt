package com.quickgrab.assistant.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.quickgrab.assistant.adapter.AppAdapter
import com.quickgrab.assistant.adapter.AppAdapterFactory
import com.quickgrab.assistant.adapter.HuolalaAdapter
import com.quickgrab.assistant.adapter.KuaigouAdapter
import com.quickgrab.assistant.filter.OrderFilter
import com.quickgrab.assistant.filter.OrderParser
import com.quickgrab.assistant.model.FilterConfig
import com.quickgrab.assistant.model.OrderInfo
import com.quickgrab.assistant.statistics.GrabStatistics
import com.quickgrab.assistant.tts.TtsManager
import com.quickgrab.assistant.util.AccessibilityHelper
import com.quickgrab.assistant.util.PrefManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 核心：无障碍抢单服务
 *
 * 工作原理：
 * 1. 监听目标App的界面变化事件
 * 2. 当界面发生变化时，遍历界面节点
 * 3. 识别订单卡片，解析订单信息
 * 4. 根据筛选条件判断是否为优质单
 * 5. 如果是优质单，自动点击抢单按钮
 *
 * 注意：这个服务是由系统管理的，不能自己new，必须通过系统启动
 */
class GrabAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "GrabService"

        // 服务状态 - 用静态变量让其他类可以查询
        var isServiceRunning = false
            private set

        // 服务监听器 - 用于主界面更新状态
        var serviceListener: ServiceListener? = null

        // 抢单状态
        var grabState = GrabState.IDLE
            private set

        // 今日抢单数量
        var todayGrabbedCount = 0
    }

    enum class GrabState {
        IDLE,        // 空闲，等待订单
        WATCHING,    // 正在监控
        GRABBING,    // 正在抢单
        SUCCESS,     // 抢单成功
        FAILED       // 抢单失败
    }

    interface ServiceListener {
        fun onStateChanged(state: GrabState)
        fun onOrderDetected(order: OrderInfo)
        fun onGrabSuccess(order: OrderInfo)
        fun onGrabFailed(reason: String)
    }

    // ========== 成员变量 ==========

    private lateinit var prefManager: PrefManager
    private lateinit var orderParser: OrderParser
    private var filterConfig: FilterConfig = FilterConfig()
    private var orderFilter: OrderFilter = OrderFilter(filterConfig)
    private lateinit var statistics: GrabStatistics
    private lateinit var ttsManager: TtsManager

    // 当前使用的App适配器
    private var currentAdapter: AppAdapter = AppAdapterFactory.GeneralAdapter()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var configJob: Job? = null

    // 防抖用 - 避免同一个订单重复抢
    private val grabbedOrderIds = mutableSetOf<String>()
    private var lastGrabTime = 0L
    private val minGrabInterval = 2000L // 两次抢单最小间隔

    // 延时处理器
    private val handler = Handler(Looper.getMainLooper())

    // ========== 服务生命周期 ==========

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "抢单服务已连接")

        isServiceRunning = true
        grabState = GrabState.IDLE

        // 初始化
        prefManager = PrefManager.getInstance(this)
        orderParser = OrderParser()
        statistics = GrabStatistics.getInstance(this)
        ttsManager = TtsManager.getInstance(this)

        // 初始化TTS
        ttsManager.init()

        // 加载配置
        loadConfig()

        // 启动悬浮窗
        startFloatingWindow()

        // 通知监听者
        serviceListener?.onStateChanged(grabState)
    }

    override fun onInterrupt() {
        Log.d(TAG, "抢单服务被中断")
        isServiceRunning = false
        serviceListener?.onStateChanged(GrabState.IDLE)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "抢单服务已销毁")

        isServiceRunning = false
        configJob?.cancel()
        serviceScope.cancel()

        // 释放TTS
        ttsManager.release()

        // 停止悬浮窗
        stopFloatingWindow()

        serviceListener?.onStateChanged(GrabState.IDLE)
    }

    // ========== 核心：无障碍事件处理 ==========

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // 如果服务没开启或不自动抢单，直接返回
        if (!isServiceRunning || !filterConfig.autoGrabEnabled) return

        // 检查当前包名是不是目标App
        val packageName = event.packageName?.toString() ?: ""
        if (filterConfig.targetPackageName.isNotEmpty() &&
            packageName != filterConfig.targetPackageName
        ) {
            return
        }

        // 只处理关键的界面变化事件
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                // 处理界面变化
                handleContentChanged()
            }
        }
    }

    /**
     * 处理界面内容变化
     * 这是核心方法 - 每次界面变化都会调用
     */
    private fun handleContentChanged() {
        // 防抖：两次处理之间要有间隔
        val now = System.currentTimeMillis()
        if (now - lastGrabTime < minGrabInterval) {
            return
        }

        // 如果正在抢单中，不重复处理
        if (grabState == GrabState.GRABBING) {
            return
        }

        // 获取根节点
        val rootNode = rootInActiveWindow ?: return

        try {
            // 1. 查找所有订单卡片
            val orderCards = findOrderCards(rootNode)

            if (orderCards.isEmpty()) {
                updateState(GrabState.WATCHING)
                return
            }

            Log.d(TAG, "发现 ${orderCards.size} 个订单卡片")

            // 2. 解析每个订单（使用当前App适配器）
            val orders = orderCards.mapNotNull { card ->
                val text = AccessibilityHelper.getNodeFullText(card)
                if (currentAdapter.isOrderCard(text)) {
                    val order = currentAdapter.parseOrder(text)
                    order.nodeId = card.hashCode().toString()
                    order
                } else {
                    null
                }
            }

            if (orders.isEmpty()) {
                updateState(GrabState.WATCHING)
                return
            }

            // 3. 筛选优质订单
            val qualityOrders = orderFilter.filterOrders(orders)
            Log.d(TAG, "优质订单数量: ${qualityOrders.size}")

            if (qualityOrders.isNotEmpty()) {
                // 4. 选最优的订单抢
                val bestOrder = orderFilter.selectBestOrder(orders)
                if (bestOrder != null) {
                    // 检查是否已经抢过这个订单
                    if (!grabbedOrderIds.contains(bestOrder.nodeId)) {
                        // 播报新订单
                        ttsManager.speakNewOrder(bestOrder)
                        // 执行抢单
                        grabOrder(rootNode, bestOrder)
                    }
                }
            }

            // 通知检测到订单
            orders.firstOrNull()?.let { serviceListener?.onOrderDetected(it) }

        } catch (e: Exception) {
            Log.e(TAG, "处理界面变化出错: ${e.message}", e)
        }
    }

    /**
     * 查找订单卡片节点
     * 策略：找可点击的、包含订单关键词的节点
     */
    private fun findOrderCards(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val cards = mutableListOf<AccessibilityNodeInfo>()

        AccessibilityHelper.traverseAllNodes(root) { node ->
            val text = AccessibilityHelper.getNodeFullText(node)
            if (currentAdapter.isOrderCard(text) && node.isClickable) {
                cards.add(node)
            }
            true
        }

        return cards
    }

    /**
     * 执行抢单操作
     */
    private fun grabOrder(root: AccessibilityNodeInfo, order: OrderInfo) {
        Log.i(TAG, "准备抢单: ${order.amount}元, ${order.pickupDistance}公里")

        updateState(GrabState.GRABBING)
        lastGrabTime = System.currentTimeMillis()

        // 记录订单ID，避免重复抢
        grabbedOrderIds.add(order.nodeId)

        // 记录抢单尝试
        serviceScope.launch {
            statistics.recordAttempt()
        }

        // 延迟抢单（模拟人工操作）
        handler.postDelayed({
            performGrabAction(root, order)
        }, filterConfig.grabDelayMs)
    }

    /**
     * 执行具体的抢单点击
     */
    private fun performGrabAction(root: AccessibilityNodeInfo, order: OrderInfo) {
        try {
            // 方式1：先找到订单卡片，再找卡片里的抢单按钮（使用当前适配器的关键词）
            val orderNode = findOrderNodeById(root, order.nodeId)
            if (orderNode != null) {
                val grabButton = AccessibilityHelper.findGrabButton(
                    orderNode,
                    currentAdapter.grabButtonKeywords
                )
                if (grabButton != null) {
                    val success = AccessibilityHelper.performClick(grabButton)
                    if (success) {
                        handleGrabSuccess(order)
                        return
                    }
                }
            }

            // 方式2：直接找整个界面上的抢单按钮
            val grabButton = AccessibilityHelper.findGrabButton(
                root,
                currentAdapter.grabButtonKeywords
            )
            if (grabButton != null) {
                val success = AccessibilityHelper.performClick(grabButton)
                if (success) {
                    handleGrabSuccess(order)
                    return
                }
            }

            // 方式3：用手势点击订单卡片的位置
            if (orderNode != null) {
                val bounds = AccessibilityHelper.getNodeBounds(orderNode)
                if (bounds != null) {
                    val clickX = bounds.centerX()
                    val clickY = bounds.centerY()
                    AccessibilityHelper.performGestureClick(this, clickX, clickY)
                    handleGrabSuccess(order)
                    return
                }
            }

            // 都失败了
            handleGrabFailed("找不到抢单按钮")

        } catch (e: Exception) {
            Log.e(TAG, "抢单异常: ${e.message}", e)
            handleGrabFailed("异常: ${e.message}")
        }
    }

    /**
     * 根据nodeId查找订单节点
     */
    private fun findOrderNodeById(root: AccessibilityNodeInfo, nodeId: String): AccessibilityNodeInfo? {
        var result: AccessibilityNodeInfo? = null
        AccessibilityHelper.traverseAllNodes(root) { node ->
            if (node.hashCode().toString() == nodeId) {
                result = node
                false
            } else {
                true
            }
        }
        return result
    }

    /**
     * 抢单成功处理
     */
    private fun handleGrabSuccess(order: OrderInfo) {
        updateState(GrabState.SUCCESS)
        todayGrabbedCount++

        serviceListener?.onGrabSuccess(order)

        // 震动提示
        if (filterConfig.vibrateOnSuccess) {
            vibrate(200)
        }

        // 保存统计
        serviceScope.launch {
            prefManager.incrementTodayGrabbed()
            statistics.recordSuccess()
        }

        // 语音播报
        ttsManager.speakGrabSuccess(order)

        // 3秒后恢复监控状态
        handler.postDelayed({
            updateState(GrabState.WATCHING)
        }, 3000)
    }

    /**
     * 抢单失败处理
     */
    private fun handleGrabFailed(reason: String) {
        updateState(GrabState.FAILED)
        serviceListener?.onGrabFailed(reason)

        // 记录失败
        serviceScope.launch {
            statistics.recordFailed()
        }

        // 语音播报
        ttsManager.speakGrabFailed(reason)

        // 2秒后恢复
        handler.postDelayed({
            updateState(GrabState.WATCHING)
        }, 2000)
    }

    private fun updateState(state: GrabState) {
        grabState = state
        serviceListener?.onStateChanged(state)

        // 更新悬浮窗状态
        FloatingWindowService.updateGrabState(state)
    }

    // ========== 配置加载 ==========

    private fun loadConfig() {
        configJob?.cancel()
        configJob = serviceScope.launch {
            prefManager.filterConfig.collect { config ->
                filterConfig = config
                orderFilter = OrderFilter(config)

                // 更新App适配器
                updateAppAdapter(config)

                // 更新TTS设置
                ttsManager.setEnabled(config.ttsEnabled)
                ttsManager.setSpeakNewOrder(config.ttsSpeakNewOrder)
                ttsManager.setSpeakSuccessOrder(config.ttsSpeakSuccess)

                // 更新目标包名
                if (config.targetPackageName.isNotEmpty()) {
                    // 可以通过 serviceInfo 动态设置监听的包名
                    // 但为了简单，我们直接在事件处理时过滤
                }

                Log.d(TAG, "配置已更新: 自动抢单=${config.autoGrabEnabled}, " +
                        "最低金额=${config.minOrderAmount}, " +
                        "最远距离=${config.maxPickupDistance}" +
                        "App类型=${config.targetAppType}")
            }
        }
    }

    /**
     * 更新当前使用的App适配器
     */
    private fun updateAppAdapter(config: FilterConfig) {
        currentAdapter = when (config.targetAppType) {
            "huolala" -> HuolalaAdapter()
            "kuaigou" -> KuaigouAdapter()
            "auto" -> {
                // 自动模式：如果有目标包名，根据包名选择
                if (config.targetPackageName.isNotEmpty()) {
                    AppAdapterFactory.getAdapter(config.targetPackageName)
                } else {
                    AppAdapterFactory.GeneralAdapter()
                }
            }
            else -> AppAdapterFactory.GeneralAdapter()
        }

        Log.d(TAG, "当前适配器: ${currentAdapter.appName}")
    }

    // ========== 悬浮窗 ==========

    private fun startFloatingWindow() {
        val intent = Intent(this, FloatingWindowService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopFloatingWindow() {
        val intent = Intent(this, FloatingWindowService::class.java)
        stopService(intent)
    }

    // ========== 工具方法 ==========

    private fun vibrate(milliseconds: Long) {
        try {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
            vibrator.vibrate(milliseconds)
        } catch (e: Exception) {
            Log.e(TAG, "震动失败: ${e.message}")
        }
    }

    /**
     * 刷新配置 - 外部可以调用这个方法让服务重新加载配置
     */
    fun refreshConfig() {
        loadConfig()
    }
}
