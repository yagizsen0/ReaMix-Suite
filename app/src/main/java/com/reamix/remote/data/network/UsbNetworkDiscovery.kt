package com.reamix.remote.data.network

import com.reamix.remote.data.model.ConnectionProfile
import com.reamix.remote.data.model.ConnectionTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

data class UsbInterfaceInfo(
    val interfaceName: String,
    val localIpv4: String,
    val candidatePeerIps: List<String>
)

sealed class UsbTetherScanResult {
    data class Found(
        val interfaceName: String,
        val pcHostIp: String,
        val latencyMs: Long,
        val trackCount: Int
    ) : UsbTetherScanResult()

    data class NoUsbInterface(val message: String) : UsbTetherScanResult()
    data class NoReaperFound(
        val interfaceName: String,
        val localIp: String,
        val probedCount: Int,
        val message: String
    ) : UsbTetherScanResult()
}

/**
 * Discovers active Android USB Tethering network interfaces (`rndis0`, `usb0`, `ncm0`, `eth0`)
 * and probes candidate peer PC IPs on REAPER's WebRC port for zero-ADB wired connectivity.
 */
object UsbNetworkDiscovery {

    private val USB_INTERFACE_PREFIXES = listOf("rndis", "usb", "ncm", "eth")

    fun isUsbInterfaceName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return USB_INTERFACE_PREFIXES.any { lower.startsWith(it) }
    }

    /**
     * Given an Android USB tethering local IPv4 address (e.g., `192.168.42.129`),
     * derives prioritized peer PC IP candidates in that subnet.
     */
    fun deriveCandidatePeerIps(localIpv4: String): List<String> {
        val octets = localIpv4.trim().split('.')
        if (octets.size != 4) return emptyList()
        val a = octets[0].toIntOrNull() ?: return emptyList()
        val b = octets[1].toIntOrNull() ?: return emptyList()
        val c = octets[2].toIntOrNull() ?: return emptyList()
        val self = octets[3].toIntOrNull() ?: return emptyList()
        if (a !in 1..254 || b !in 0..255 || c !in 0..255 || self !in 1..254) return emptyList()

        val prefix = "$a.$b.$c"
        val prioritized = LinkedHashSet<String>()

        // Most common PC peer addresses assigned by Android USB tethering / DHCP
        listOf(1, 2, 10, 100, 128, 129, 130, 131, 254).forEach { host ->
            if (host != self) prioritized.add("$prefix.$host")
        }
        // Nearby neighbor addresses around the device's own host octet
        for (delta in -8..8) {
            val h = self + delta
            if (h in 1..254 && h != self) {
                prioritized.add("$prefix.$h")
            }
        }
        return prioritized.toList()
    }

    fun discoverUsbInterfaces(): List<UsbInterfaceInfo> {
        val results = mutableListOf<UsbInterfaceInfo>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                if (!isUsbInterfaceName(nif.name)) continue

                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val peers = deriveCandidatePeerIps(ip)
                        if (peers.isNotEmpty()) {
                            results.add(
                                UsbInterfaceInfo(
                                    interfaceName = nif.name,
                                    localIpv4 = ip,
                                    candidatePeerIps = peers
                                )
                            )
                        }
                    }
                }
            }
        }
        return results
    }

    suspend fun probeUsbTetherHost(
        port: Int,
        username: String,
        password: String,
        apiClient: ReaperApiClient
    ): UsbTetherScanResult = withContext(Dispatchers.IO) {
        val usbInterfaces = discoverUsbInterfaces()
        if (usbInterfaces.isEmpty()) {
            return@withContext UsbTetherScanResult.NoUsbInterface(
                "No active USB network interface (rndis0/usb0/ncm0/eth0) detected. Enable USB Tethering in Android settings first."
            )
        }

        val primary = usbInterfaces.first()
        val allCandidates = usbInterfaces.flatMap { info ->
            info.candidatePeerIps.map { ip -> info.interfaceName to ip }
        }.distinctBy { it.second }

        val probeResults = allCandidates.map { (ifName, ip) ->
            async {
                val testProfile = ConnectionProfile(
                    host = ip,
                    port = port,
                    username = username,
                    password = password
                )
                val res = apiClient.testConnection(testProfile, useUsbTimeouts = true)
                Triple(ifName, ip, res)
            }
        }.awaitAll()

        val foundSuccess = probeResults.firstOrNull { it.third is ConnectionTestResult.Success }
        if (foundSuccess != null) {
            val success = foundSuccess.third as ConnectionTestResult.Success
            return@withContext UsbTetherScanResult.Found(
                interfaceName = foundSuccess.first,
                pcHostIp = foundSuccess.second,
                latencyMs = success.latencyMs,
                trackCount = success.trackCount
            )
        }

        // Also detect if REAPER responded with 401/403 Auth Error (host IS reachable!)
        val foundAuth = probeResults.firstOrNull { it.third is ConnectionTestResult.AuthError }
        if (foundAuth != null) {
            return@withContext UsbTetherScanResult.Found(
                interfaceName = foundAuth.first,
                pcHostIp = foundAuth.second,
                latencyMs = 5L,
                trackCount = 0
            )
        }

        UsbTetherScanResult.NoReaperFound(
            interfaceName = primary.interfaceName,
            localIp = primary.localIpv4,
            probedCount = allCandidates.size,
            message = "USB interface ${primary.interfaceName} (${primary.localIpv4}) is active, but REAPER WebRC did not respond on port $port across ${allCandidates.size} candidate IPs. Check Windows/macOS firewall or enter the PC's USB IP manually."
        )
    }
}
