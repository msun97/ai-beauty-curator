package com.aibeauty.api.review.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.aibeauty.api.product.domain.SkinType;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	/**
	 * 상품 리뷰 최신순 (FR-REV-01). 작성일이 없는 리뷰는 뒤로, 같은 날이면 나중에 등록한 것부터.
	 * skinType을 주면 그 피부 타입을 밝힌 리뷰만 (FR-REV-08).
	 */
	@EntityGraph(attributePaths = "dataSource")
	@Query(value = """
			select r from Review r
			where r.productId = :productId and (:skinType is null or r.reviewerSkinType = :skinType)
			order by r.writtenAt desc nulls last, r.id desc
			""", countQuery = """
			select count(r) from Review r
			where r.productId = :productId and (:skinType is null or r.reviewerSkinType = :skinType)
			""")
	Page<Review> findLatest(@Param("productId") long productId, @Param("skinType") SkinType skinType,
			Pageable pageable);
}
