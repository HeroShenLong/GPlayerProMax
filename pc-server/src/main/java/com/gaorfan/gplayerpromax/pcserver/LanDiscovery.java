package com.gaorfan.gplayerpromax.pcserver;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/** Answers GPlayer discovery requests on the same port number as the HTTP service. */
final class LanDiscovery implements AutoCloseable {
    private static final Pattern REQUEST = Pattern.compile("GPLAYER_DISCOVER_V1 ([0-9a-f]{32})");
    private final DatagramSocket socket;

    LanDiscovery(int port, UUID computerId) throws IOException {
        socket = new DatagramSocket(new InetSocketAddress("0.0.0.0", port));
        Thread listener = new Thread(() -> listen(computerId), "gplayer-lan-discovery");
        listener.setDaemon(true);
        listener.start();
    }

    private void listen(UUID computerId) {
        byte[] requestBuffer = new byte[128];
        while (!socket.isClosed()) {
            DatagramPacket request = new DatagramPacket(requestBuffer, requestBuffer.length);
            try {
                socket.receive(request);
                if (!(request.getAddress() instanceof Inet4Address)) continue;
                var match = REQUEST.matcher(new String(request.getData(), request.getOffset(),
                        request.getLength(), StandardCharsets.US_ASCII));
                if (!match.matches()) continue;
                byte[] answer = ("GPLAYER_PC_V1 " + match.group(1) + " " + computerId)
                        .getBytes(StandardCharsets.US_ASCII);
                socket.send(new DatagramPacket(answer, answer.length, request.getSocketAddress()));
            } catch (SocketException e) {
                if (!socket.isClosed()) System.err.println("局域网发现已停止：" + e.getMessage());
                close();
            } catch (IOException e) {
                System.err.println("局域网发现请求失败：" + e.getMessage());
            }
        }
    }

    @Override
    public void close() {
        socket.close();
    }
}
