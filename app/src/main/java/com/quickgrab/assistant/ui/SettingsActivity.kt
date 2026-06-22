@file:OptIn(ExperimentalMaterial3Api::class)

package com.quickgrab.assistant.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.quickgrab.assistant.model.FilterConfig
import com.quickgrab.assistant.util.PrefManager
import kotlinx.coroutines.launch

/**
 * 设置界面
 * 用户可以在这里配置筛选条件
 */
class SettingsActivity : ComponentActivity() {

    private lateinit var prefManager: PrefManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefManager = PrefManager.getInstance(this)

        setContent {
            MaterialTheme {
                SettingsScreen()
            }
        }
    }

    @Composable
    fun SettingsScreen() {
        val scope = rememberCoroutineScope()

        // 配置状态
        var config by remember {
            mutableStateOf(FilterConfig())
        }

        // 加载配置
        LaunchedEffect(Unit) {
            prefManager.filterConfig.collect {
                config = it
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("筛选设置", color = Color.White, fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFFF6B35)
                    ),
                    navigationIcon = {
                        TextButton(onClick = { finish() }) {
                            Text("返回", color = Color.White)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
            ) {
                // 自动抢单开关
                SwitchSettingItem(
                    title = "自动抢单",
                    description = "开启后自动识别优质订单并抢单",
                    checked = config.autoGrabEnabled,
                    onCheckedChange = { newValue ->
                        config = config.copy(autoGrabEnabled = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 最低订单金额
                NumberInputSettingItem(
                    title = "最低订单金额",
                    description = "只抢金额大于此值的订单（元）",
                    value = config.minOrderAmount,
                    suffix = "元",
                    onValueChanged = { newValue ->
                        config = config.copy(minOrderAmount = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 最远取货距离
                NumberInputSettingItem(
                    title = "最远取货距离",
                    description = "只抢取货距离小于此值的订单（公里）",
                    value = config.maxPickupDistance,
                    suffix = "公里",
                    onValueChanged = { newValue ->
                        config = config.copy(maxPickupDistance = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 最低每公里单价
                NumberInputSettingItem(
                    title = "最低每公里单价",
                    description = "只抢每公里单价高于此值的订单（元/公里）",
                    value = config.minPricePerKm,
                    suffix = "元/公里",
                    onValueChanged = { newValue ->
                        config = config.copy(minPricePerKm = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 抢单延迟
                NumberInputSettingItem(
                    title = "抢单延迟",
                    description = "检测到订单后延迟多久抢单（毫秒），设为0最快",
                    value = config.grabDelayMs.toDouble(),
                    suffix = "毫秒",
                    onValueChanged = { newValue ->
                        config = config.copy(grabDelayMs = newValue.toLong())
                        saveConfig(config)
                    }
                )

                Divider()

                // 震动提示
                SwitchSettingItem(
                    title = "抢单成功震动",
                    description = "抢单成功时震动提示",
                    checked = config.vibrateOnSuccess,
                    onCheckedChange = { newValue ->
                        config = config.copy(vibrateOnSuccess = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 目标应用
                TextSettingItem(
                    title = "目标应用包名",
                    description = "指定要监控的应用包名，留空则监控当前前台应用",
                    value = config.targetPackageName,
                    hint = "如：com.huolala.driver",
                    onValueChanged = { newValue ->
                        config = config.copy(targetPackageName = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // App适配类型
                AppTypeSettingItem(
                    title = "App适配类型",
                    description = "选择目标货运App类型，以获得更好的识别效果",
                    selectedType = config.targetAppType,
                    onTypeSelected = { type ->
                        config = config.copy(targetAppType = type)
                        saveConfig(config)
                    }
                )

                Divider()

                // 语音播报设置标题
                Text(
                    text = "语音播报",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF6B35)
                )

                // 语音播报总开关
                SwitchSettingItem(
                    title = "语音播报",
                    description = "抢单成功/失败时语音播报",
                    checked = config.ttsEnabled,
                    onCheckedChange = { newValue ->
                        config = config.copy(ttsEnabled = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 播报新订单
                SwitchSettingItem(
                    title = "新订单播报",
                    description = "发现新订单时播报订单信息",
                    checked = config.ttsSpeakNewOrder,
                    onCheckedChange = { newValue ->
                        config = config.copy(ttsSpeakNewOrder = newValue)
                        saveConfig(config)
                    }
                )

                Divider()

                // 播报抢单成功
                SwitchSettingItem(
                    title = "抢单成功播报",
                    description = "抢单成功时播报结果",
                    checked = config.ttsSpeakSuccess,
                    onCheckedChange = { newValue ->
                        config = config.copy(ttsSpeakSuccess = newValue)
                        saveConfig(config)
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 保存按钮
                Button(
                    onClick = {
                        scope.launch {
                            prefManager.saveFilterConfig(config)
                            // 刷新服务配置
                            // GrabAccessibilityService 会自动监听配置变化
                            finish()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("保存设置", fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    private fun saveConfig(config: FilterConfig) {
        lifecycleScope.launch {
            prefManager.saveFilterConfig(config)
        }
    }

    // ========== 设置项组件 ==========

    @Composable
    fun SwitchSettingItem(
        title: String,
        description: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = Color(0xFF999999)
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFFFF6B35),
                    checkedTrackColor = Color(0xFFFFCCBC)
                )
            )
        }
    }

    @Composable
    fun NumberInputSettingItem(
        title: String,
        description: String,
        value: Double,
        suffix: String,
        onValueChanged: (Double) -> Unit
    ) {
        var text by remember(value) {
            mutableStateOf(if (value == 0.0) "" else value.toString())
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = Color(0xFF999999)
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { newValue ->
                    text = newValue
                    newValue.toDoubleOrNull()?.let { onValueChanged(it) }
                },
                modifier = Modifier.width(120.dp),
                label = { Text(suffix, fontSize = 12.sp) },
                singleLine = true
            )
        }
    }

    @Composable
    fun TextSettingItem(
        title: String,
        description: String,
        value: String,
        hint: String,
        onValueChanged: (String) -> Unit
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                fontSize = 12.sp,
                color = Color(0xFF999999)
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = value,
                onValueChange = onValueChanged,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(hint, fontSize = 12.sp) },
                singleLine = true
            )
        }
    }

    @Composable
    fun AppTypeSettingItem(
        title: String,
        description: String,
        selectedType: String,
        onTypeSelected: (String) -> Unit
    ) {
        val appTypes = listOf(
            "auto" to "自动识别",
            "huolala" to "货拉拉",
            "kuaigou" to "快狗打车"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                fontSize = 12.sp,
                color = Color(0xFF999999)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 选项按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                appTypes.forEach { (type, label) ->
                    val isSelected = selectedType == type
                    FilterChip(
                        selected = isSelected,
                        onClick = { onTypeSelected(type) },
                        label = {
                            Text(
                                text = label,
                                fontSize = 13.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFF6B35),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }
    }
}
