package com.aibeauty.api.compat.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compat.api.dto.ReqRuleVersionDTO;
import com.aibeauty.api.compat.api.dto.ResRuleVersionDTO;
import com.aibeauty.api.compat.api.dto.ResRuleVersionsDTO;
import com.aibeauty.api.compat.application.RuleVersionService;

import jakarta.validation.Valid;

/**
 * 궁합 점수 규칙 버전 관리 (FR-ADM-08). 관리자만 쓸 수 있다 (SecurityConfig: /api/admin/** → ADMIN).
 * 버전은 고칠 수 없고, 새 버전을 만든 뒤 활성화해야 계산에 쓰인다 (docs/scoring.md 9장).
 */
@RestController
@RequestMapping("/api/admin/rule-versions")
public class RuleVersionAdminController {

	private final RuleVersionService ruleVersionService;

	public RuleVersionAdminController(RuleVersionService ruleVersionService) {
		this.ruleVersionService = ruleVersionService;
	}

	@GetMapping
	public ResRuleVersionsDTO list() {
		return ResRuleVersionsDTO.from(ruleVersionService.list());
	}

	@GetMapping("/{ruleVersionId}")
	public ResRuleVersionDTO detail(@PathVariable long ruleVersionId) {
		return ResRuleVersionDTO.from(ruleVersionService.detail(ruleVersionId));
	}

	/** 새 버전 (비활성). 가중치 합이 100이 아니면 400 INVALID_RULE_WEIGHTS, 이름이 겹치면 409 RULE_VERSION_DUPLICATE */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResRuleVersionDTO create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReqRuleVersionDTO request) {
		return ResRuleVersionDTO.from(ruleVersionService.create(Long.parseLong(jwt.getSubject()), request.version(),
				request.weights().toDomain(), request.thresholds().toDomain(), request.changeNote()));
	}

	/** 이 버전을 활성으로 (기존 활성 버전은 꺼짐). 이 순간부터 새 추천·궁합 계산에 쓰인다 */
	@PostMapping("/{ruleVersionId}/activate")
	public ResRuleVersionDTO activate(@PathVariable long ruleVersionId) {
		return ResRuleVersionDTO.from(ruleVersionService.activate(ruleVersionId));
	}
}
