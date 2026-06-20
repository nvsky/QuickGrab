@file:OptIn(ExperimentalMaterial3Api::class)

package com.quickgrab.assistant.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickgrab.assistant.service.GrabAccessibilityService
import com.quickgrab.assistant.statistics.GrabStatistics
import com.quickgrab.assistant.util.AccessibilityHelper
import com.quickgrab.assistant.util.PrefManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 主界面
 */
class MainActivity : ComponentActivity() {

    private lateinit var prefManager: PrefManager
    private lateinit var statistics: GrabStatistics

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefManager = PrefManager.getInstance(this)
        statistics = GrabStatistics.getInstance(this)

        setContent {
            MaterialTheme {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 刷新服务状态
    }

    @Composable
    fun MainScreen() {
        val scope = rememberCoroutineScope()

        // 状态
        var isServiceRunning by remember {
            mutableStateOf(GrabAccessibilityService.isServiceRunning)
        }
        var grabState by remember {
            mutableStateOf(GrabAccessibilityService.grabState)
        }
        var todayGrabbed by remember { mutableIntStateOf(0) }
        var todayAttempt by remember { mutableIntStateOf(0) }
        var totalSuccess by remember { mutableIntStateOf(0) }
        var totalAttempt by remember { mutableIntStateOf(0) }
        var hasOverlayPermission by remember {
            mutableStateOf(canDrawOverlays())
        }
        var hasAccessibilityPermission by remember {
            mutableStateOf(AccessibilityHelper.isAccessibilityEnabled(this))
        }

        // 监听服务状态变化
        LaunchedEffect(Unit) {
            // 设置监听器
            GrabAccessibilityService.serviceListener =
                object : GrabAccessibilityService.ServiceListener {
                    override fun onStateChanged(state: GrabAccessibilityService.GrabState) {
                        isServiceRunning = GrabAccessibilityService.isServiceRunning
                        grabState = state
                    }

                    override fun onOrderDetected(order: com.quickgrab.assistant.model.OrderInfo) {}

                    override fun onGrabSuccess(order: com.quickgrab.assistant.model.OrderInfo) {
                        scope.launch {
                            todayGrabbed = prefManager.todayGrabbedCount.first()
                            // 刷新统计数据
                            val stats = statistics.statisticsData.first()
                            todayAttempt = stats.todayAttempt
                            totalSuccess = stats.totalSuccess
                            totalAttempt = stats.totalAttempt
                        }
                    }

                    override fun onGrabFailed(reason: String) {
                        scope.launch {
                            // 刷新统计数据
                            val stats = statistics.statisticsData.first()
                            todayAttempt = stats.todayAttempt
                            totalSuccess = stats.totalSuccess
                            totalAttempt = stats.totalAttempt
                        }
                    }
                }

            // 加载今日抢单数量
            todayGrabbed = prefManager.todayGrabbedCount.first()
            // 加载统计数据
            val stats = statistics.statisticsData.first()
            todayAttempt = stats.todayAttempt
            totalSuccess = stats.totalSuccess
            totalAttempt = stats.totalAttempt
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("速抢助手", color = Color.White, fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFFF6B35)
                    )
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(24.dp))

                // 状态卡片
                StatusCard(
                    isRunning = isServiceRunning,
                    grabState = grabState,
                    todayGrabbed = todayGrabbed,
                    todayAttempt = todayAttempt,
                    totalSuccess = totalSuccess,
                    totalAttempt = totalAttempt
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 权限检查
                PermissionCheckCard(
                    hasOverlayPermission = hasOverlayPermission,
                    hasAccessibilityPermission = hasAccessibilityPermission,
                    onGrantOverlay = { requestOverlayPermission() },
                    onGrantAccessibility = { AccessibilityHelper.openAccessibilitySettings(this@MainActivity) }
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 主按钮：启动/停止服务
                val allPermissionsGranted = hasOverlayPermission && hasAccessibilityPermission

                Button(
                    onClick = {
                        if (isServiceRunning) {
                            // 停止服务
                            stopService(Intent(this@MainActivity, GrabAccessibilityService::class.java))
                            isServiceRunning = false
                            Toast.makeText(this@MainActivity, "服务已停止", Toast.LENGTH_SHORT).show()
                        } else if (allPermissionsGranted) {
                            // 启动服务 - 无障碍服务需要用户手动开启
                            // 这里只能提示用户去开启
                            if (AccessibilityHelper.isAccessibilityEnabled(this@MainActivity)) {
                                // 服务已经在系统中启用了，我们可以触发一下
                                Toast.makeText(this@MainActivity, "服务已启动，请切换到货运App", Toast.LENGTH_SHORT).show()
                                isServiceRunning = true
                            } else {
                                AccessibilityHelper.openAccessibilitySettings(this@MainActivity)
                                Toast.makeText(this@MainActivity, "请在设置中开启速抢助手的无障碍权限", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(this@MainActivity, "请先授予必要权限", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isServiceRunning) Color(0xFFF44336) else Color(0xFFFF6B35)
                    )
                ) {
                    Text(
                        text = if (isServiceRunning) "停止抢单服务" else "启动抢单服务",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 设置按钮
                OutlinedButton(
                    onClick = {
                        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text("筛选设置", fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.weight(1f))

                // 提示文本
                Text(
                    text = "提示：请先开启无障碍权限和悬浮窗权限，\n然后打开目标货运App即可自动监控",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    lineHeight = 18.sp
                )
            }
        }
    }

    @Composable
    fun StatusCard(
        isRunning: Boolean,
        grabState: GrabAccessibilityService.GrabState,
        todayGrabbed: Int,
        todayAttempt: Int,
        totalSuccess: Int,
        totalAttempt: Int
    ) {
        val todaySuccessRate = if (todayAttempt > 0) {
            (todayGrabbed * 100f / todayAttempt).toInt()
        } else {
            0
        }
        val totalSuccessRate = if (totalAttempt > 0) {
            (totalSuccess * 100f / totalAttempt).toInt()
        } else {
            0
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFFFFF3E0)
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 状态点
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                color = if (isRunning) Color(0xFF4CAF50) else Color(0xFF9E9E9E),
                                shape = CircleShape
                            )
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = if (isRunning) "服务运行中" else "服务未启动",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRunning) Color(0xFF4CAF50) else Color(0xFF9E9E9E)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 当前状态
                Text(
                    text = "当前状态：${getStateText(grabState)}",
                    fontSize = 14.sp,
                    color = Color(0xFF666666)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 今日统计
                Text(
                    text = "今日统计",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF333333)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    StatItem("今日抢单", "$todayAttempt 次")
                    StatItem("成功", "$todayGrabbed 单")
                    StatItem("成功率", "$todaySuccessRate%")
                }

                Spacer(modifier = Modifier.height(12.dp))

                Divider()

                Spacer(modifier = Modifier.height(12.dp))

                // 累计统计
                Text(
                    text = "累计统计",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF333333)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    StatItem("总抢单", "$totalAttempt 次")
                    StatItem("总成功", "$totalSuccess 单")
                    StatItem("成功率", "$totalSuccessRate%")
                }
            }
        }
    }

    @Composable
    fun StatItem(label: String, value: String) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFF6B35)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                color = Color(0xFF999999)
            )
        }
    }

    @Composable
    fun PermissionCheckCard(
        hasOverlayPermission: Boolean,
        hasAccessibilityPermission: Boolean,
        onGrantOverlay: () -> Unit,
        onGrantAccessibility: () -> Unit
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "必要权限",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 悬浮窗权限
                PermissionItem(
                    title = "悬浮窗权限",
                    description = "用于显示抢单状态悬浮球",
                    isGranted = hasOverlayPermission,
                    onClick = onGrantOverlay
                )

                Divider(modifier = Modifier.padding(vertical = 8.dp))

                // 无障碍权限
                PermissionItem(
                    title = "无障碍权限",
                    description = "用于识别界面内容和自动操作",
                    isGranted = hasAccessibilityPermission,
                    onClick = onGrantAccessibility
                )
            }
        }
    }

    @Composable
    fun PermissionItem(
        title: String,
        description: String,
        isGranted: Boolean,
        onClick: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (!isGranted) onClick() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(
                        color = if (isGranted) Color(0xFF4CAF50) else Color(0xFFFF9800),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isGranted) "✓" else "!",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = Color(0xFF999999)
                )
            }

            if (!isGranted) {
                Text(
                    text = "去开启",
                    fontSize = 12.sp,
                    color = Color(0xFFFF6B35)
                )
            }
        }
    }

    private fun getStateText(state: GrabAccessibilityService.GrabState): String {
        return when (state) {
            GrabAccessibilityService.GrabState.IDLE -> "待机中"
            GrabAccessibilityService.GrabState.WATCHING -> "监控中"
            GrabAccessibilityService.GrabState.GRABBING -> "抢单中..."
            GrabAccessibilityService.GrabState.SUCCESS -> "抢单成功！"
            GrabAccessibilityService.GrabState.FAILED -> "抢单失败"
        }
    }

    private fun canDrawOverlays(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }
}
