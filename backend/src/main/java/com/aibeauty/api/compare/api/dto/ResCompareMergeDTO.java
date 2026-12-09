package com.aibeauty.api.compare.api.dto;

import java.util.List;

import com.aibeauty.api.compare.application.CompareListService;

/**
 * 비회원 비교 목록을 옮긴 결과 (FR-CMP-01).
 *
 * @param list 옮긴 뒤의 계정 비교 목록
 * @param notAdded 없거나 숨긴 상품, 자리가 없어 못 담은 상품. 화면이 "비교 목록이 가득 차 N개는 담지 못했어요" 같은 안내를 띄운다
 */
public record ResCompareMergeDTO(ResCompareListDTO list, List<Long> notAdded) {

	public static ResCompareMergeDTO from(CompareListService.MergeResult result) {
		return new ResCompareMergeDTO(ResCompareListDTO.from(result.list()), result.notAdded());
	}
}
