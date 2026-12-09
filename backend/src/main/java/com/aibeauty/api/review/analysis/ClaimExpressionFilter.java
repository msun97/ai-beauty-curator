package com.aibeauty.api.review.analysis;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 요약 문장에서 효능을 단정하거나 의약품처럼 보이게 하는 표현을 찾는다 (NFR-AI-03). 찾으면 그 요약은 저장하지 않고 다시 요청한다.
 * <p>
 * 리뷰 원문을 인용한 근거 문장에는 쓰지 않는다. 원문은 고칠 수 없고, 화면에서 "리뷰 원문"으로 구분해 보여 준다.
 */
public final class ClaimExpressionFilter {

	private ClaimExpressionFilter() {
	}

	private record Rule(String label, Pattern pattern) {
	}

	private static final List<Rule> RULES = List.of(rule("치료", "치료"), rule("완치", "완치"), rule("처방", "처방"),
			rule("의학적", "의학적"), rule("부작용 없음", "부작용\\s*(이|은|도)?\\s*(전혀\\s*)?(없|제로|0)"),
			rule("100%", "100\\s*(%|퍼센트|프로)"), rule("누구에게나", "누구(에게|나)\\s*(나|다)?\\s*(맞|효과|좋)"),
			rule("모든 피부", "모든\\s*피부"), rule("확실한 효과", "확실(히|한|하게)\\s*(효과|개선|낫)"), rule("즉시 개선", "즉시\\s*(개선|효과|사라)"),
			rule("영구", "영구"), rule("기적", "기적"), rule("재생", "재생"), rule("아토피", "아토피"));

	private static Rule rule(String label, String regex) {
		return new Rule(label, Pattern.compile(regex));
	}

	/** @return 찾은 표현 이름 (없으면 빈 목록) */
	public static List<String> find(String text) {
		return RULES.stream().filter(rule -> rule.pattern().matcher(text).find()).map(Rule::label).toList();
	}
}
