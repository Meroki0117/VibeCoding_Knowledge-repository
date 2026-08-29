# 小范围知识库与内容社区平台 MVP

前后端分离 MVP：

- Frontend: Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus
- Backend: Spring Boot 3 + Spring Security + JWT + JPA
- Database: MySQL
- Cache / RAG chunk store: Redis

## Run Backend

```powershell
cd backend
mvn spring-boot:run
```

Backend starts at `http://localhost:8081`.

Default backend data services:

- MySQL: `localhost:3306`
- Database: `knowledge_community`
- Username: `root`
- Password: `123456`
- Redis: `localhost:6379`, database `3`, no password
- Local Redis directory: `D:\Redis-x64-5.0.14.1`
- Aliyun OSS endpoint: `https://oss-cn-beijing.aliyuncs.com`

## Run Frontend

```powershell
cd frontend
npm install
npm run dev
```

Frontend starts at `http://localhost:5174`.

## Implemented MVP Scope

- Register, login, logout, JWT auth
- Personal documents: upload, create, edit, delete, reindex
- Text extraction through Apache Tika
- Local chunking with metadata in MySQL and chunk text in Redis
- AI chat API with citation snippets and DeepSeek answer provider
- Community posts, likes, comments, owner/admin delete rules

## Next Production Steps

- Store embeddings in PostgreSQL + pgvector
- Add Redis rate limits for upload and chat
- Add MinIO/S3 object storage adapter
- Add moderation workflow for public community content
