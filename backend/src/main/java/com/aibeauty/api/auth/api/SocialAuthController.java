package com.aibeauty.api.auth.api;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import com.aibeauty.api.auth.api.dto.ReqSignupDTO;
import com.aibeauty.api.auth.api.dto.ReqSocialSignupDTO;
import com.aibeauty.api.auth.api.dto.ResAuthUserDTO;
import com.aibeauty.api.auth.api.dto.ResSocialSignupDTO;
import com.aibeauty.api.auth.application.AuthService.AuthResult;
import com.aibeauty.api.auth.application.SocialAccountService;
import com.aibeauty.api.auth.application.SocialAccountService.Failed;
import com.aibeauty.api.auth.application.SocialAccountService.LoggedIn;
import com.aibeauty.api.auth.application.SocialAccountService.Reauthenticated;
import com.aibeauty.api.auth.application.SocialAccountService.Resolution;
import com.aibeauty.api.auth.application.SocialAccountService.SignupRequired;
import com.aibeauty.api.auth.application.SocialLoginService;
import com.aibeauty.api.auth.application.WithdrawalReauthProof;
import com.aibeauty.api.auth.oauth.OAuthCookies;
import com.aibeauty.api.auth.oauth.OAuthState;
import com.aibeauty.api.auth.oauth.OAuthState.Intent;
import com.aibeauty.api.auth.oauth.SocialLoginError;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.global.security.OAuthProperties;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * 구글 로그인·가입 (FIX-010, FR-AUTH-06, ADR-005).
 *
 * 흐름: 시작(GET, 구글로 302) → 구글 → 콜백(GET, 프론트 화면으로 302)
 * - 연결된 계정·자동 연결: 로그인 쿠키를 주고 원래 화면으로
 * - 처음: 가입 티켓 쿠키를 주고 동의 화면(/signup/social)으로 → 가입(POST)
 * - 실패: 로그인 화면으로 ?error=코드 ({@link SocialLoginError})
 * 시작·콜백은 브라우저 이동(GET)이라 CSRF 헤더 검사 대상이 아니고, 대신 state 쿠키로 위조 요청을 막는다.
 */
@RestController
@RequestMapping("/api/auth/oauth/google")
public class SocialAuthController {

	static final String SIGNUP_PATH = "/signup/social";
	static final String LOGIN_PATH = "/login";
	static final String WITHDRAW_PATH = "/my/withdraw";

	private final SocialLoginService socialLoginService;
	private final SocialAccountService socialAccountService;
	private final WithdrawalReauthProof reauthProof;
	private final OAuthCookies oauthCookies;
	private final AuthCookies authCookies;
	private final OAuthProperties properties;

	public SocialAuthController(SocialLoginService socialLoginService, SocialAccountService socialAccountService,
			WithdrawalReauthProof reauthProof, OAuthCookies oauthCookies, AuthCookies authCookies,
			OAuthProperties properties) {
		this.socialLoginService = socialLoginService;
		this.socialAccountService = socialAccountService;
		this.reauthProof = reauthProof;
		this.oauthCookies = oauthCookies;
		this.authCookies = authCookies;
		this.properties = properties;
	}

	/** "구글로 시작하기". next: 로그인 후 돌아갈 화면 (로그인 화면의 ?next=와 같은 규칙) */
	@GetMapping("/start")
	public ResponseEntity<Void> start(@RequestParam(required = false) String next, HttpServletResponse response) {
		return begin(Intent.LOGIN, next, response);
	}

	/** 비밀번호 없는 계정의 탈퇴 전 본인 확인. 성공하면 탈퇴 화면으로 ?reauth=ok */
	@GetMapping("/reauth")
	public ResponseEntity<Void> reauth(HttpServletResponse response) {
		return begin(Intent.REAUTH, WITHDRAW_PATH, response);
	}

