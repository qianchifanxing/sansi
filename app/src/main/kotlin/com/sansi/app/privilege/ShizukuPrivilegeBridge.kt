package com.sansi.app.privilege

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.sansi.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

enum class PrivilegeState {
    UNAVAILABLE,
    UNAUTHORIZED,
    READY,
}

class ShizukuPrivilegeBridge(private val context: Context) {

    private val _state = MutableStateFlow(PrivilegeState.UNAVAILABLE)
    val state: StateFlow<PrivilegeState> = _state.asStateFlow()

    private val _uid = MutableStateFlow<Int?>(null)
    val uid: StateFlow<Int?> = _uid.asStateFlow()

    @Volatile
    private var cachedService: IPrivilegedService? = null
    private val bindMutex = Mutex()
    private var pendingDeferred: CompletableDeferred<IPrivilegedService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PrivilegedUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("privilege")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val iface = if (service != null && service.pingBinder()) {
                IPrivilegedService.Stub.asInterface(service)
            } else {
                null
            }
            cachedService = iface
            pendingDeferred?.complete(iface)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            cachedService = null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        cachedService = null
        _uid.value = null
        _state.value = PrivilegeState.UNAVAILABLE
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            refreshState(overrideGranted = grantResult == PackageManager.PERMISSION_GRANTED)
        }

    fun init() {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshState()
    }

    fun refreshState(overrideGranted: Boolean? = null) {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            cachedService = null
            _uid.value = null
            _state.value = PrivilegeState.UNAVAILABLE
            return
        }
        val granted = overrideGranted ?: runCatching {
            if (Shizuku.isPreV11()) {
                false
            } else {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
        }.getOrDefault(false)

        if (granted) {
            _uid.value = runCatching { Shizuku.getUid() }.getOrNull()
            _state.value = PrivilegeState.READY
        } else {
            _uid.value = null
            _state.value = PrivilegeState.UNAUTHORIZED
        }
    }

    fun requestPermission(requestCode: Int = 1001) {
        runCatching {
            if (!Shizuku.pingBinder()) {
                refreshState()
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshState(overrideGranted = true)
            } else {
                Shizuku.requestPermission(requestCode)
            }
        }
    }

    /**
     * Zero-overhead top package lookup using ShizukuBinderWrapper(IActivityTaskManager),
     * falling back to UserService if direct hidden-API binder reflection is restricted by ROM.
     */
    suspend fun getTopPackageName(): String? = withContext(Dispatchers.IO) {
        if (_state.value != PrivilegeState.READY) return@withContext null

        // 1. Direct ShizukuBinderWrapper around activity_task
        val directAtm = runCatching {
            val raw = SystemServiceHelper.getSystemService("activity_task")
            if (raw != null) TopTaskResolver.resolveFromActivityTaskBinder(ShizukuBinderWrapper(raw)) else null
        }.getOrNull()
        if (!directAtm.isNullOrBlank()) return@withContext directAtm

        // 2. Direct ShizukuBinderWrapper around activity
        val directAm = runCatching {
            val raw = SystemServiceHelper.getSystemService("activity")
            if (raw != null) TopTaskResolver.resolveFromActivityManagerBinder(ShizukuBinderWrapper(raw)) else null
        }.getOrNull()
        if (!directAm.isNullOrBlank()) return@withContext directAm

        // 3. Fallback to UserService process
        runCatching { ensureUserService()?.topTaskPackage }.getOrNull()
    }

    suspend fun grantWriteSecureSettings(): Result<Unit> = withContext(Dispatchers.IO) {
        if (_state.value != PrivilegeState.READY) {
            return@withContext Result.failure(IllegalStateException("Shizuku 未就绪或未授权"))
        }
        return@withContext runCatching {
            val svc = ensureUserService()
                ?: error("无法绑定 Shizuku UserService，请确认 Shizuku 正常运行")
            val ok = svc.grantSelfPermissions(context.packageName)
            if (!ok) error("pm grant 执行失败，当前 Shizuku 权限可能受系统限制")
        }
    }

    suspend fun forceStopPackage(packageName: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (_state.value != PrivilegeState.READY) {
            return@withContext Result.failure(IllegalStateException("Shizuku 未就绪"))
        }
        return@withContext runCatching {
            val svc = ensureUserService() ?: error("Shizuku UserService 未连接")
            val ok = svc.forceStopPackage(packageName)
            if (!ok) error("am force-stop 执行失败")
        }
    }

    suspend fun pressHome(): Boolean = withContext(Dispatchers.IO) {
        if (_state.value != PrivilegeState.READY) return@withContext false
        runCatching { ensureUserService()?.pressHome() == true }.getOrDefault(false)
    }

    private suspend fun ensureUserService(): IPrivilegedService? {
        cachedService?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                return existing
            }
            cachedService = null
        }

        return bindMutex.withLock {
            cachedService?.let { existing ->
                if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                    return@withLock existing
                }
            }
            val deferred = CompletableDeferred<IPrivilegedService?>()
            pendingDeferred = deferred
            val bindTriggered = withContext(Dispatchers.Main) {
                runCatching {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                    true
                }.getOrDefault(false)
            }
            if (!bindTriggered) {
                pendingDeferred = null
                return@withLock null
            }
            val bound = withTimeoutOrNull(5_000L) { deferred.await() }
            pendingDeferred = null
            bound
        }
    }
}
