package com.aibeauty.api.bookmark.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.bookmark.api.dto.ResBookmarkDTO;
import com.aibeauty.api.bookmark.api.dto.ResBookmarkProductDTO;
import com.aibeauty.api.bookmark.api.dto.ResBookmarkStatusDTO;
import com.aibeauty.api.bookmark.application.BookmarkService;
import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.product.api.ProductController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** 북마크 (FR-SHR-01). 본인 것만 다룬다 (경로에 회원 ID 없음) */
@RestController
@RequestMapping("/api/users/me/bookmarks")
public class BookmarkController {

	private final BookmarkService bookmarkService;

	public BookmarkController(BookmarkService bookmarkService) {
		this.bookmarkService = bookmarkService;
	}

	/** 최근 저장순 */
	@GetMapping
	public ResPageDTO<ResBookmarkProductDTO> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(ProductController.MAX_PAGE_SIZE) int size) {
		return bookmarkService.list(userId(jwt), page, size).map(ResBookmarkProductDTO::from);
	}

	/** 물어본 상품(productIds=1,2,3 · 1~50개) 중 북마크한 상품. 아니면 400 */
	@GetMapping("/status")
	public ResBookmarkStatusDTO status(@AuthenticationPrincipal Jwt jwt, @RequestParam List<Long> productIds) {
		return new ResBookmarkStatusDTO(bookmarkService.bookmarkedIds(userId(jwt), productIds));
	}

	/** 추가. 이미 있으면 그대로. 없거나 숨긴 상품이면 404 */
	@PutMapping("/{productId}")
	public ResBookmarkDTO add(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		return ResBookmarkDTO.from(bookmarkService.add(userId(jwt), productId));
	}

	/** 해제. 없어도 204 */
	@DeleteMapping("/{productId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		bookmarkService.remove(userId(jwt), productId);
	}

	private static long userId(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
