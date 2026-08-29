package com.example.knowledge.service;

import com.example.knowledge.dto.ChunkSyncResult;
import com.example.knowledge.dto.Citation;
import com.example.knowledge.dto.RetrievedChunk;
import com.example.knowledge.dto.SaveDocumentRequest;
import com.example.knowledge.entity.Document;
import com.example.knowledge.entity.DocumentChunk;
import com.example.knowledge.entity.QaMessage;
import com.example.knowledge.repository.DocumentChunkRepository;
import com.example.knowledge.repository.DocumentRepository;
import jakarta.transaction.Transactional;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class KnowledgeBaseService {
    private final DocumentRepository documents;
    private final DocumentChunkRepository chunks;
    private final RedisChunkStore chunkStore;
    private final Tika tika = new Tika();
    private final Path storageDir;

    public KnowledgeBaseService(DocumentRepository documents, DocumentChunkRepository chunks, RedisChunkStore chunkStore,
                         @Value("${app.storage.local-dir}") String storageDir) {
        this.documents = documents;
        this.chunks = chunks;
        this.chunkStore = chunkStore;
        this.storageDir = Path.of(storageDir);
    }

    @Transactional
    public Document createTextDocument(Long userId, SaveDocumentRequest request) {
        Document doc = new Document();
        doc.userId = userId;
        doc.title = request.title();
        doc.sourceType = "ONLINE";
        doc.contentType = "text/markdown";
        doc.content = normalizeUserEditedContent(request.content());
        doc.status = "indexed";
        documents.save(doc);
        reindex(userId, doc.id);
        return doc;
    }

    @Transactional
    public Document updateTextDocument(Long userId, Long id, SaveDocumentRequest request) {
        Document doc = getOwned(userId, id);
        doc.title = request.title();
        doc.content = normalizeUserEditedContent(request.content());
        doc.status = "indexed";
        doc.failureReason = null;
        doc.updatedAt = Instant.now();
        documents.save(doc);
        reindex(userId, doc.id);
        return doc;
    }

    @Transactional
    public Document upload(Long userId, MultipartFile file) {
        if (file.isEmpty()) throw new IllegalArgumentException("文件不能为空");
        String name = file.getOriginalFilename() == null ? "untitled" : file.getOriginalFilename();
        if (documents.existsByUserIdAndTitle(userId, name)) {
            throw new IllegalArgumentException("请勿重复上传");
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".pdf") || lower.endsWith(".docx") || lower.endsWith(".txt") || lower.endsWith(".md"))) {
            throw new IllegalArgumentException("仅支持 PDF / DOCX / TXT / Markdown");
        }
        try {
            Files.createDirectories(storageDir);
            Path path = storageDir.resolve(System.currentTimeMillis() + "-" + name).normalize();
            file.transferTo(path);
            Document doc = new Document();
            doc.userId = userId;
            doc.title = name;
            doc.sourceType = "UPLOAD";
            doc.contentType = file.getContentType();
            doc.storagePath = path.toString();
            doc.status = "parsing";
            documents.save(doc);
            try {
                doc.content = normalizeExtractedContent(tika.parseToString(path));
                doc.status = "indexed";
                doc.updatedAt = Instant.now();
                documents.save(doc);
                reindex(userId, doc.id);
            } catch (Exception parseError) {
                doc.status = "failed";
                doc.failureReason = parseError.getMessage();
                documents.save(doc);
            }
            return doc;
        } catch (IOException ex) {
            throw new IllegalArgumentException("文件保存失败");
        }
    }

    public Document getOwned(Long userId, Long id) {
        return documents.findByIdAndUserId(id, userId).orElseThrow(() -> new SecurityException("无权访问该文档"));
    }

    public Document getOwnedForDisplay(Long userId, Long id) {
        Document doc = getOwned(userId, id);
        doc.content = "UPLOAD".equals(doc.sourceType)
                ? normalizeExtractedContent(doc.content)
                : normalizeUserEditedContent(doc.content);
        return doc;
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Document doc = getOwned(userId, id);
        deleteChunks(userId, id);
        documents.delete(doc);
    }

    @Transactional
    public int reindex(Long userId, Long documentId) {
        Document doc = getOwned(userId, documentId);
        deleteChunks(userId, documentId);
        List<String> parts = split(doc.content == null ? "" : doc.content);
        for (int i = 0; i < parts.size(); i++) {
            String text = parts.get(i);
            String redisKey = chunkStore.buildKey(userId, documentId, i);
            chunkStore.put(redisKey, text);
            DocumentChunk chunk = new DocumentChunk();
            chunk.userId = userId;
            chunk.documentId = documentId;
            chunk.chunkIndex = i;
            chunk.redisKey = redisKey;
            chunk.charCount = text.length();
            chunk.byteCount = text.getBytes(StandardCharsets.UTF_8).length;
            chunk.preview = preview(text);
            chunk.embeddingJson = "[]";
            chunks.save(chunk);
        }
        doc.status = "indexed";
        doc.updatedAt = Instant.now();
        documents.save(doc);
        return parts.size();
    }

    @Transactional
    public ChunkSyncResult syncOldDocumentChunks(Long userId) {
        int documentCount = 0;
        int chunkCount = 0;
        for (Document doc : documents.findByUserIdOrderByUpdatedAtDesc(userId)) {
            String normalized = "UPLOAD".equals(doc.sourceType)
                    ? normalizeExtractedContent(doc.content)
                    : normalizeUserEditedContent(doc.content);
            doc.content = normalized;
            doc.status = "indexed";
            doc.failureReason = null;
            doc.updatedAt = Instant.now();
            documents.save(doc);
            chunkCount += reindex(userId, doc.id);
            documentCount++;
        }
        return new ChunkSyncResult(documentCount, chunkCount);
    }

    public List<RetrievedChunk> retrieve(Long userId, String question) {
        return retrieve(userId, question, 5);
    }

    public List<RetrievedChunk> retrieve(Long userId, String question, int limit) {
        QueryTerms terms = extractTerms(question);
        if (terms.isEmpty()) return List.of();
        List<RetrievedChunk> found = new ArrayList<>();
        String normalizedQuestion = normalizeForSearch(question == null ? "" : question);
        List<Document> userDocuments = documents.findByUserIdOrderByUpdatedAtDesc(userId);
        Map<Long, Document> documentMap = userDocuments.stream()
                .collect(java.util.stream.Collectors.toMap(document -> document.id, document -> document));
        Set<Long> mentionedDocumentIds = mentionedDocumentIds(normalizedQuestion, userDocuments);
        for (DocumentChunk chunk : chunks.findByUserIdOrderByIdDesc(userId)) {
            boolean documentMentioned = mentionedDocumentIds.contains(chunk.documentId);
            if (!mentionedDocumentIds.isEmpty() && !documentMentioned) continue;
            String text = chunkStore.get(chunk.redisKey);
            if (text == null || text.isBlank()) continue;
            Document document = documentMap.get(chunk.documentId);
            int score = score(normalizeForSearch(text), document == null ? "" : normalizeForSearch(document.title), terms);
            if (documentMentioned) score += 40;
            if (score >= Math.max(6, terms.minimumScore()) || documentMentioned) {
                found.add(new RetrievedChunk(chunk, text, score + Math.max(0, 1000 - chunk.chunkIndex),
                        document == null ? "" : document.title));
            }
        }
        List<RetrievedChunk> result = found.stream()
                .sorted(Comparator.comparing(RetrievedChunk::score).reversed()
                        .thenComparing(Comparator.comparing((RetrievedChunk c) -> c.text().length()).reversed()))
                .limit(Math.max(1, limit))
                .toList();
        if (!result.isEmpty() || mentionedDocumentIds.isEmpty()) return result;
        return fallbackMentionedDocumentChunks(userId, mentionedDocumentIds);
    }

    private Set<Long> mentionedDocumentIds(String normalizedQuestion, List<Document> documents) {
        Set<Long> result = new LinkedHashSet<>();
        for (Document document : documents) {
            String title = normalizeForSearch(document.title);
            String titleWithoutExtension = title.replaceFirst("\\.[a-z0-9]{1,8}$", "");
            if (!title.isBlank() && normalizedQuestion.contains(title)) {
                result.add(document.id);
            } else if (titleWithoutExtension.length() >= 3 && normalizedQuestion.contains(titleWithoutExtension)) {
                result.add(document.id);
            }
        }
        return result;
    }

    private List<RetrievedChunk> fallbackMentionedDocumentChunks(Long userId, Set<Long> documentIds) {
        List<RetrievedChunk> result = new ArrayList<>();
        for (DocumentChunk chunk : chunks.findByUserIdOrderByIdDesc(userId)) {
            if (!documentIds.contains(chunk.documentId)) continue;
            String text = chunkStore.get(chunk.redisKey);
            if (text == null || text.isBlank()) continue;
            Document document = getOwned(userId, chunk.documentId);
            result.add(new RetrievedChunk(chunk, text, 1000 - chunk.chunkIndex, document.title));
        }
        return result.stream()
                .sorted(Comparator.comparing((RetrievedChunk c) -> c.metadata().chunkIndex))
                .limit(5)
                .toList();
    }

    private QueryTerms extractTerms(String question) {
        String lower = normalizeForSearch(question == null ? "" : question);
        Set<String> keywords = new LinkedHashSet<>();
        Set<String> phrases = new LinkedHashSet<>();
        String[] words = lower.split("[\\s，。！？、,.!?;；:：()（）\\[\\]【】\"'《》<>]+");
        for (String word : words) {
            if (word.length() >= 2 && !isStopWord(word)) keywords.add(word);
            collectCjkTerms(word, phrases);
        }
        collectCjkTerms(lower, phrases);
        return new QueryTerms(new ArrayList<>(keywords), new ArrayList<>(phrases));
    }

    private void collectCjkTerms(String text, Set<String> terms) {
        StringBuilder cjk = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.UnicodeScript.of(ch) == Character.UnicodeScript.HAN) {
                cjk.append(ch);
            } else {
                addBigrams(cjk, terms);
                cjk.setLength(0);
            }
        }
        addBigrams(cjk, terms);
    }

    private void addBigrams(StringBuilder text, Set<String> terms) {
        if (text.length() < 2) return;
        if (text.length() >= 3) {
            for (int i = 0; i < text.length() - 2; i++) {
                terms.add(text.substring(i, i + 3));
            }
        }
        for (int i = 0; i < text.length() - 1; i++) {
            terms.add(text.substring(i, i + 2));
        }
    }

    private int score(String text, String title, QueryTerms terms) {
        int score = 0;
        int matched = 0;
        for (String keyword : terms.keywords()) {
            if (text.contains(keyword)) {
                score += 8 + Math.min(8, keyword.length());
                matched++;
            }
            if (!title.isBlank() && title.contains(keyword)) {
                score += 12;
            }
        }
        for (String phrase : terms.phrases()) {
            if (text.contains(phrase)) {
                score += phrase.length() >= 3 ? 5 : 2;
                matched++;
            }
            if (!title.isBlank() && title.contains(phrase)) {
                score += 5;
            }
        }
        if (matched >= 2) score += matched * 3;
        return score;
    }

    private boolean isStopWord(String word) {
        return Set.of("什么", "怎么", "如何", "这个", "那个", "一下", "请问", "是否", "可以", "需要", "以及", "进行").contains(word);
    }

    private void deleteChunks(Long userId, Long documentId) {
        List<DocumentChunk> existing = chunks.findByDocumentIdAndUserIdOrderByChunkIndex(documentId, userId);
        chunkStore.delete(existing.stream().map(chunk -> chunk.redisKey).toList());
        chunks.deleteByDocumentIdAndUserId(documentId, userId);
    }

    public List<Citation> citationsForMessages(Long userId, List<QaMessage> messages) {
        List<Long> ids = citedChunkIds(messages);
        if (ids.isEmpty()) return List.of();
        List<DocumentChunk> foundChunks = chunks.findByIdInAndUserId(ids, userId);
        Map<Long, DocumentChunk> chunkMap = foundChunks.stream()
                .collect(java.util.stream.Collectors.toMap(chunk -> chunk.id, chunk -> chunk));
        Set<Long> documentIds = foundChunks.stream().map(chunk -> chunk.documentId).collect(java.util.stream.Collectors.toSet());
        Map<Long, Document> documentMap = documents.findByIdInAndUserId(documentIds, userId).stream()
                .collect(java.util.stream.Collectors.toMap(document -> document.id, document -> document));
        List<Citation> result = new ArrayList<>();
        for (Long id : ids) {
            DocumentChunk chunk = chunkMap.get(id);
            if (chunk == null) continue;
            Document document = documentMap.get(chunk.documentId);
            result.add(toCitation(chunk, document));
        }
        return result;
    }

    public List<RetrievedChunk> retrievedForMessages(Long userId, List<QaMessage> messages, int limit) {
        List<Long> ids = citedChunkIds(messages);
        if (ids.isEmpty()) return List.of();
        List<DocumentChunk> foundChunks = chunks.findByIdInAndUserId(ids, userId);
        Map<Long, DocumentChunk> chunkMap = foundChunks.stream()
                .collect(java.util.stream.Collectors.toMap(chunk -> chunk.id, chunk -> chunk));
        Set<Long> documentIds = foundChunks.stream().map(chunk -> chunk.documentId)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, Document> documentMap = documents.findByIdInAndUserId(documentIds, userId).stream()
                .collect(java.util.stream.Collectors.toMap(document -> document.id, document -> document));
        List<RetrievedChunk> result = new ArrayList<>();
        for (Long id : ids) {
            DocumentChunk chunk = chunkMap.get(id);
            if (chunk == null) continue;
            String text = chunkStore.get(chunk.redisKey);
            if (text == null || text.isBlank()) continue;
            Document document = documentMap.get(chunk.documentId);
            result.add(new RetrievedChunk(chunk, text, 2000 - result.size(), document == null ? "未知文档" : document.title));
            if (result.size() >= Math.max(1, limit)) break;
        }
        return result;
    }

    private List<Long> citedChunkIds(List<QaMessage> messages) {
        return messages.stream()
                .map(message -> message.citedChunkIds)
                .filter(Objects::nonNull)
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(Long::valueOf)
                .distinct()
                .toList();
    }

    public List<Citation> citationsForRetrieved(Long userId, List<RetrievedChunk> retrievedChunks) {
        if (retrievedChunks.isEmpty()) return List.of();
        Set<Long> documentIds = retrievedChunks.stream()
                .map(retrieved -> retrieved.metadata().documentId)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, Document> documentMap = documents.findByIdInAndUserId(documentIds, userId).stream()
                .collect(java.util.stream.Collectors.toMap(document -> document.id, document -> document));
        return retrievedChunks.stream()
                .map(retrieved -> toCitation(retrieved.metadata(), documentMap.get(retrieved.metadata().documentId)))
                .toList();
    }

    Citation toCitation(DocumentChunk chunk, Document document) {
        return new Citation(
                chunk.id,
                chunk.documentId,
                chunk.chunkIndex,
                document == null ? "未知文档" : document.title,
                chunkStore.get(chunk.redisKey)
        );
    }

    private List<String> split(String text) {
        List<String> result = new ArrayList<>();
        String clean = normalizeContent(text);
        int maxSize = 900;
        int minSize = 260;
        StringBuilder current = new StringBuilder();
        for (String paragraph : clean.split("\\n{2,}")) {
            String part = paragraph.trim();
            if (part.isEmpty()) continue;
            if (current.length() + part.length() + 2 <= maxSize) {
                if (!current.isEmpty()) current.append("\n\n");
                current.append(part);
                continue;
            }
            if (current.length() >= minSize) {
                result.add(current.toString());
                current.setLength(0);
            }
            appendLongPart(result, current, part, maxSize, minSize);
        }
        if (!current.isEmpty()) result.add(current.toString());
        return result;
    }

    private void appendLongPart(List<String> result, StringBuilder current, String text, int maxSize, int minSize) {
        for (String sentence : text.split("(?<=[。！？.!?])")) {
            String clean = sentence.trim();
            if (clean.isEmpty()) continue;
            if (clean.length() > maxSize) {
                if (!current.isEmpty()) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                for (int i = 0; i < clean.length(); i += maxSize) {
                    result.add(clean.substring(i, Math.min(clean.length(), i + maxSize)));
                }
            } else if (current.length() + clean.length() + 1 <= maxSize) {
                if (!current.isEmpty()) current.append(' ');
                current.append(clean);
            } else {
                if (current.length() >= minSize) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                current.append(clean);
            }
        }
    }

    private String preview(String text) {
        String clean = normalizeContent(text).replace("\n", " ").trim();
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    private String normalizeContent(String text) {
        return normalizeUserEditedContent(text);
    }

    private String normalizeUserEditedContent(String text) {
        if (text == null) return "";
        return text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\u00A0', ' ')
                .replace('\u3000', ' ')
                .replaceAll("[\\uFFFD]+", "")
                .replaceAll("[\\t\\x0B\\f ]+", " ")
                .replaceAll("(?m)^\\s+", "")
                .replaceAll("(?m)\\s+$", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String normalizeExtractedContent(String text) {
        String clean = normalizeUserEditedContent(text);
        clean = normalizeLatexSegments(clean);
        clean = joinSoftWrappedLines(clean);
        clean = normalizeLatexSegments(clean);
        return clean.replaceAll("\\n{3,}", "\n\n").trim();
    }

    private String joinSoftWrappedLines(String text) {
        String[] lines = text.split("\\n", -1);
        StringBuilder builder = new StringBuilder();
        String previous = "";
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isBlank()) {
                if (!builder.isEmpty() && builder.charAt(builder.length() - 1) != '\n') builder.append('\n');
                if (!builder.isEmpty() && !builder.toString().endsWith("\n\n")) builder.append('\n');
                previous = "";
                continue;
            }
            if (builder.isEmpty()) {
                builder.append(line);
            } else if (!previous.isBlank() && shouldJoinLines(previous, line)) {
                builder.append(' ').append(line);
            } else {
                if (builder.charAt(builder.length() - 1) != '\n') builder.append('\n');
                builder.append(line);
            }
            previous = line;
        }
        return builder.toString();
    }

    private boolean shouldJoinLines(String previous, String current) {
        if (previous.endsWith("$$") || current.startsWith("$$")) return false;
        if (previous.endsWith("\\]") || current.startsWith("\\[")) return false;
        if (current.matches("^([#>*\\-+]|\\d+[.)、]).*")) return false;
        if (previous.matches(".*[。！？.!?；;：:]$")) return false;
        if (previous.matches(".*[=+\\-*/^_,，、(（\\[{]$")) return true;
        if (current.matches("^[=+\\-*/^_},，、)）\\]}].*")) return true;
        if (current.startsWith("\\") || previous.endsWith("\\")) return true;
        return previous.length() < 120 && current.length() < 120;
    }

    private String normalizeLatexSegments(String text) {
        String result = text;
        result = normalizeDelimitedLatex(result, "$$", "$$");
        result = normalizeDelimitedLatex(result, "\\[", "\\]");
        result = normalizeDelimitedLatex(result, "\\(", "\\)");
        return result;
    }

    private String normalizeDelimitedLatex(String text, String open, String close) {
        Pattern pattern = Pattern.compile(Pattern.quote(open) + "(.*?)" + Pattern.quote(close), Pattern.DOTALL);
        Matcher matcher = pattern.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String body = matcher.group(1)
                    .replace('\u00A0', ' ')
                    .replace('\u3000', ' ')
                    .replaceAll("\\s*\\n\\s*", " ")
                    .replaceAll("\\\\\\s+([A-Za-z]+)", "\\\\$1")
                    .replaceAll("\\s+", " ")
                    .trim();
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(open + body + close));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private String normalizeForSearch(String text) {
        return normalizeContent(text).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }
}

record QueryTerms(List<String> keywords, List<String> phrases) {
    boolean isEmpty() {
        return keywords.isEmpty() && phrases.isEmpty();
    }

    int minimumScore() {
        return keywords.size() >= 2 ? 12 : 6;
    }
}
