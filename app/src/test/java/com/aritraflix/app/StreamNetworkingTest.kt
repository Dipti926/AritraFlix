package com.aritraflix.app

import com.aritraflix.app.engine.net.SmartDns
import com.aritraflix.app.engine.net.StreamProxy
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Base64
import kotlin.concurrent.thread

class StreamNetworkingTest {

    private fun address(value: String) = InetAddress.getByName(value)

    private fun dnsAnswering(vararg values: String) = object : Dns {
        override fun lookup(hostname: String) = values.map(::address)
    }

    @Test
    fun sinkholedNamesAreResolvedAgainAndIpv4ComesFirst() {
        val dns = SmartDns(
            system = dnsAnswering("0.0.0.0", "::"),
            fallback = { listOf(address("2606:4700::1"), address("104.26.13.205")) }
        )
        assertEquals(listOf(address("104.26.13.205"), address("2606:4700::1")), dns.lookup("blocked.example"))
    }

    @Test
    fun workingSystemAnswerIsKept() {
        val dns = SmartDns(system = dnsAnswering("93.184.216.34"), fallback = { error("not needed") })
        assertEquals(listOf(address("93.184.216.34")), dns.lookup("ok.example"))
    }

    @Test
    fun overHttpsAnswersKeepOnlyAddressLiterals() {
        val body = """{"Answer":[{"type":5,"data":"cdn.example."},{"type":1,"data":"1.2.3.4"}]}"""
        assertEquals(listOf(address("1.2.3.4")), SmartDns.parseAnswers(body, 1))
    }

    @Test
    fun proxyTunnelsOnlyWithItsPassword() {
        val origin = ServerSocket(0, 1, address("127.0.0.1"))
        thread(isDaemon = true) {
            origin.accept().use { it.getOutputStream().write("hello".toByteArray()) }
        }
        val proxy = URI(StreamProxy(dnsAnswering("127.0.0.1")).proxyUrl())

        fun connect(extraHeader: String): String = Socket(proxy.host, proxy.port).use { socket ->
            socket.soTimeout = 5_000
            socket.getOutputStream().write(
                "CONNECT media.example:${origin.localPort} HTTP/1.1\r\n$extraHeader\r\n".toByteArray()
            )
            val reply = StringBuilder()
            val buffer = ByteArray(1024)
            while (!reply.endsWith("hello") && !reply.contains("407")) {
                val read = socket.getInputStream().read(buffer)
                if (read < 0) break
                reply.append(String(buffer, 0, read))
            }
            reply.toString()
        }

        assertTrue(connect("").startsWith("HTTP/1.1 407"))
        val password = Base64.getEncoder().encodeToString(proxy.userInfo.toByteArray())
        val tunnelled = connect("Proxy-Authorization: Basic $password\r\n")
        assertTrue(tunnelled.startsWith("HTTP/1.1 200"))
        assertTrue(tunnelled.endsWith("hello"))
        origin.close()
    }
}
