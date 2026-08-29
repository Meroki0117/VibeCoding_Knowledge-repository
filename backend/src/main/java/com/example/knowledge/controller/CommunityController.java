package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.entity.CommunityPost;
import com.example.knowledge.entity.PostComment;
import com.example.knowledge.entity.PostLike;
import com.example.knowledge.repository.CommunityPostRepository;
import com.example.knowledge.repository.PostCommentRepository;
import com.example.knowledge.repository.PostLikeRepository;
import com.example.knowledge.security.CurrentUser;
import jakarta.transaction.Transactional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/community")
class CommunityController {
    private final CommunityPostRepository posts;
    private final PostLikeRepository likes;
    private final PostCommentRepository comments;

    CommunityController(CommunityPostRepository posts, PostLikeRepository likes, PostCommentRepository comments) {
        this.posts = posts;
        this.likes = likes;
        this.comments = comments;
    }

    @PostMapping("/posts")
    ApiResponse<CommunityPost> create(@AuthenticationPrincipal CurrentUser user, @RequestBody PostRequest request) {
        CommunityPost post = new CommunityPost();
        post.userId = user.id();
        post.title = request.title();
        post.content = request.content();
        post.visibility = request.visibility() == null ? "PUBLIC" : request.visibility();
        return ApiResponse.ok(posts.save(post));
    }

    @GetMapping("/posts")
    ApiResponse<List<PostSummary>> list() {
        return ApiResponse.ok(posts.findByVisibilityOrderByCreatedAtDesc("PUBLIC").stream().map(this::summary).toList());
    }

    @GetMapping("/posts/{id}")
    ApiResponse<PostDetail> get(@PathVariable Long id) {
        CommunityPost post = posts.findByIdAndVisibility(id, "PUBLIC").orElseThrow(() -> new IllegalArgumentException("内容不存在"));
        return ApiResponse.ok(new PostDetail(post, likes.countByPostId(id), comments.findByPostIdOrderByCreatedAt(id)));
    }

    @PutMapping("/posts/{id}")
    ApiResponse<CommunityPost> update(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id, @RequestBody PostRequest request) {
        CommunityPost post = posts.findById(id).orElseThrow(() -> new IllegalArgumentException("内容不存在"));
        ensureOwner(user, post.userId);
        post.title = request.title();
        post.content = request.content();
        post.visibility = request.visibility() == null ? post.visibility : request.visibility();
        post.updatedAt = Instant.now();
        return ApiResponse.ok(posts.save(post));
    }

    @DeleteMapping("/posts/{id}")
    ApiResponse<Void> delete(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        CommunityPost post = posts.findById(id).orElseThrow(() -> new IllegalArgumentException("内容不存在"));
        if (!user.id().equals(post.userId) && !"ADMIN".equals(user.role())) throw new SecurityException("只能删除自己的内容");
        posts.delete(post);
        return ApiResponse.ok(null);
    }

    @PostMapping("/posts/{id}/like")
    @Transactional
    ApiResponse<Void> like(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        posts.findByIdAndVisibility(id, "PUBLIC").orElseThrow(() -> new IllegalArgumentException("内容不存在"));
        if (!likes.existsByPostIdAndUserId(id, user.id())) {
            PostLike like = new PostLike();
            like.postId = id;
            like.userId = user.id();
            likes.save(like);
        }
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/posts/{id}/like")
    @Transactional
    ApiResponse<Void> unlike(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        likes.deleteByPostIdAndUserId(id, user.id());
        return ApiResponse.ok(null);
    }

    @PostMapping("/posts/{id}/comments")
    ApiResponse<PostComment> comment(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id, @RequestBody CommentRequest request) {
        posts.findByIdAndVisibility(id, "PUBLIC").orElseThrow(() -> new IllegalArgumentException("内容不存在"));
        PostComment comment = new PostComment();
        comment.postId = id;
        comment.userId = user.id();
        comment.content = request.content();
        return ApiResponse.ok(comments.save(comment));
    }

    @GetMapping("/posts/{id}/comments")
    ApiResponse<List<PostComment>> comments(@PathVariable Long id) {
        return ApiResponse.ok(comments.findByPostIdOrderByCreatedAt(id));
    }

    @DeleteMapping("/comments/{id}")
    ApiResponse<Void> deleteComment(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        PostComment comment = comments.findById(id).orElseThrow(() -> new IllegalArgumentException("评论不存在"));
        if (!user.id().equals(comment.userId) && !"ADMIN".equals(user.role())) throw new SecurityException("只能删除自己的评论");
        comments.delete(comment);
        return ApiResponse.ok(null);
    }

    private void ensureOwner(CurrentUser user, Long ownerId) {
        if (!user.id().equals(ownerId)) throw new SecurityException("只能编辑自己的内容");
    }

    private PostSummary summary(CommunityPost post) {
        return new PostSummary(post.id, post.userId, post.title, post.content, likes.countByPostId(post.id), post.createdAt);
    }
}

record PostRequest(String title, String content, String visibility) {}
record CommentRequest(String content) {}
record PostSummary(Long id, Long userId, String title, String content, long likes, Instant createdAt) {}
record PostDetail(CommunityPost post, long likes, List<PostComment> comments) {}
