package com.aibeauty.api.trend.collection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 검색어 트렌드 API (주간 상대값). 값은 요청 안의 모든 그룹을 통틀어 최댓값을 100으로 둔 상대값이다.
 * 사용자 요청 처리 중에는 부르지 않고 주간 수집 배치에서만 쓴다 (NFR-PERF-04).
 */
public interface DataLabClient {

	/** @param name 요청 안에서 그룹을 구분하는 이름 (응답의 title로 돌아온다) */
	record Group(String name, List<String> keywords) {
	}

	record Request(LocalDate startDate, LocalDate endDate, List<Group> groups) {
	}

	/** @param period 주의 시작일 */
	record Point(LocalDate period, BigDecimal ratio) {
	}

	/**
	 * 정해진 횟수만큼 다시 시도한 뒤에도 실패하면 {@link DataLabException}.
	 *
	 * @return 그룹 이름별 주간 값
	 */
	Map<String, List<Point>> fetch(Request request);

	class DataLabException extends RuntimeException {

		private final boolean retryable;

		public DataLabException(String message, boolean retryable) {
			super(message);
			this.retryable = retryable;
		}

		public boolean retryable() {
			return retryable;
		}
	}
}
