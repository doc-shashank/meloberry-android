package com.meloberry.android.data.source.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import com.meloberry.android.domain.model.DiscoveredDesktop
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.Inet4Address
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

interface MdnsDesktopDiscovery {
    val discovered: StateFlow<List<DiscoveredDesktop>>
    fun start(onResolved: ((DiscoveredDesktop) -> Unit)? = null)
    fun stop()
}

@Singleton
class AndroidMdnsDesktopDiscovery @Inject constructor(
    @ApplicationContext private val context: Context
) : MdnsDesktopDiscovery {
    companion object {
        const val SERVICE_TYPE = "_meloberry._tcp."
    }

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val isDiscovering = AtomicBoolean(false)
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var onMatchCallback: ((DiscoveredDesktop) -> Unit)? = null

    private val resolveLock = Any()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolveInFlight = false
    private val activeServiceCallbacks = mutableListOf<Any>()
    private val callbackExecutor by lazy { Executors.newSingleThreadExecutor() }

    private val _discovered = MutableStateFlow<List<DiscoveredDesktop>>(emptyList())
    override val discovered: StateFlow<List<DiscoveredDesktop>> = _discovered.asStateFlow()

    override fun start(onResolved: ((DiscoveredDesktop) -> Unit)?) {
        onMatchCallback = onResolved
        val manager = nsdManager ?: return
        if (!isDiscovering.compareAndSet(false, true)) return

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    registerServiceInfoCallbackApi34(manager, service)
                } else {
                    enqueueLegacyResolve(manager, service)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _discovered.update { list -> list.filterNot { it.serviceName == service.serviceName } }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                isDiscovering.set(false)
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                isDiscovering.set(false)
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                isDiscovering.set(false)
            }
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            isDiscovering.set(false)
        }
    }

    override fun stop() {
        val manager = nsdManager ?: return
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null && isDiscovering.getAndSet(false)) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }

        synchronized(resolveLock) {
            resolveQueue.clear()
            resolveInFlight = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                unregisterAllServiceCallbacksApi34(manager)
            } else {
                activeServiceCallbacks.clear()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun registerServiceInfoCallbackApi34(manager: NsdManager, service: NsdServiceInfo) {
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                synchronized(resolveLock) { activeServiceCallbacks.remove(this) }
            }

            override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                val hostAddr = serviceInfo.hostAddresses
                    .firstOrNull { it is Inet4Address }?.hostAddress
                    ?: serviceInfo.hostAddresses.firstOrNull()?.hostAddress
                    ?: return
                publishResolvedService(serviceInfo, hostAddr)
            }

            override fun onServiceLost() {
                _discovered.update { list -> list.filterNot { it.serviceName == service.serviceName } }
            }

            override fun onServiceInfoCallbackUnregistered() {
                synchronized(resolveLock) { activeServiceCallbacks.remove(this) }
            }
        }

        synchronized(resolveLock) {
            activeServiceCallbacks.add(callback)
        }
        runCatching {
            manager.registerServiceInfoCallback(service, callbackExecutor, callback)
        }.onFailure {
            synchronized(resolveLock) { activeServiceCallbacks.remove(callback) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun unregisterAllServiceCallbacksApi34(manager: NsdManager) {
        val snapshot = activeServiceCallbacks.toList()
        activeServiceCallbacks.clear()
        for (cb in snapshot) {
            val typed = cb as? NsdManager.ServiceInfoCallback ?: continue
            runCatching { manager.unregisterServiceInfoCallback(typed) }
        }
    }

    private fun enqueueLegacyResolve(manager: NsdManager, service: NsdServiceInfo) {
        val next = synchronized(resolveLock) {
            if (resolveQueue.none { it.serviceName == service.serviceName }) {
                resolveQueue.addLast(service)
            }
            if (resolveInFlight) {
                null
            } else {
                resolveInFlight = true
                resolveQueue.pollFirst()
            }
        } ?: return

        resolveLegacySingle(manager, next)
    }

    private fun advanceLegacyResolveQueue(manager: NsdManager) {
        val next = synchronized(resolveLock) {
            val polled = resolveQueue.pollFirst()
            if (polled == null) {
                resolveInFlight = false
            }
            polled
        } ?: return

        resolveLegacySingle(manager, next)
    }

    @Suppress("DEPRECATION")
    private fun resolveLegacySingle(manager: NsdManager, service: NsdServiceInfo) {
        val started = runCatching {
            manager.resolveService(
                service,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        advanceLegacyResolveQueue(manager)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostAddr = serviceInfo.host?.hostAddress
                        if (hostAddr != null) {
                            publishResolvedService(serviceInfo, hostAddr)
                        }
                        advanceLegacyResolveQueue(manager)
                    }
                }
            )
        }
        if (started.isFailure) {
            advanceLegacyResolveQueue(manager)
        }
    }

    private fun publishResolvedService(serviceInfo: NsdServiceInfo, hostAddr: String) {
        val fpPrefix = serviceInfo.attributes["fp"]
            ?.toString(Charsets.UTF_8)
            ?.lowercase()
            .orEmpty()
        val displayName = serviceInfo.attributes["name"]
            ?.toString(Charsets.UTF_8)
            ?.takeIf { it.isNotBlank() }
            ?: serviceInfo.serviceName

        val item = DiscoveredDesktop(
            serviceName = serviceInfo.serviceName,
            displayName = displayName,
            host = hostAddr,
            port = serviceInfo.port,
            fingerprintPrefix = fpPrefix
        )

        _discovered.update { list ->
            (list.filterNot { it.serviceName == item.serviceName } + item)
                .sortedBy { it.displayName }
        }
        onMatchCallback?.invoke(item)
    }
}
