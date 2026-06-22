package com.quickgrab.assistant.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.quickgrab.assistant.service.FloatingWindowService
import com.quickgrab.assistant.util.PrefManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 开机自启动接收器
 * 手机开机后自动启动抢单服务（如果用户开启了自动启动）
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Log.d(TAG, "收到开机/更新广播，准备启动服务")

                // 检查用户是否开启了自动抢单
                scope.launch {
                    val prefManager = PrefManager.getInstance(context)
                    val config = prefManager.filterConfig.first()

                    if (config.autoGrabEnabled) {
                        // 用户开启了自动抢单，启动悬浮窗服务
                        // 注意：无障碍服务需要用户手动开启，这里只启动悬浮窗提示
                        try {
                            val serviceIntent = Intent(context, FloatingWindowService::class.java)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(serviceIntent)
                            } else {
                                context.startService(serviceIntent)
                            }
                            Log.d(TAG, "悬浮窗服务已启动")
                        } catch (e: Exception) {
                            Log.e(TAG, "启动服务失败: ${e.message}")
                        }
                    }
                }
            }
        }
    }
}
