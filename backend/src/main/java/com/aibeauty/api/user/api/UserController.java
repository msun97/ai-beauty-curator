package com.aibeauty.api.user.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.auth.api.dto.ResAuthUserDTO;
import com.aibeauty.api.auth.application.AccountDeletionService;
import com.aibeauty.api.auth.oauth.OAuthCookies;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.user.api.dto.ReqWithdrawalDTO;
import com.aibeauty.api.user.domain.UserRepository;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserRepository userRepository;
	private final AccountDeletionService accountDeletionService;
	private final AuthCookies authCookies;
	private final OAuthCookies oauthCookies;

	public UserController(UserRepository userRepository, AccountDeletionService accountDeletionService,
			AuthCookies authCookies, OAuthCookies oauthCookies) {
		this.userRepository = userRepository;
		this.accountDeletionService = accountDeletionService;
		this.authCookies = authCookies;
		this.oauthCookies = oauthCookies;
	}

	/** 로그인한 사용자 정보. 토큰의 sub(사용자 ID)로 조회한다. */
	@GetMapping("/me")
	public ResAuthUserDTO me(@AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		return userRepository.findById(userId)
			.map(ResAuthUserDTO::from)
			// 토큰은 유효하지만 탈퇴 등으로 계정이 없는 경우
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
	}

	/**
	 * 회원 탈퇴 (FR-AUTH-04, FIX-012). 비밀번호를 다시 확인한 뒤 계정과 개인정보를 즉시 삭제하고 로그인 쿠키를 지운다.
	 * 비밀번호가 없는(소셜 전용) 계정은 구글 재인증(/api/auth/oauth/google/reauth) 후 받은 쿠키로 확인한다 (FIX-010).
	 * 본문이 필요해 DELETE 대신 POST를 쓴다 (DELETE 본문은 프록시에서 버려질 수 있음).
	 */
	@PostMapping("/me/withdrawal")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void withdraw(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReqWithdrawalDTO request,
			@CookieValue(name = OAuthCookies.WITHDRAWAL_REAUTH, required = false) String reauth,
			HttpServletResponse response) {
		accountDeletionService.delete(Long.valueOf(jwt.getSubject()), request.password(), reauth);
		authCookies.clear(response);
		oauthCookies.clearWithdrawalReauth(response);
	}
}
