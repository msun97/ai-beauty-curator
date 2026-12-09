package com.aibeauty.api.trend.action;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 상품 공유 기록 (FR-SHR-02, FR-TRD-03). 회원만 (비회원 공유는 남기지 않는다) */
@RestController
public class ProductShareController {

	private final ProductShareService shareService;

	public ProductShareController(ProductShareService shareService) {
		this.shareService = shareService;
	}

	/** 공유 버튼을 누르면 화면이 부른다. 같은 날 여러 번 불러도 1건. 없거나 숨긴 상품이면 404 */
	@PostMapping("/api/products/{productId}/share")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void share(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		shareService.recordShare(Long.parseLong(jwt.getSubject()), productId);
	}
}
