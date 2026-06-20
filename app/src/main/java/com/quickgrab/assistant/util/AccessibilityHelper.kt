package com.quickgrab.assistant.util

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.quickgrab.assistant.service.GrabAccessibilityService

/**
 * 无障碍服务工具类
 * 包含权限检查、服务状态判断、节点查找等工具方法
 */
object AccessibilityHelper {

    private const val TAG = "AccessibilityHelper"

    /**
     * 检查无障碍服务是否已开启
     */
    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        if (TextUtils.isEmpty(enabledServices)) {
            return false
        }

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)

        while (colonSplitter.hasNext()) {
            val componentName = colonSplitter.next()
            val enabledService = ComponentName.unflattenFromString(componentName)
            if (enabledService != null && enabledService.packageName == context.packageName) {
                return true
            }
        }
        return false
    }

    /**
     * 打开无障碍设置页面
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * 从根节点递归查找所有包含指定文本的节点
     */
    fun findNodesByText(root: AccessibilityNodeInfo?, text: String): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        if (root == null) return result

        // 查找精确匹配的
        val exactMatches = root.findAccessibilityNodeInfosByText(text)
        result.addAll(exactMatches)

        return result
    }

    /**
     * 查找所有可点击的节点
     */
    fun findClickableNodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        if (root == null) return result

        traverseAllNodes(root) { node ->
            if (node.isClickable) {
                result.add(node)
            }
            true // 继续遍历
        }

        return result
    }

    /**
     * 根据关键词查找按钮（抢单按钮）
     */
    fun findGrabButton(
        root: AccessibilityNodeInfo?,
        keywords: List<String>
    ): AccessibilityNodeInfo? {
        if (root == null) return null

        var result: AccessibilityNodeInfo? = null

        traverseAllNodes(root) { node ->
            val nodeText = node.text?.toString() ?: ""
            val nodeDesc = node.contentDescription?.toString() ?: ""

            // 检查文本或描述是否包含关键词
            val matched = keywords.any { keyword ->
                nodeText.contains(keyword) || nodeDesc.contains(keyword)
            }

            if (matched && node.isClickable) {
                result = node
                return@traverseAllNodes false // 找到就停止
            }
            true
        }

        return result
    }

    /**
     * 递归遍历所有节点
     * @param root 根节点
     * @param action 对每个节点执行的操作，返回false表示停止遍历
     */
    fun traverseAllNodes(
        root: AccessibilityNodeInfo?,
        action: (AccessibilityNodeInfo) -> Boolean
    ) {
        if (root == null) return

        // 先处理当前节点
        if (!action(root)) {
            return
        }

        // 再处理子节点
        for (i in 0 until root.childCount) {
            val child = root.getChild(i)
            child?.let {
                traverseAllNodes(it, action)
            }
        }
    }

    /**
     * 获取节点的完整文本（包括所有子节点的文本）
     * 用于识别订单卡片
     */
    fun getNodeFullText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""

        val sb = StringBuilder()

        traverseAllNodes(node) { child ->
            child.text?.let { text ->
                if (text.isNotEmpty()) {
                    sb.append(text).append(" ")
                }
            }
            true
        }

        return sb.toString().trim()
    }

    /**
     * 执行点击操作
     * 优先使用节点本身的点击，不行再用手势点击
     */
    fun performClick(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        return try {
            if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                // 找父节点中可点击的
                var parent = node.parent
                while (parent != null) {
                    if (parent.isClickable) {
                        return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    parent = parent.parent
                }
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "performClick error: ${e.message}")
            false
        }
    }

    /**
     * 使用手势点击指定坐标（Android 7.0+支持）
     * 更精准，不容易被检测
     */
    fun performGestureClick(
        service: AccessibilityService,
        x: Int,
        y: Int
    ): Boolean {
        return try {
            // 构建一个点击手势路径
            val path = android.graphics.Path()
            path.moveTo(x.toFloat(), y.toFloat())

            val gestureBuilder = android.accessibilityservice.GestureDescription.StrokeDescription(
                path, 0, 100
            )
            val gesture = android.accessibilityservice.GestureDescription.Builder()
                .addStroke(gestureBuilder)
                .build()

            service.dispatchGesture(gesture, null, null)
            true
        } catch (e: Exception) {
            Log.e(TAG, "performGestureClick error: ${e.message}")
            false
        }
    }

    /**
     * 获取节点在屏幕上的位置
     */
    fun getNodeBounds(node: AccessibilityNodeInfo?): android.graphics.Rect? {
        if (node == null) return null
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        return rect
    }
}
