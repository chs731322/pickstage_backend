package com.pickstage.backend.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.pickstage.backend.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    List<Comment> findByPostIdAndDeletedAtIsNullAndHiddenAtIsNullOrderByCreatedAtAsc(Long postId);

    List<Comment> findByParentIdAndDeletedAtIsNullOrderByCreatedAtAsc(Long parentId);

    // 목록에 보여줄 댓글 수 (삭제된 댓글 제외)
    long countByPostIdAndDeletedAtIsNullAndHiddenAtIsNull(Long postId);

    // 관리자 회원 활동 내역
    List<Comment> findTop100ByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);

    @Query("SELECT e.id FROM Comment e WHERE e.userId = :userId")
    List<Long> findIdsByUserId(@Param("userId") Long userId);
}
