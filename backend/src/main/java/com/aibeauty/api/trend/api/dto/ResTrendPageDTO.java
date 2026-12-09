package com.aibeauty.api.trend.api.dto;

import java.util.List;

/**
 * 트렌드 순위 목록 (무한 스크롤). 다른 목록 응답에 기준 스냅샷을 더했다.
 *
 * @param basis 스냅샷이 아직 하나도 없으면 null (items도 비어 있다)
 * @param page 0부터 시작
 */
public record ResTrendPageDTO<T>(ResTrendBasisDTO basis, List<T> items, int page, int size, boolean hasNext) {
}
