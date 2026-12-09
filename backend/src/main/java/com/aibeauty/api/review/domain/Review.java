package com.aibeauty.api.review.domain;

import java.time.Instant;
import java.time.LocalDate;

import com.aibeauty.api.product.domain.DataSource;
import com.aibeauty.api.product.domain.SkinType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 리뷰 원문 (docs/ERD.md 5장). 분석 결과(review_analyses)와 분리해, 프롬프트가 바뀌어도 원문에서 다시 분석한다.
 * 원문은 그대로 보관하고 개인정보 마스킹은 외부 AI로 보낼 때 한다 (FR-REV-06).
 * 등록은 파일 일괄 등록(ReviewImportService)으로만 한다.
 */
@Entity
@Table(name = "reviews")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "product_id", nullable = false)
	private Long productId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "data_source_id")
	private DataSource dataSource;

	/** 출처 안에서의 식별자. (출처, external_id)가 같으면 같은 리뷰 (중복 등록 방지) */
	@Column(nullable = false)
	private String externalId;

	@Column(nullable = false)
	private String content;

	private Short rating;

	/** 작성자가 밝힌 피부 타입. 있을 때만 */
	@Enumerated(EnumType.STRING)
	private SkinType reviewerSkinType;

	private LocalDate writtenAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ReviewAnalysisStatus analysisStatus;

	@Column(nullable = false)
	private Instant createdAt;
}
