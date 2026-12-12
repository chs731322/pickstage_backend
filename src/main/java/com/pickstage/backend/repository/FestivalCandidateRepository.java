package com.pickstage.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.pickstage.backend.entity.FestivalCandidate;

public interface FestivalCandidateRepository extends JpaRepository<FestivalCandidate, Long> {

    // 이미 후보로 올렸던 공연 (등록·제외한 것도 다시 올리지 않는다)
    @Query("SELECT c.kopisId FROM FestivalCandidate c")
    List<String> findAllKopisIds();

    List<FestivalCandidate> findByStatusOrderByStartDateAsc(FestivalCandidate.Status status);
}
