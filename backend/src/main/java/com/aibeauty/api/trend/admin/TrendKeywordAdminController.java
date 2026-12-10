package com.aibeauty.api.trend.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.trend.admin.TrendKeywordAdminService.TargetType;
import com.aibeauty.api.trend.admin.dto.ReqTrendKeywordDTO;
import com.aibeauty.api.trend.admin.dto.ResTrendCollectionBatchDTO;
import com.aibeauty.api.trend.admin.dto.ResTrendKeywordDTO;
import com.aibeauty.api.trend.admin.dto.ResTrendTargetDTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 트렌드 키워드 그룹 관리와 수집 현황 (FR-ADM-09). 관리자만 쓸 수 있다 (SecurityConfig: /api/admin/** → ADMIN).
 * 그룹을 등록하면 다음 주간 수집(매주 월요일 04:00)부터 검색량을 모은다.
 */
@RestController
@RequestMapping("/api/admin")
public class TrendKeywordAdminController {

	private final TrendKeywordAdminService service;

	public TrendKeywordAdminController(TrendKeywordAdminService service) {
		this.service = service;
	}

	@GetMapping("/trend-keywords")
	public List<ResTrendKeywordDTO> list() {
		return service.list().stream().map(ResTrendKeywordDTO::from).toList();
	}

	/** 이름이 겹치면 409 GROUP_NAME_DUPLICATE, 대상에 이미 그룹이 있으면 409 TARGET_DUPLICATE */
	@PostMapping("/trend-keywords")
	@ResponseStatus(HttpStatus.CREATED)
	public ResTrendKeywordDTO create(@Valid @RequestBody ReqTrendKeywordDTO request) {
		return ResTrendKeywordDTO.from(service.create(request.toCommand()));
	}

	@PutMapping("/trend-keywords/{id}")
	public ResTrendKeywordDTO update(@PathVariable long id, @Valid @RequestBody ReqTrendKeywordDTO request) {
		return ResTrendKeywordDTO.from(service.update(id, request.toCommand()));
	}

	@GetMapping("/trend-keywords/targets")
	public List<ResTrendTargetDTO> targets(@RequestParam TargetType type,
			@RequestParam(required = false) String query) {
		return service.searchTargets(type, query).stream().map(ResTrendTargetDTO::from).toList();
	}

	@GetMapping("/trend-collections")
	public List<ResTrendCollectionBatchDTO> collections(
			@RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
		return service.recentBatches(limit).stream().map(ResTrendCollectionBatchDTO::from).toList();
	}
}
