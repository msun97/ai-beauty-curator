package com.aibeauty.api.product.api;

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

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.product.api.dto.ReqAdminProductDTO;
import com.aibeauty.api.product.api.dto.ResAdminProductDTO;
import com.aibeauty.api.product.api.dto.ResAdminProductOptionsDTO;
import com.aibeauty.api.product.api.dto.ResAdminProductSummaryDTO;
import com.aibeauty.api.product.application.ProductAdminService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 관리자 상품 관리 (FR-ADM-01). 관리자만 쓸 수 있다 (SecurityConfig: /api/admin/** → ADMIN).
 * 상품은 지우지 않고 노출 상태(HIDDEN)로 숨긴다 (리뷰·트렌드 기록이 상품을 참조한다).
 */
@RestController
@RequestMapping("/api/admin/products")
public class ProductAdminController {

	private final ProductAdminService productAdminService;

	public ProductAdminController(ProductAdminService productAdminService) {
		this.productAdminService = productAdminService;
	}

	@GetMapping
	public ResPageDTO<ResAdminProductSummaryDTO> list(@RequestParam(required = false) String query,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(ProductAdminService.MAX_PAGE_SIZE) int size) {
		return productAdminService.list(query, page, size).map(ResAdminProductSummaryDTO::from);
	}

	@GetMapping("/options")
	public ResAdminProductOptionsDTO options() {
		return ResAdminProductOptionsDTO.from(productAdminService.options());
	}

	@GetMapping("/{productId}")
	public ResAdminProductDTO detail(@PathVariable long productId) {
		return ResAdminProductDTO.from(productAdminService.detail(productId));
	}

	/** 브랜드+상품명이 겹치면 409 PRODUCT_DUPLICATE */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResAdminProductDTO create(@Valid @RequestBody ReqAdminProductDTO request) {
		return ResAdminProductDTO.from(productAdminService.create(request.toCommand()));
	}

	@PutMapping("/{productId}")
	public ResAdminProductDTO update(@PathVariable long productId, @Valid @RequestBody ReqAdminProductDTO request) {
		return ResAdminProductDTO.from(productAdminService.update(productId, request.toCommand()));
	}
}
