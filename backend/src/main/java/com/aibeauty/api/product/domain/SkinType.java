package com.aibeauty.api.product.domain;

/**
 * 피부 타입 (FR-PRF-01, docs/skin-classification.md). 프로필에서는 하나만 고르고, 상품에는 적합한 타입을 여러 개 태깅한다.
 * 코드는 DB CHECK 제약(user_skin_profiles, product_skin_types)과 같아야 한다.
 * 민감성은 타입과 겹칠 수 있어 별도 항목(is_sensitive)으로 받는다.
 */
public enum SkinType {

	DRY("건성", "세안 후 얼굴이 당기고, 오후에도 유분이 거의 올라오지 않아요"),
	OILY("지성", "얼굴 전체에 유분이 많고, 오후가 되면 번들거려요"),
	COMBINATION("복합성", "이마·코(T존)는 번들거리고, 볼은 건조하거나 보통이에요"),
	NORMAL("중성", "당김이나 번들거림이 크지 않고 대체로 편안해요");

	private final String label;
	private final String description;

	SkinType(String label, String description) {
		this.label = label;
		this.description = description;
	}

	public String label() {
		return label;
	}

	/** 사용자가 자기 타입을 고를 수 있게 돕는 한 줄 설명 */
	public String description() {
		return description;
	}
}
