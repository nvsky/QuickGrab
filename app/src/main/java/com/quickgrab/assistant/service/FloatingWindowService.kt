package com.quickgrab.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.quickgrab.assistant.R

/**
 * 悬浮窗服务
 * 在其他App上面显示一个小悬浮球，展示抢单状态
 *
 * 功能：
 * 1. 显示当前抢单状态（监控中/抢单中/成功/失败）
 * 2. 可以拖动位置
 * 3. 点击可以展开/收起
 */
class FloatingWindowService : Service() {

    companion object {
        private const val CHANNEL_ID = "floating_window_channel"
        private const val NOTIFICATION_ID = 1001

        // 全局状态 - 供外部更新
        var currentState: GrabAccessibilityService.GrabState = GrabAccessibilityService.GrabState.IDLE
            private set

        fun updateGrabState(state: GrabAccessibilityService.GrabState) {
            currentState = state
            // 通知服务更新UI
            instance?.updateStateUI(state)
        }

        private var instance: FloatingWindowService? = null
    }

    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private var isShowing = false

    // 悬浮窗布局参数
    private val layoutParams by lazy {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 300
        }
    }

    // 拖动相关
    private var lastX = 0
    private var lastY = 0
    private var startX = 0
    private var startY = 0
    private val touchSlop = 10 // 点击和拖动的阈值

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // 启动前台服务（Android 8.0+要求）
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ACTION_SHOW" -> showFloatingWindow()
            "ACTION_HIDE" -> hideFloatingWindow()
            "ACTION_UPDATE_STATE" -> {
                val stateOrdinal = intent.getIntExtra("state", 0)
                val state = GrabAccessibilityService.GrabState.entries[stateOrdinal]
                updateStateUI(state)
            }
            else -> showFloatingWindow()
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        hideFloatingWindow()
    }

    /**
     * 显示悬浮窗
     */
    private fun showFloatingWindow() {
        if (isShowing) return

        try {
            val inflater = getSystemService(LAYOUT_INFLATER_SERVICE) as LayoutInflater
            floatingView = inflater.inflate(R.layout.layout_floating_window, null)

            // 设置触摸监听（拖动 + 点击）
            floatingView?.setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.rawX.toInt()
                        lastY = event.rawY.toInt()
                        startX = event.rawX.toInt()
                        startY = event.rawY.toInt()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX.toInt() - lastX
                        val dy = event.rawY.toInt() - lastY

                        layoutParams.x += dx
                        layoutParams.y += dy

                        // 边界限制
                        layoutParams.x = layoutParams.x.coerceAtLeast(0)
                        layoutParams.y = layoutParams.y.coerceAtLeast(0)

                        windowManager.updateViewLayout(view, layoutParams)

                        lastX = event.rawX.toInt()
                        lastY = event.rawY.toInt()
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        // 判断是点击还是拖动
                        val dx = Math.abs(event.rawX.toInt() - startX)
                        val dy = Math.abs(event.rawY.toInt() - startY)

                        if (dx < touchSlop && dy < touchSlop) {
                            // 点击事件 - 可以展开更多信息
                            onFloatingViewClick()
                        }
                        true
                    }
                    else -> false
                }
            }

            windowManager.addView(floatingView, layoutParams)
            isShowing = true

            // 更新初始状态
            updateStateUI(currentState)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 隐藏悬浮窗
     */
    private fun hideFloatingWindow() {
        if (!isShowing || floatingView == null) return

        try {
            windowManager.removeView(floatingView)
            floatingView = null
            isShowing = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 更新状态UI
     */
    fun updateStateUI(state: GrabAccessibilityService.GrabState) {
        currentState = state

        floatingView?.let { view ->
            val statusText = view.findViewById<TextView>(R.id.tv_status)
            val statusDot = view.findViewById<View>(R.id.view_status_dot)

            when (state) {
                GrabAccessibilityService.GrabState.IDLE -> {
                    statusText?.text = "待启动"
                    statusDot?.setBackgroundColor(
                        android.graphics.Color.parseColor("#9E9E9E")
                    )
                }
                GrabAccessibilityService.GrabState.WATCHING -> {
                    statusText?.text = "监控中"
                    statusDot?.setBackgroundColor(
                        android.graphics.Color.parseColor("#2196F3")
                    )
                }
                GrabAccessibilityService.GrabState.GRABBING -> {
                    statusText?.text = "抢单中"
                    statusDot?.setBackgroundColor(
                        android.graphics.Color.parseColor("#FF9800")
                    )
                }
                GrabAccessibilityService.GrabState.SUCCESS -> {
                    statusText?.text = "抢单成功"
                    statusDot?.setBackgroundColor(
                        android.graphics.Color.parseColor("#4CAF50")
                    )
                }
                GrabAccessibilityService.GrabState.FAILED -> {
                    statusText?.text = "抢单失败"
                    statusDot?.setBackgroundColor(
                        android.graphics.Color.parseColor("#F44336")
                    )
                }
            }
        }
    }

    /**
     * 点击悬浮窗
     */
    private fun onFloatingViewClick() {
        // 点击可以跳转到主界面，或者展开更多信息
        // 这里简单处理：打开主界面
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        launchIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
    }

    /**
     * 创建前台服务通知
     */
    private fun createNotification(): Notification {
        // 创建通知渠道（Android 8.0+）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "悬浮窗服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示抢单状态悬浮窗"
                enableVibration(false)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("速抢助手")
            .setContentText("后台监控中...")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
