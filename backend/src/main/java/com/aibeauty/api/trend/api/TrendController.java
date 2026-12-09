package com.aibeauty.api.trend.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.product.api.ProductController;
import com.aibeauty.api.trend.api.dto.ResTrendCriteriaDTO;
import com.aibeauty.api.trend.api.dto.ResTrendIngredientDTO;
import com.aibeauty.api.trend.api.dto.ResTrendPageDTO;
import com.aibeauty.api.trend.api.dto.ResTrendProductDTO;
import com.aibeauty.api.trend.query.TrendService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** 홈 트렌드 피드. 비회원도 쓸 수 있다 (docs/trend.md 3장) */
@RestController
@RequestMapping("/api/trends")
public class TrendController {

	private final TrendService trendService;

	public TrendController(TrendService trendService) {
		this.trendService = trendService;
	}

	/** FR-TRD-01·02. 첫 페이지 앞 10개가 급상승 TOP 10 */
	@GetMapping("/products")
	public ResTrendPageDTO<ResTrendProductDTO> products(
			@RequestParam(required = false) Long snapshotId,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(ProductController.MAX_PAGE_SIZE) int size) {
		return trendService.products(snapshotId, page, size);
	}

	/** FR-TRD-01·02·05 */
	@GetMapping("/ingredients")
	public ResTrendPageDTO<ResTrendIngredientDTO> ingredients(
			@RequestParam(required = false) Long snapshotId,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(ProductController.MAX_PAGE_SIZE) int size) {
		return trendService.ingredients(snapshotId, page, size);
	}

	/** FR-TRD-04. 순위 산정 기준 */
	@GetMapping("/criteria")
	public ResTrendCriteriaDTO criteria() {
		return trendService.criteria();
	}
}
