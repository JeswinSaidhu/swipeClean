package com.local.swipeclean.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.local.swipeclean.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    BINDING,
    CONNECTED,
    DISCONNECTED
}

class ShizukuConnectionManager(private val appContext: Context) {

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _wasEverConnected = MutableStateFlow(false)
    val wasEverConnected: StateFlow<Boolean> = _wasEverConnected.asStateFlow()

    @Volatile
    private var service: IPrivilegedFileService? = null
    private var pendingBind: CompletableDeferred<IPrivilegedFileService?>? = null
    private val bindMutex = Mutex()
    private var listenersRegistered = false

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, PrivilegedFileService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("privileged_file_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val bound = if (binder != null && binder.pingBinder()) {
                IPrivilegedFileService.Stub.asInterface(binder)
            } else {
                null
            }
            service = bound
            if (bound != null) {
                _wasEverConnected.value = true
                _status.value = ShizukuStatus.CONNECTED
            } else {
                _status.value = ShizukuStatus.DISCONNECTED
            }
            pendingBind?.complete(bound)
            pendingBind = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            _status.value = if (isBinderAlive()) {
                ShizukuStatus.DISCONNECTED
            } else {
                ShizukuStatus.NOT_RUNNING
            }
            pendingBind?.complete(null)
            pendingBind = null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
        if (hasShizukuPermission()) {
            triggerBind()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        pendingBind?.complete(null)
        pendingBind = null
        _status.value = if (_wasEverConnected.value) {
            ShizukuStatus.DISCONNECTED
        } else {
            ShizukuStatus.NOT_RUNNING
        }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    triggerBind()
                } else {
                    _status.value = ShizukuStatus.PERMISSION_REQUIRED
                }
            }
        }

    fun startObserving() {
        if (listenersRegistered) {
            refreshStatus()
            return
        }
        listenersRegistered = true
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    fun stopObserving() {
        if (!listenersRegistered) return
        listenersRegistered = false
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
    }

    fun refreshStatus() {
        if (!isShizukuInstalled()) {
            service = null
            _status.value = ShizukuStatus.NOT_INSTALLED
            return
        }
        if (!isBinderAlive()) {
            service = null
            _status.value = if (_wasEverConnected.value) {
                ShizukuStatus.DISCONNECTED
            } else {
                ShizukuStatus.NOT_RUNNING
            }
            return
        }
        if (!hasShizukuPermission()) {
            service = null
            _status.value = ShizukuStatus.PERMISSION_REQUIRED
            return
        }
        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            _status.value = ShizukuStatus.CONNECTED
        } else {
            service = null
            triggerBind()
        }
    }

    fun requestPermission() {
        if (!isBinderAlive()) {
            refreshStatus()
            return
        }
        if (Shizuku.isPreV11()) {
            _status.value = ShizukuStatus.NOT_RUNNING
            return
        }
        if (hasShizukuPermission()) {
            triggerBind()
        } else {
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
        }
    }

    fun triggerBind() {
        if (!isBinderAlive() || !hasShizukuPermission()) {
            refreshStatus()
            return
        }
        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            _status.value = ShizukuStatus.CONNECTED
            return
        }
        _status.value = ShizukuStatus.BINDING
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (_: Throwable) {
            service = null
            _status.value = ShizukuStatus.DISCONNECTED
            pendingBind?.complete(null)
            pendingBind = null
        }
    }

    suspend fun getOrBindService(timeoutMs: Long = 5_000L): IPrivilegedFileService? {
        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            return current
        }
        if (!isBinderAlive() || !hasShizukuPermission()) {
            refreshStatus()
            return null
        }
        val deferred = bindMutex.withLock {
            val rechecked = service
            if (rechecked != null && rechecked.asBinder().pingBinder()) {
                return rechecked
            }
            val existing = pendingBind
            if (existing != null && !existing.isCompleted) {
                existing
            } else {
                val created = CompletableDeferred<IPrivilegedFileService?>()
                pendingBind = created
                _status.value = ShizukuStatus.BINDING
                try {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                } catch (_: Throwable) {
                    created.complete(null)
                    pendingBind = null
                    _status.value = ShizukuStatus.DISCONNECTED
                }
                created
            }
        }
        return withTimeoutOrNull(timeoutMs) { deferred.await() }
    }

    fun unbind() {
        try {
            if (isBinderAlive()) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        } catch (_: Throwable) {
            // Ignore unbind errors during shutdown.
        } finally {
            service = null
        }
    }

    fun isShizukuInstalled(): Boolean {
        return try {
            appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun isBinderAlive(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    private fun hasShizukuPermission(): Boolean = try {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4091
    }
}
