package com.lollipop.auditory.tool

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import com.lollipop.auditory.R
import com.lollipop.common.tools.LLog.Companion.registerLog

val LocalPermissionLauncher = staticCompositionLocalOf {
    PermissionLauncher.Delegate(null)
}

class PermissionLauncher(
    private val activity: ComponentActivity,
    private val onResultCallback: (StateMap) -> Unit
) {

    private val permissionList = listOf(
        Permission.ReadMedia,
        Permission.ReadVideo,
        Permission.Notification,
        Permission.LocalNetwork
    )

    private val requestPermissionLauncher by lazy {
        activity.registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            setResult(checkMusicPermission())
        }
    }

    val stateList = SnapshotStateList<PermissionResult>()
    private val isAllGrantedState = mutableStateOf(false)
    private val isAudioGrantedState = mutableStateOf(false)
    private val isVideoGrantedState = mutableStateOf(false)
    private val isNotificationGrantedState = mutableStateOf(false)
    private val isLocalNetworkGrantedState = mutableStateOf(false)

    val delegate by lazy {
        Delegate(this)
    }

    val isAllGranted: State<Boolean>
        get() {
            return isAllGrantedState
        }

    fun onCreate() {
        // 调用来初始化并且注册
        requestPermissionLauncher
    }

    fun onResume() {
        // 检查权限并更新状态
        setResult(checkMusicPermission())
    }

    /** 仅请求单个权限，供按功能启用与权限管理页使用。 */
    fun request(permission: Permission) {
        if (permission.check(activity)) {
            setResult(checkMusicPermission())
            return
        }
        requestPermissionLauncher.launch(arrayOf(permission.key))
    }

    fun request() {
        val request = mutableMapOf<String, Boolean>()
        val unGrantedList = mutableListOf<String>()
        permissionList.forEach { permission ->
            val check = permission.check(activity)
            request[permission.key] = check
            if (!check) {
                unGrantedList.add(permission.key)
            }
        }
        if (unGrantedList.isEmpty()) {
            val state = StateMap(request)
            setResult(state)
            return
        }
        requestPermissionLauncher.launch(unGrantedList.toTypedArray())
    }

    fun checkMusicPermission(): StateMap {
        val stateMap = mutableMapOf<String, Boolean>()
        permissionList.forEach { permission ->
            stateMap[permission.key] = permission.check(activity)
        }
        return StateMap(stateMap)
    }

    private fun onResult(stateMap: StateMap) {
        setResult(stateMap)
    }

    private fun setResult(state: StateMap) {
        val temp = mutableListOf<PermissionResult>()
        permissionList.forEach { permission ->
            temp.add(PermissionResult(permission.isGranted(state), permission))
        }
        stateList.clear()
        stateList.addAll(temp)
        isAllGrantedState.value = temp.all { it.isGranted }
        isAudioGrantedState.value = Permission.ReadMedia.isGranted(state)
        isVideoGrantedState.value = Permission.ReadVideo.isGranted(state)
        isNotificationGrantedState.value = Permission.Notification.isGranted(state)
        isLocalNetworkGrantedState.value = Permission.LocalNetwork.isGranted(state)
        onResultCallback(state)
    }

    class Delegate(
        val launcher: PermissionLauncher?
    ) {

        val stateList: SnapshotStateList<PermissionResult>
            get() {
                return launcher?.stateList ?: SnapshotStateList()
            }

        val isAllGranted: State<Boolean>
            get() {
                return launcher?.isAllGranted ?: mutableStateOf(false)
            }

        val isAudioGranted: State<Boolean>
            get() {
                return launcher?.isAudioGrantedState ?: mutableStateOf(false)
            }

        val isVideoGranted: State<Boolean>
            get() {
                return launcher?.isVideoGrantedState ?: mutableStateOf(false)
            }

        val isNotificationGranted: State<Boolean>
            get() {
                return launcher?.isNotificationGrantedState ?: mutableStateOf(false)
            }

        val isLocalNetworkGranted: State<Boolean>
            get() {
                return launcher?.isLocalNetworkGrantedState ?: mutableStateOf(false)
            }

        fun launch() {
            launcher?.request()
        }

        fun request(permission: Permission) {
            launcher?.request(permission)
        }

    }

    sealed class Permission(
        val minSdkVersion: Int = 0,
        val maxSdkVersion: Int = Int.MAX_VALUE
    ) {
        abstract val key: String
        abstract val labelRes: Int
        abstract val explanationRes: Int

        protected val log by lazy {
            registerLog("Permission")
        }

        fun isGranted(stateMap: StateMap): Boolean {
            if (minSdkVersion > Build.VERSION.SDK_INT) {
                return true
            }
            if (maxSdkVersion < Build.VERSION.SDK_INT) {
                return true
            }
            return stateMap.state[key] ?: false
        }

        fun check(context: Context): Boolean {
            if (minSdkVersion > Build.VERSION.SDK_INT) {
                return true
            }
            if (maxSdkVersion < Build.VERSION.SDK_INT) {
                return true
            }
            return ContextCompat.checkSelfPermission(
                context,
                key
            ) == PackageManager.PERMISSION_GRANTED
        }

        open fun settingsPage(context: Context) {
            openAppDetailsSettings(context)
        }

        protected fun openAppDetailsSettings(context: Context) {
            try {
                val intent = Intent().apply {
                    action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                    // 核心：使用 package 协议包裹你当前 App 的包名
                    data = Uri.fromParts("package", context.packageName, null)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                log.e("openAppDetailsSettings", e)
            }
        }

        object ReadMedia : Permission() {

            override val key: String
                get() {
                    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_AUDIO // Android 13+
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE // Android 12 及以下
                    }
                }

            override val labelRes: Int
                get() {
                    return R.string.title_permission_read_media_audio
                }

            override val explanationRes: Int
                get() {
                    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        R.string.info_permission_read_media_audio_explanation
                    } else {
                        R.string.info_permission_read_external_storage_explanation
                    }
                }

        }


        object ReadVideo : Permission() {

            override val key: String
                get() {
                    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_VIDEO
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                }

            override val labelRes: Int
                get() {
                    return R.string.title_permission_read_media_video
                }

            override val explanationRes: Int
                get() {
                    return R.string.info_permission_read_media_video_explanation
                }

        }

        object Notification : Permission(
            minSdkVersion = Build.VERSION_CODES.TIRAMISU
        ) {
            override val key: String
                @RequiresApi(Build.VERSION_CODES.TIRAMISU)
                get() {
                    return Manifest.permission.POST_NOTIFICATIONS
                }

            override val labelRes: Int
                get() {
                    return R.string.title_permission_notification
                }

            override val explanationRes: Int
                get() {
                    return R.string.info_permission_notification_explanation
                }

            override fun settingsPage(context: Context) {
                try {
                    val intent = Intent().apply {
                        // Android 8.0 及以上，直接定位到当前应用的通知开关页
                        action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        // 在 Activity 之外（如 Service 或 Dialog 回调中）启动时需要加这个 Flag
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    log.e("settingsPage", e)
                    // 防止极少数魔改系统无法识别，降级跳转到“应用详情页”
                    openAppDetailsSettings(context)
                }
            }

        }

        object LocalNetwork : Permission(minSdkVersion = Build.VERSION_CODES.BAKLAVA + 1) {
            override val key: String
                get() = Manifest.permission.ACCESS_LOCAL_NETWORK

            override val labelRes: Int
                get() = R.string.title_permission_local_network

            override val explanationRes: Int
                get() = R.string.info_permission_local_network_explanation
        }

    }

    class StateMap(
        state: Map<String, Boolean>
    ) {

        val state: Map<String, Boolean> = HashMap(state)

        val isGranted: Boolean by lazy {
            state.values.all { it }
        }

    }

    class PermissionResult(
        val isGranted: Boolean,
        val permission: Permission
    )

}