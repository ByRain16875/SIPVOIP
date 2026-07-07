package org.server.kamailio;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.server.kamailio.KamailioSipMessageBuilder.RegisterRequest;
import org.server.kamailio.KamailioSipMessageBuilder.Transport;

public class KamailioRegistrar {
    private static final int BUFFER_SIZE = 8192;

    private final KamailioSipMessageBuilder messageBuilder;
    private final String registrarHost;
    private final int registrarPort;
    private final String contactHost;
    private final int contactPort;
    private final int expires;
    private final Duration responseTimeout;

    public KamailioRegistrar() {
        this(
                new KamailioSipMessageBuilder(),
                property("sipvoip.kamailio.host", "SIPVOIP_KAMAILIO_HOST", ""),
                Integer.parseInt(property("sipvoip.kamailio.port", "SIPVOIP_KAMAILIO_PORT", "5060")),
                property("sipvoip.kamailio.contact.host", "SIPVOIP_KAMAILIO_CONTACT_HOST", localHost()),
                Integer.parseInt(property("sipvoip.kamailio.contact.port", "SIPVOIP_KAMAILIO_CONTACT_PORT", "5060")),
                Integer.parseInt(property("sipvoip.kamailio.expires", "SIPVOIP_KAMAILIO_EXPIRES", "3600")),
                Duration.ofMillis(Long.parseLong(property("sipvoip.kamailio.timeout.ms", "SIPVOIP_KAMAILIO_TIMEOUT_MS", "3000")))
        );
    }

    public KamailioRegistrar(
            KamailioSipMessageBuilder messageBuilder,
            String registrarHost,
            int registrarPort,
            String contactHost,
            int contactPort,
            int expires,
            Duration responseTimeout
    ) {
        this.messageBuilder = messageBuilder;
        this.registrarHost = registrarHost;
        this.registrarPort = registrarPort;
        this.contactHost = contactHost;
        this.contactPort = contactPort;
        this.expires = expires;
        this.responseTimeout = responseTimeout;
    }

