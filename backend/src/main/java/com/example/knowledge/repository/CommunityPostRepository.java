package com.example.knowledge.repository;

import com.example.knowledge.entity.CommunityPost;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommunityPostRepository extends JpaRepository<CommunityPost, Long> {
    List<CommunityPost> findByVisibilityOrderByCreatedAtDesc(String visibility);
    Optional<CommunityPost> findByIdAndVisibility(Long id, String visibility);
}
