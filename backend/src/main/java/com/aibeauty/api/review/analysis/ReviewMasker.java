package com.aibeauty.api.review.analysis;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 외부 AI API로 보내기 전에 리뷰 본문의 개인정보로 보이는 부분을 가린다 (FR-REV-06).
 * <p>
 * 형식이 뚜렷한 것(이메일, 링크, 주민번호, 전화번호, 계좌·카드 번호처럼 긴 숫자, @아이디)은 표시 문자로 바꾼다. 가린 뒤에도 긴 숫자가 남았거나
 * 연락처를 남기려는 문구가 있으면 무엇을 가려야 할지 확실하지 않으므로 분석에서 뺀다(EXCLUDED). 사람 이름은 형식만으로 찾을 수 없어 가리지 않는다.
 * <p>
 * 가린 본문이 프롬프트에 들어가고, 근거 문장 검사와 저장도 가린 본문 기준이다. 그래서 화면의 근거 문장에도 개인정보가 나오지 않는다.
 */
public final class ReviewMasker {

	private ReviewMasker() {
	}

	/**
	 * @param text 가린 본문 (excluded면 null)
	 * @param excludeReason 분석에서 뺀 이유 (로그·관리 화면용, 원문은 담지 않는다)
	 */
	public record Masked(String text, boolean excluded, String excludeReason) {

		static Masked of(String text) {
			return new Masked(text, false, null);
		}

		static Masked exclude(String reason) {
			return new Masked(null, true, reason);
		}
	}

	private record Rule(Pattern pattern, String replacement) {
	}

	// 순서가 중요하다: 주민번호를 전화번호·긴 숫자보다, 이메일을 @아이디보다 먼저 가린다.
	// 번호류는 숫자가 10개 이상일 때만 가린다 (날짜 2026-11-30, 용량 등은 남긴다)
	private static final List<Rule> RULES = List.of(
			new Rule(Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+"), "[이메일]"),
			new Rule(Pattern.compile("(https?://|www\\.)\\S+", Pattern.CASE_INSENSITIVE), "[링크]"),
			new Rule(Pattern.compile("(?<!\\d)\\d{6}\\s*-\\s*[1-8]\\d{6}(?!\\d)"), "[주민번호]"),
			new Rule(Pattern.compile("(?<!\\d)(\\+82[-.\\s]?0?|0)\\d{1,2}[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)"), "[연락처]"),
			new Rule(Pattern.compile("(?<![\\d-])(?=(?:\\d-?){10})\\d{2,6}(-\\d{2,7}){2,3}(?![\\d-])"), "[번호]"),
			new Rule(Pattern.compile("(?<!\\d)\\d{10,}(?!\\d)"), "[번호]"),
			new Rule(Pattern.compile("(?<![\\w@])@[A-Za-z0-9_.]{2,30}"), "[아이디]"));

	/** 가린 뒤에도 남은 숫자 10개 이상 (공백·점으로 끊어 쓴 번호 등). 날짜(숫자 8개)는 남긴다 */
	private static final Pattern LEFTOVER_NUMBER = Pattern.compile("\\d(?:[\\s.\\-]?\\d){9,}");

	/** 연락처를 남기려는 문구: 무엇이 연락처인지 형식으로 알 수 없다 */
	private static final Pattern CONTACT_PHRASE = Pattern.compile(
			"카톡\\s*(아이디|ID|id)|오픈\\s*채팅|연락\\s*(주세요|바랍니다|부탁)|(아이디|ID|id)\\s*[:：]|번호\\s*[:：]|계좌\\s*[:：]",
			Pattern.CASE_INSENSITIVE);

	public static Masked mask(String content) {
		String text = content;
		for (Rule rule : RULES) {
			text = rule.pattern().matcher(text).replaceAll(rule.replacement());
		}
		if (LEFTOVER_NUMBER.matcher(text).find()) {
			return Masked.exclude("가리지 못한 긴 숫자");
		}
		if (CONTACT_PHRASE.matcher(text).find()) {
			return Masked.exclude("연락처를 남기는 문구");
		}
		return Masked.of(text);
	}
}
