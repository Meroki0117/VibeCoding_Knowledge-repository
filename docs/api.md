# MVP API

Base URL: `http://localhost:8081/api`

Protected endpoints require `Authorization: Bearer <token>`.

## Auth

- `POST /auth/register`
- `POST /auth/login`
- `POST /auth/logout`
- `GET /users/me`

## Knowledge Base

- `POST /kb/documents/upload`
- `POST /kb/documents`
- `GET /kb/documents`
- `GET /kb/documents/{id}`
- `PUT /kb/documents/{id}`
- `DELETE /kb/documents/{id}`
- `POST /kb/documents/{id}/reindex`

## Chat

- `POST /kb/chat`
- `GET /kb/chat/sessions`
- `GET /kb/chat/sessions/{id}`

## Community

- `POST /community/posts`
- `GET /community/posts`
- `GET /community/posts/{id}`
- `PUT /community/posts/{id}`
- `DELETE /community/posts/{id}`
- `POST /community/posts/{id}/like`
- `DELETE /community/posts/{id}/like`
- `POST /community/posts/{id}/comments`
- `GET /community/posts/{id}/comments`
- `DELETE /community/comments/{id}`
