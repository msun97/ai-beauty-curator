package com.aibeauty.api.bookmark.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.bookmark.api.dto.ResBookmarkDTO;
import com.aibeauty.api.bookmark.application.BookmarkService;

/** 북마크 (FR-SHR-01). 본인 것만 다룬다 (경로에 회원 ID 없음) */
@RestController
@RequestMapping("/api/users/me/bookmarks")
public class BookmarkController {

	private final BookmarkService bookmarkService;

	public BookmarkController(BookmarkService bookmarkService) {
		this.bookmarkService = bookmarkService;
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
