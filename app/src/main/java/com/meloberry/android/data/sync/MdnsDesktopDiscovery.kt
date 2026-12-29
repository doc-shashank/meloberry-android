package com.meloberry.android.data.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredDesktop(
    val serviceName: String,
    val displayName: String,
    val host: String,
    val port: Int,
    val fingerprintPrefix: String
)

@Singleton
class MdnsDesktopDiscovery @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val SERVICE_TYPE = "_meloberry._tcp."
    }

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val isDiscovering = AtomicBoolean(false)
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var onMatchCallback: ((DiscoveredDesktop) -> Unit)? = null

    private val _discovered = MutableStateFlow<List<DiscoveredDesktop>>(emptyList())
    val discovered: StateFlow<List<DiscoveredDesktop>> = _discovered.asStateFlow()

    fun start(onResolved: ((DiscoveredDesktop) -> Unit)? = null) {
        onMatchCallback = onResolved
        val manager = nsdManager ?: return
        if (!isDiscovering.compareAndSet(false, true)) return

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                resolveCompat(manager, service)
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

    fun stop() {
        val manager = nsdManager ?: return
        val listener = discoveryListener ?: return
        discoveryListener = null
        if (isDiscovering.getAndSet(false)) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveCompat(manager: NsdManager, service: NsdServiceInfo) {
        runCatching {
            manager.resolveService(
                service,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostAddr = serviceInfo.host?.hostAddress ?: return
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
            )
        }
    }
}
