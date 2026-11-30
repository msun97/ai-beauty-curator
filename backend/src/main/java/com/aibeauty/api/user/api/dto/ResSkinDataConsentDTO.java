package com.aibeauty.api.user.api.dto;

import java.time.Instant;

import com.aibeauty.api.auth.application.SkinDataConsentService;

/** 피부 정보 수집·이용 동의 상태 (FIX-013). agreedAt은 동의하지 않았으면 null */
public record ResSkinDataConsentDTO(boolean agreed, Instant agreedAt) {

	public static ResSkinDataConsentDTO from(SkinDataConsentService.Status status) {
		return new ResSkinDataConsentDTO(status.agreed(), status.agreedAt());
	}
}