    public void register(String sipUsername, String sipDomain, String sipPassword) throws IOException {
        String targetHost = registrarHost == null || registrarHost.isBlank() ? sipDomain : registrarHost;
        InetAddress targetAddress = InetAddress.getByName(targetHost);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(Math.toIntExact(responseTimeout.toMillis()));
            RegistrationContext context = new RegistrationContext(UUID.randomUUID() + "@" + contactHost, UUID.randomUUID().toString().replace("-", ""));
            RegisterRequest initialRequest = request(sipUsername, sipDomain, targetHost, context, 1, null);
            send(socket, targetAddress, messageBuilder.register(initialRequest));

            String response = receive(socket);
            int code = statusCode(response);
            if (code == 401 || code == 407) {
                String challengeHeader = code == 407 ? "Proxy-Authenticate" : "WWW-Authenticate";
                String authorizationHeader = code == 407 ? "Proxy-Authorization" : "Authorization";
                String challenge = header(response, challengeHeader);
                if (challenge == null || challenge.isBlank()) {
                    throw new IOException("Kamailio返回认证挑战但未包含" + challengeHeader + "头");
                }
                String authorization = digestAuthorization(authorizationHeader, challenge, sipUsername, sipDomain, sipPassword, targetHost);
                RegisterRequest authenticatedRequest = request(sipUsername, sipDomain, targetHost, context, 2, authorization);
                send(socket, targetAddress, messageBuilder.register(authenticatedRequest));
                response = receive(socket);
                code = statusCode(response);
            }

            if (code < 200 || code >= 300) {
                throw new IOException("Kamailio注册失败，响应码: " + code);
            }
        }
    }

    private RegisterRequest request(
            String sipUsername,
            String sipDomain,
            String registrarHost,
            RegistrationContext context,
            long cSeq,
            String authorizationHeader
    ) {
        return new RegisterRequest(
                sipUsername,
                sipDomain,
                registrarHost,
                registrarPort,
                contactHost,
                contactPort,
                Transport.UDP,
                expires,
                cSeq,
                context.callId(),
                context.fromTag(),
                null,
                authorizationHeader,
                List.of()
        );
    }

    private void send(DatagramSocket socket, InetAddress targetAddress, String message) throws IOException {
        byte[] payload = message.getBytes(StandardCharsets.UTF_8);
        DatagramPacket packet = new DatagramPacket(payload, payload.length, targetAddress, registrarPort);
        socket.send(packet);
    }

    private String receive(DatagramSocket socket) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        socket.receive(packet);
        return new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8);
    }

    private int statusCode(String response) {
        if (response == null || response.length() < 12 || !response.startsWith("SIP/2.0")) {
            return -1;
        }
        try {
            return Integer.parseInt(response.substring(8, 11));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private String header(String response, String name) {
        String prefix = name.toLowerCase(Locale.ROOT) + ":";
        for (String line : response.split("\\r?\\n")) {
            if (line.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                return line.substring(line.indexOf(':') + 1).trim();
            }
        }
        return null;
    }

    private String digestAuthorization(String headerName, String challenge, String username, String domain, String password, String registrarHost) throws IOException {
        Map<String, String> parameters = digestParameters(challenge);
        String realm = parameters.getOrDefault("realm", domain);
        String nonce = parameters.get("nonce");
        if (nonce == null || nonce.isBlank()) {
            throw new IOException("Kamailio认证挑战缺少nonce");
        }
        String uri = "sip:" + registrarHost + ":" + registrarPort;
        String algorithm = parameters.getOrDefault("algorithm", "MD5");
        if (!"MD5".equalsIgnoreCase(algorithm)) {
            throw new IOException("暂不支持Kamailio认证算法: " + algorithm);
        }

        String qop = qop(parameters.get("qop"));
        String nonceCount = "00000001";
        String cnonce = UUID.randomUUID().toString().replace("-", "");
        String ha1 = md5(username + ':' + realm + ':' + password);
        String ha2 = md5("REGISTER:" + uri);
        String response = qop == null
                ? md5(ha1 + ':' + nonce + ':' + ha2)
                : md5(ha1 + ':' + nonce + ':' + nonceCount + ':' + cnonce + ':' + qop + ':' + ha2);

        String authorization = headerName + ": Digest username=\"" + escape(username) + "\", realm=\"" + escape(realm)
                + "\", nonce=\"" + escape(nonce) + "\", uri=\"" + escape(uri)
                + "\", response=\"" + response + "\", algorithm=MD5";
        if (qop != null) {
            authorization += ", qop=" + qop + ", nc=" + nonceCount + ", cnonce=\"" + cnonce + "\"";
        }
        return authorization;
    }

    private String qop(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        for (String option : value.split(",")) {
            if ("auth".equalsIgnoreCase(option.trim())) {
                return "auth";
            }
        }
        return null;
    }

    private Map<String, String> digestParameters(String challenge) {
        String value = challenge.stripLeading();
        if (value.regionMatches(true, 0, "Digest", 0, "Digest".length())) {
            value = value.substring("Digest".length()).stripLeading();
        }

        Map<String, String> parameters = new HashMap<>();
        int index = 0;
        while (index < value.length()) {
            while (index < value.length() && (value.charAt(index) == ',' || Character.isWhitespace(value.charAt(index)))) {
                index++;
            }
            int keyStart = index;
            while (index < value.length() && value.charAt(index) != '=') {
                index++;
            }
            if (index >= value.length()) {
                break;
            }
            String key = value.substring(keyStart, index).trim().toLowerCase(Locale.ROOT);
            index++;
            String parameterValue;
            if (index < value.length() && value.charAt(index) == '"') {
                StringBuilder builder = new StringBuilder();
                index++;
                while (index < value.length()) {
                    char ch = value.charAt(index++);
                    if (ch == '"') {
                        break;
                    }
                    if (ch == '\\' && index < value.length()) {
                        builder.append(value.charAt(index++));
                    } else {
                        builder.append(ch);
                    }
                }
                parameterValue = builder.toString();
            } else {
                int valueStart = index;
                while (index < value.length() && value.charAt(index) != ',') {
                    index++;
                }
                parameterValue = value.substring(valueStart, index).trim();
            }
            parameters.put(key, parameterValue);
        }
        return parameters;
    }

    private String md5(String value) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("当前JVM不支持MD5", exception);
        }
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null ? defaultValue : value;
    }

    private static String localHost() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (IOException exception) {
            return "127.0.0.1";
        }
    }

    private record RegistrationContext(String callId, String fromTag) {
    }
}
