package com.pickstage.backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.pickstage.backend.entity.PostLike;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    // 이미 좋아요했는지 확인
    boolean existsByPostIdAndUserId(Long postId, Long userId);

    // 좋아요 취소
    void deleteByPostIdAndUserId(Long postId, Long userId);

    // 관리자 회원 활동 내역
    List<PostLike> findTop100ByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);
}
