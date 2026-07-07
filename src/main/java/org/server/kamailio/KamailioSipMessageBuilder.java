package org.server.kamailio;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class KamailioSipMessageBuilder {
    private static final String SIP_VERSION = "SIP/2.0";
    private static final String CRLF = "\r\n";
    private static final String BRANCH_PREFIX = "z9hG4bK";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String userAgent;

    public KamailioSipMessageBuilder() {
        this("SIPVOIP/1.0");
    }

    public KamailioSipMessageBuilder(String userAgent) {
        this.userAgent = requireText(userAgent, "userAgent");
    }

    public String register(RegisterRequest request) {
        Objects.requireNonNull(request, "request");
        String requestUri = sipUri(null, request.registrarHost(), request.registrarPort(), null);
        String userUri = sipUri(request.username(), request.domain(), -1, null);
        String contactUri = sipUri(request.username(), request.contactHost(), request.contactPort(), request.transport());
        String callId = valueOrToken(request.callId(), request.contactHost());
        String branch = valueOrBranch(request.branch());
        String fromTag = valueOrToken(request.fromTag(), null);

        List<String> headers = baseHeaders(
                "REGISTER",
                requestUri,
                request.transport(),
                request.contactHost(),
                request.contactPort(),
                branch,
                userUri,
                fromTag,
                userUri,
                null,
                callId,
                request.cSeq(),
                "REGISTER"
        );
        headers.add("Contact: <" + contactUri + ">");
        headers.add("Expires: " + positiveOrZero(request.expires(), "expires"));
        appendOptionalHeader(headers, request.authorizationHeader());
        appendExtraHeaders(headers, request.extraHeaders());
        return request("REGISTER", requestUri, headers, null, null);
    }

    public String unregister(RegisterRequest request) {
        Objects.requireNonNull(request, "request");
        return register(new RegisterRequest(
                request.username(),
                request.domain(),
                request.registrarHost(),
                request.registrarPort(),
                request.contactHost(),
                request.contactPort(),
                request.transport(),
                0,
                request.cSeq(),
                request.callId(),
                request.fromTag(),
                request.branch(),
                request.authorizationHeader(),
                request.extraHeaders()
        ));
    }

    public String invite(InviteRequest request) {
        Objects.requireNonNull(request, "request");
        String requestUri = sipUri(request.toUser(), request.toDomain(), request.toPort(), null);
        String fromUri = sipUri(request.fromUser(), request.fromDomain(), -1, null);
        String toUri = sipUri(request.toUser(), request.toDomain(), -1, null);
        String contactUri = sipUri(request.fromUser(), request.contactHost(), request.contactPort(), request.transport());
        String callId = valueOrToken(request.callId(), request.contactHost());
        String branch = valueOrBranch(request.branch());
        String fromTag = valueOrToken(request.fromTag(), null);
        String body = request.sdpOffer() == null ? null : sdp(request.sdpOffer());

        List<String> headers = baseHeaders(
                "INVITE",
                requestUri,
                request.transport(),
                request.contactHost(),
                request.contactPort(),
                branch,
                fromUri,
                fromTag,
                toUri,
                request.toTag(),
                callId,
                request.cSeq(),
                "INVITE"
        );
        headers.add("Contact: <" + contactUri + ">");
        if (body != null) {
            headers.add("Content-Type: application/sdp");
        }
        appendOptionalHeader(headers, request.authorizationHeader());
        appendExtraHeaders(headers, request.extraHeaders());
        return request("INVITE", requestUri, headers, body, null);
    }

    public String ack(DialogRequest request) {
        return dialogRequest("ACK", request, null);
    }

    public String bye(DialogRequest request) {
        return dialogRequest("BYE", request, null);
    }

    public String cancel(DialogRequest request) {
        return dialogRequest("CANCEL", request, null);
    }

    public String options(OptionsRequest request) {
        Objects.requireNonNull(request, "request");
        String requestUri = sipUri(request.toUser(), request.toDomain(), request.toPort(), null);
        String fromUri = sipUri(request.fromUser(), request.fromDomain(), -1, null);
        String toUri = sipUri(request.toUser(), request.toDomain(), -1, null);
        String callId = valueOrToken(request.callId(), request.localHost());
        String branch = valueOrBranch(request.branch());
        String fromTag = valueOrToken(request.fromTag(), null);

        List<String> headers = baseHeaders(
                "OPTIONS",
                requestUri,
                request.transport(),
                request.localHost(),
                request.localPort(),
                branch,
                fromUri,
                fromTag,
                toUri,
                request.toTag(),
                callId,
                request.cSeq(),
                "OPTIONS"
        );
        appendExtraHeaders(headers, request.extraHeaders());
        return request("OPTIONS", requestUri, headers, null, null);
    }

    private String dialogRequest(String method, DialogRequest request, String body) {
        Objects.requireNonNull(request, "request");
        String requestUri = sipUri(request.toUser(), request.toDomain(), request.toPort(), null);
        String fromUri = sipUri(request.fromUser(), request.fromDomain(), -1, null);
        String toUri = sipUri(request.toUser(), request.toDomain(), -1, null);
        String branch = valueOrBranch(request.branch());

        List<String> headers = baseHeaders(
                method,
                requestUri,
                request.transport(),
                request.localHost(),
                request.localPort(),
                branch,
                fromUri,
                request.fromTag(),
                toUri,
                request.toTag(),
                request.callId(),
                request.cSeq(),
                method
        );
        appendExtraHeaders(headers, request.extraHeaders());
        return request(method, requestUri, headers, body, null);
    }

    private List<String> baseHeaders(
            String method,
            String requestUri,
            Transport transport,
            String localHost,
            int localPort,
            String branch,
            String fromUri,
            String fromTag,
            String toUri,
            String toTag,
            String callId,
            long cSeq,
            String cSeqMethod
    ) {
        requireText(method, "method");
        requireText(requestUri, "requestUri");
        requireText(localHost, "localHost");
        requireText(branch, "branch");
        requireText(fromUri, "fromUri");
        requireText(fromTag, "fromTag");
        requireText(toUri, "toUri");
        requireText(callId, "callId");
        positive(localPort, "localPort");
        positive(cSeq, "cSeq");

        List<String> headers = new ArrayList<>();
        headers.add("Via: " + SIP_VERSION + "/" + transport.name() + " " + localHost + ":" + localPort + ";branch=" + branch + ";rport");
        headers.add("Max-Forwards: 70");
        headers.add("From: <" + fromUri + ">;tag=" + fromTag);
        headers.add("To: <" + toUri + ">" + tagSuffix(toTag));
        headers.add("Call-ID: " + callId);
        headers.add("CSeq: " + cSeq + " " + cSeqMethod);
        headers.add("User-Agent: " + userAgent);
        headers.add("Allow: INVITE, ACK, CANCEL, BYE, OPTIONS, REGISTER");
        return headers;
    }

    private String request(String method, String requestUri, List<String> headers, String body, String contentType) {
        String messageBody = body == null ? "" : body;
        StringBuilder builder = new StringBuilder();
        builder.append(method).append(' ').append(requestUri).append(' ').append(SIP_VERSION).append(CRLF);
        for (String header : headers) {
            builder.append(header).append(CRLF);
        }
        if (contentType != null && !contentType.isBlank()) {
            builder.append("Content-Type: ").append(contentType).append(CRLF);
        }
        builder.append("Content-Length: ").append(messageBody.getBytes(StandardCharsets.UTF_8).length).append(CRLF);
        builder.append(CRLF);
        builder.append(messageBody);
        return builder.toString();
    }

    private String sdp(SdpOffer offer) {
        Objects.requireNonNull(offer, "offer");
        requireText(offer.mediaHost(), "mediaHost");
        positive(offer.audioPort(), "audioPort");
        long sessionId = offer.sessionId() > 0 ? offer.sessionId() : positiveToken();
        long sessionVersion = offer.sessionVersion() > 0 ? offer.sessionVersion() : sessionId;
        List<Integer> payloadTypes = offer.payloadTypes().isEmpty() ? List.of(0, 8) : offer.payloadTypes();

        StringBuilder builder = new StringBuilder();
        builder.append("v=0").append(CRLF);
        builder.append("o=- ").append(sessionId).append(' ').append(sessionVersion).append(" IN IP4 ").append(offer.mediaHost()).append(CRLF);
        builder.append("s=-").append(CRLF);
        builder.append("c=IN IP4 ").append(offer.mediaHost()).append(CRLF);
        builder.append("t=0 0").append(CRLF);
        builder.append("m=audio ").append(offer.audioPort()).append(" RTP/AVP ").append(joinPayloadTypes(payloadTypes)).append(CRLF);
        for (String rtpMap : offer.rtpMaps().isEmpty() ? List.of("0 PCMU/8000", "8 PCMA/8000") : offer.rtpMaps()) {
            builder.append("a=rtpmap:").append(requireText(rtpMap, "rtpMap")).append(CRLF);
        }
        if (offer.sendReceive()) {
            builder.append("a=sendrecv").append(CRLF);
        }
        return builder.toString();
    }

    private String sipUri(String username, String host, int port, Transport transport) {
        requireText(host, "host");
        StringBuilder builder = new StringBuilder("sip:");
        if (username != null && !username.isBlank()) {
            builder.append(uriPart(username)).append('@');
        }
        builder.append(host);
        if (port > 0) {
            builder.append(':').append(port);
        }
        if (transport != null) {
            builder.append(";transport=").append(transport.name().toLowerCase(Locale.ROOT));
        }
        return builder.toString();
    }

    private String joinPayloadTypes(List<Integer> payloadTypes) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < payloadTypes.size(); index++) {
            int payloadType = payloadTypes.get(index);
            positiveOrZero(payloadType, "payloadType");
            if (index > 0) {
                builder.append(' ');
            }
            builder.append(payloadType);
        }
        return builder.toString();
    }

    private void appendOptionalHeader(List<String> headers, String header) {
        if (header != null && !header.isBlank()) {
            headers.add(header);
        }
    }

    private void appendExtraHeaders(List<String> headers, List<String> extraHeaders) {
        for (String header : extraHeaders == null ? List.<String>of() : extraHeaders) {
            appendOptionalHeader(headers, header);
        }
    }

    private String tagSuffix(String tag) {
        return tag == null || tag.isBlank() ? "" : ";tag=" + tag;
    }

    private String valueOrBranch(String value) {
        return value == null || value.isBlank() ? BRANCH_PREFIX + token(24) : value;
    }

    private String valueOrToken(String value, String host) {
        if (value != null && !value.isBlank()) {
            return value;
        }
        String generated = token(24);
        return host == null || host.isBlank() ? generated : generated + "@" + host;
    }

    private long positiveToken() {
        return Math.abs(RANDOM.nextLong(1, Long.MAX_VALUE));
    }

    private String token(int bytes) {
        byte[] values = new byte[bytes];
        RANDOM.nextBytes(values);
        StringBuilder builder = new StringBuilder(bytes * 2);
        for (byte value : values) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    private String uriPart(String value) {
        return requireText(value, "uriPart").trim().replace(" ", "%20");
    }

    private String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }

    private int positive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + "必须大于0");
        }
        return value;
    }

    private long positive(long value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + "必须大于0");
        }
        return value;
    }

    private int positiveOrZero(int value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + "不能小于0");
        }
        return value;
    }

    public enum Transport {
        UDP,
        TCP,
        TLS
    }

    public record RegisterRequest(
            String username,
            String domain,
            String registrarHost,
            int registrarPort,
            String contactHost,
            int contactPort,
            Transport transport,
            int expires,
            long cSeq,
            String callId,
            String fromTag,
            String branch,
            String authorizationHeader,
            List<String> extraHeaders
    ) {
        public RegisterRequest {
            requireTextStatic(username, "username");
            requireTextStatic(domain, "domain");
            requireTextStatic(registrarHost, "registrarHost");
            requireTextStatic(contactHost, "contactHost");
            positiveStatic(registrarPort, "registrarPort");
            positiveStatic(contactPort, "contactPort");
            positiveOrZeroStatic(expires, "expires");
            positiveStatic(cSeq, "cSeq");
            transport = transport == null ? Transport.UDP : transport;
            extraHeaders = extraHeaders == null ? List.of() : List.copyOf(extraHeaders);
        }

        public static RegisterRequest of(String username, String domain, String host, int port) {
            return new RegisterRequest(username, domain, domain, 5060, host, port, Transport.UDP, 3600, 1, null, null, null, null, List.of());
        }
    }

    public record InviteRequest(
            String fromUser,
            String fromDomain,
            String toUser,
            String toDomain,
            int toPort,
            String contactHost,
            int contactPort,
            Transport transport,
            SdpOffer sdpOffer,
            long cSeq,
            String callId,
            String fromTag,
            String toTag,
            String branch,
            String authorizationHeader,
            List<String> extraHeaders
    ) {
        public InviteRequest {
            requireTextStatic(fromUser, "fromUser");
            requireTextStatic(fromDomain, "fromDomain");
            requireTextStatic(toUser, "toUser");
            requireTextStatic(toDomain, "toDomain");
            requireTextStatic(contactHost, "contactHost");
            positiveStatic(contactPort, "contactPort");
            positiveStatic(cSeq, "cSeq");
            if (toPort < -1 || toPort == 0) {
                throw new IllegalArgumentException("toPort必须大于0，或使用-1表示省略端口");
            }
            transport = transport == null ? Transport.UDP : transport;
            extraHeaders = extraHeaders == null ? List.of() : List.copyOf(extraHeaders);
        }

        public static InviteRequest of(String fromUser, String fromDomain, String toUser, String toDomain, String contactHost, int contactPort, int audioPort) {
            return new InviteRequest(
                    fromUser,
                    fromDomain,
                    toUser,
                    toDomain,
                    -1,
                    contactHost,
                    contactPort,
                    Transport.UDP,
                    SdpOffer.audio(contactHost, audioPort),
                    1,
                    null,
                    null,
                    null,
                    null,
                    null,
                    List.of()
            );
        }
    }

    public record DialogRequest(
            String fromUser,
            String fromDomain,
            String toUser,
            String toDomain,
            int toPort,
            String localHost,
            int localPort,
            Transport transport,
            long cSeq,
            String callId,
            String fromTag,
            String toTag,
            String branch,
            List<String> extraHeaders
    ) {
        public DialogRequest {
            requireTextStatic(fromUser, "fromUser");
            requireTextStatic(fromDomain, "fromDomain");
            requireTextStatic(toUser, "toUser");
            requireTextStatic(toDomain, "toDomain");
            requireTextStatic(localHost, "localHost");
            requireTextStatic(callId, "callId");
            requireTextStatic(fromTag, "fromTag");
            positiveStatic(localPort, "localPort");
            positiveStatic(cSeq, "cSeq");
            if (toPort < -1 || toPort == 0) {
                throw new IllegalArgumentException("toPort必须大于0，或使用-1表示省略端口");
            }
            transport = transport == null ? Transport.UDP : transport;
            extraHeaders = extraHeaders == null ? List.of() : List.copyOf(extraHeaders);
        }
    }

    public record OptionsRequest(
            String fromUser,
            String fromDomain,
            String toUser,
            String toDomain,
            int toPort,
            String localHost,
            int localPort,
            Transport transport,
            long cSeq,
            String callId,
            String fromTag,
            String toTag,
            String branch,
            List<String> extraHeaders
    ) {
        public OptionsRequest {
            requireTextStatic(fromUser, "fromUser");
            requireTextStatic(fromDomain, "fromDomain");
            requireTextStatic(toUser, "toUser");
            requireTextStatic(toDomain, "toDomain");
            requireTextStatic(localHost, "localHost");
            positiveStatic(localPort, "localPort");
            positiveStatic(cSeq, "cSeq");
            if (toPort < -1 || toPort == 0) {
                throw new IllegalArgumentException("toPort必须大于0，或使用-1表示省略端口");
            }
            transport = transport == null ? Transport.UDP : transport;
            extraHeaders = extraHeaders == null ? List.of() : List.copyOf(extraHeaders);
        }
    }

    public record SdpOffer(
            String mediaHost,
            int audioPort,
            List<Integer> payloadTypes,
            List<String> rtpMaps,
            long sessionId,
            long sessionVersion,
            boolean sendReceive
    ) {
        public SdpOffer {
            requireTextStatic(mediaHost, "mediaHost");
            positiveStatic(audioPort, "audioPort");
            payloadTypes = payloadTypes == null ? List.of(0, 8) : List.copyOf(payloadTypes);
            rtpMaps = rtpMaps == null ? List.of("0 PCMU/8000", "8 PCMA/8000") : List.copyOf(rtpMaps);
        }

        public static SdpOffer audio(String mediaHost, int audioPort) {
            return new SdpOffer(mediaHost, audioPort, List.of(0, 8), List.of("0 PCMU/8000", "8 PCMA/8000"), 0, 0, true);
        }
    }

    private static String requireTextStatic(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }

    private static void positiveStatic(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + "必须大于0");
        }
    }

    private static void positiveStatic(long value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + "必须大于0");
        }
    }

    private static void positiveOrZeroStatic(int value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + "不能小于0");
        }
    }
}
