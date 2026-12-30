package com.pickstage.backend.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.pickstage.backend.entity.VenueReview;

@Repository
public interface VenueReviewRepository extends JpaRepository<VenueReview, Long> {

    List<VenueReview> findByVenueIdAndDeletedAtIsNullAndHiddenAtIsNull(Long venueId);

    // 내가 작성한 후기 목록 조회
    Page<VenueReview> findByUserIdAndDeletedAtIsNullAndHiddenAtIsNullOrderByCreatedAtDesc(
            Long userId,
            Pageable pageable
    );

    // 관리자 회원 활동 내역
    List<VenueReview> findTop100ByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);

    @Query("SELECT e.id FROM VenueReview e WHERE e.userId = :userId")
    List<Long> findIdsByUserId(@Param("userId") Long userId);
}
