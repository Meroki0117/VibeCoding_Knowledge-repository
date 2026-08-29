package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.entity.Note;
import com.example.knowledge.repository.NoteRepository;
import com.example.knowledge.security.CurrentUser;
import jakarta.transaction.Transactional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/notes")
class NoteController {
    private final NoteRepository notes;

    NoteController(NoteRepository notes) {
        this.notes = notes;
    }

    @GetMapping
    ApiResponse<List<Note>> list(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(notes.findByUserIdOrderByUpdatedAtDesc(user.id()));
    }

    @GetMapping("/{id}")
    ApiResponse<Note> get(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        return ApiResponse.ok(getOwned(user.id(), id));
    }

    @PostMapping
    @Transactional
    ApiResponse<Note> create(@AuthenticationPrincipal CurrentUser user, @RequestBody SaveNoteRequest request) {
        Note note = new Note();
        note.userId = user.id();
        apply(note, request);
        return ApiResponse.ok(notes.save(note));
    }

    @PutMapping("/{id}")
    @Transactional
    ApiResponse<Note> update(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id,
                             @RequestBody SaveNoteRequest request) {
        Note note = getOwned(user.id(), id);
        apply(note, request);
        note.updatedAt = Instant.now();
        return ApiResponse.ok(notes.save(note));
    }

    private Note getOwned(Long userId, Long id) {
        return notes.findByIdAndUserId(id, userId).orElseThrow(() -> new SecurityException("无权访问该笔记"));
    }

    private void apply(Note note, SaveNoteRequest request) {
        note.title = request.title() == null || request.title().isBlank() ? "未命名笔记" : request.title().trim();
        note.content = request.content() == null ? "" : request.content();
        note.fontSize = Math.min(32, Math.max(12, request.fontSize() == null ? 16 : request.fontSize()));
        note.color = request.color() == null || request.color().isBlank() ? "#18212f" : request.color();
    }
}

record SaveNoteRequest(String title, String content, Integer fontSize, String color) {}
