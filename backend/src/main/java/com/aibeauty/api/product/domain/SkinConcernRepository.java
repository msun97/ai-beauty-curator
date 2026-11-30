package com.aibeauty.api.product.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SkinConcernRepository extends JpaRepository<SkinConcern, Long> {

	List<SkinConcern> findAllByOrderByDisplayOrder();
}
