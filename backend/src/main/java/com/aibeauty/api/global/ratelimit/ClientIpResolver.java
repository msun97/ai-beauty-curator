package com.aibeauty.api.global.ratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 요청한 사람의 IP를 알아낸다 (FIX-009).
 *
 * 운영에서 요청은 두 길로 들어온다.
 *   ① 브라우저 → Vercel(Next.js, /api/** 중계) → Render 앞단 → 백엔드   (정상 사용자)
 *   ② 아무나 → Render 앞단 → 백엔드                                       (onrender.com 주소를 직접 부름)
 * 백엔드가 보는 접속 주소(remoteAddr)는 Render 앞단의 주소라서 진짜 IP는 헤더에서 골라야 한다.
 *
 * 1) 중계 헤더 (①의 길): Vercel은 들어온 X-Forwarded-For를 지우고 진짜 IP로 다시 쓴다.
 *    프론트 서버(proxy.ts)가 그 IP를 X-Relay-Client-IP에, 나눠 가진 비밀값을 X-Relay-Secret에 담아 보낸다.
 *    비밀값이 맞을 때만 X-Relay-Client-IP를 쓴다. 비밀값을 모르는 ②의 요청은 이 헤더를 꾸며도 무시된다.
 * 2) X-Forwarded-For (②의 길, 비밀값이 없거나 틀림): 헤더는 요청한 사람이 아무 값이나 넣어 보낼 수 있다.
 *      X-Forwarded-For: <꾸민 값...>, <프록시가 받은 상대>  (각 프록시가 받은 상대의 주소를 뒤에 붙임)
 *    그래서 앞에서부터 읽지 않고, 믿을 수 있는 프록시 수(trustedProxies)만큼 뒤에서부터 센다.
 *    - trustedProxies = 0: 헤더를 무시하고 접속 주소를 쓴다 (로컬, 프록시 없음)
 *    - trustedProxies = N: 헤더의 뒤에서 N번째 값
 *    헤더 값이 N개보다 적으면(프록시를 거치지 않은 요청) 접속 주소를 쓴다.
 *    ①의 요청을 이 방식으로 세면 Vercel 서버의 IP가 나와 모든 사용자가 함께 묶이므로, 1)이 필요하다.
 */
@Component
public class ClientIpResolver {

	static final String FORWARDED_FOR = "X-Forwarded-For";
	static final String RELAY_SECRET = "X-Relay-Secret";
	static final String RELAY_CLIENT_IP = "X-Relay-Client-IP";

	/** IPv4·IPv6 주소에 쓰이는 글자만 (제한 기록의 키로 저장되므로 아무 문자열이나 받지 않는다) */
	private static final Pattern IP_LITERAL = Pattern.compile("[0-9A-Fa-f.:]{2,45}");

	private final int trustedProxies;
	private final byte[] relaySecret;

	public ClientIpResolver(RateLimitProperties properties) {
		this.trustedProxies = properties.trustedProxies();
		this.relaySecret = properties.relayEnabled() ? properties.relaySecret().getBytes(StandardCharsets.UTF_8)
				: null;
	}

	public String resolve(HttpServletRequest request) {
		String relayed = relayedClientIp(request);
		if (relayed != null) {
			return relayed;
		}
		if (trustedProxies == 0) {
			return request.getRemoteAddr();
		}
		List<String> hops = forwardedFor(request);
		if (hops.size() < trustedProxies) {
			return request.getRemoteAddr();
		}
		return hops.get(hops.size() - trustedProxies);
	}

	/** 비밀값이 맞고 IP 형식이면 프론트 서버가 넘긴 IP, 아니면 null */
	private String relayedClientIp(HttpServletRequest request) {
		if (relaySecret == null) {
			return null;
		}
		String secret = request.getHeader(RELAY_SECRET);
		if (secret == null || !MessageDigest.isEqual(relaySecret, secret.getBytes(StandardCharsets.UTF_8))) {
			return null;
		}
		String ip = request.getHeader(RELAY_CLIENT_IP);
		if (ip == null) {
			return null;
		}
		ip = ip.strip();
		return IP_LITERAL.matcher(ip).matches() ? ip : null;
	}

	/** 여러 개의 X-Forwarded-For 헤더를 순서대로 합친 주소 목록 */
	private static List<String> forwardedFor(HttpServletRequest request) {
		return Collections.list(request.getHeaders(FORWARDED_FOR)).stream()
			.flatMap(value -> Arrays.stream(value.split(",")))
			.map(String::trim)
			.filter(value -> !value.isEmpty())
			.toList();
	}
}