	@GetMapping("/callback")
	public ResponseEntity<Void> callback(@RequestParam(required = false) String state,
			@RequestParam(required = false) String code, @RequestParam(required = false) String error,
			@CookieValue(name = OAuthCookies.STATE, required = false) String stateCookie,
			HttpServletResponse response) {
		oauthCookies.clearState(response);
		OAuthState saved = OAuthState.fromCookieValue(stateCookie).orElse(null);
		Intent intent = saved == null ? Intent.LOGIN : saved.intent();
		Resolution resolution = socialLoginService.callback(saved, state, code, error);

		return switch (resolution) {
			case LoggedIn loggedIn -> {
				write(loggedIn.result(), response);
				yield redirect(saved.redirectPath());
			}
			case SignupRequired signup -> {
				oauthCookies.writeSignupTicket(response, signup.ticketToken(), properties.signupTicketTtl());
				yield redirect(withNext(SIGNUP_PATH, saved.redirectPath()));
			}
			case Reauthenticated reauth -> {
				oauthCookies.writeWithdrawalReauth(response, reauthProof.issue(reauth.userId(), properties.reauthTtl()),
						properties.reauthTtl());
				yield redirect(WITHDRAW_PATH + "?reauth=ok");
			}
			case Failed failed -> fail(intent, failed.error());
		};
	}

	/** 동의 화면에 보여줄 가입 예정 이메일. 티켓이 없거나 만료됐으면 400 INVALID_SOCIAL_SIGNUP_TICKET */
	@GetMapping("/signup")
	public ResSocialSignupDTO signupInfo(
			@CookieValue(name = OAuthCookies.SIGNUP_TICKET, required = false) String ticket) {
		return new ResSocialSignupDTO(socialAccountService.ticketEmail(ticket));
	}

	@PostMapping("/signup")
	public ResponseEntity<ResAuthUserDTO> signup(@Valid @RequestBody ReqSocialSignupDTO request,
			@CookieValue(name = OAuthCookies.SIGNUP_TICKET, required = false) String ticket,
			HttpServletResponse response) {
		ReqSignupDTO.Agreements agreements = request.agreements();
		AuthResult result = socialAccountService.signup(ticket, request.nickname(), agreements.ageOver14(),
				agreements.terms(), agreements.privacy(), agreements.skinData());
		oauthCookies.clearSignupTicket(response);
		return ResponseEntity.status(HttpStatus.CREATED).body(write(result, response));
	}

	private ResponseEntity<Void> begin(Intent intent, String next, HttpServletResponse response) {
		if (!socialLoginService.enabled()) {
			return fail(intent, SocialLoginError.UNAVAILABLE);
		}
		SocialLoginService.Start start = socialLoginService.start(intent, next);
		oauthCookies.writeState(response, start.state().toCookieValue(), properties.stateTtl());
		return ResponseEntity.status(HttpStatus.FOUND).location(start.authorizationUri()).build();
	}

	private ResponseEntity<Void> fail(Intent intent, SocialLoginError error) {
		String path = intent == Intent.REAUTH ? WITHDRAW_PATH : LOGIN_PATH;
		return redirect(UriComponentsBuilder.fromPath(path).queryParam("error", error.name()).build().toUriString());
	}

	private ResAuthUserDTO write(AuthResult result, HttpServletResponse response) {
		authCookies.write(response, result.accessToken(), result.refreshToken());
		return ResAuthUserDTO.from(result.user());
	}

	private static String withNext(String path, String next) {
		return "/".equals(next) ? path
				: UriComponentsBuilder.fromPath(path).queryParam("next", "{next}").encode().buildAndExpand(next)
					.toUriString();
	}

	/** path는 검증된 같은 사이트 경로만 들어온다 (OAuthState.safeRedirectPath) */
	private ResponseEntity<Void> redirect(String path) {
		return ResponseEntity.status(HttpStatus.FOUND)
			.header(HttpHeaders.LOCATION, properties.frontendBaseUrl() + path)
			.build();
	}
}
