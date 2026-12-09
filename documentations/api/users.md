# Users: public profile and follows

All endpoints need a signed-in user. Write endpoints (PUT/DELETE) are refused with **403** `account.disabled` for a disabled account.

## GET /api/users/{id}

Public profile. Never contains email or phone. **404** if the id does not exist.

```json
{ "id": 7, "username": "alice", "fullname": "Alice", "avatar": null, "role": "USER",
  "joinedAt": "2026-01-01T00:00:00Z", "status": "ACTIVE",
  "threadCount": 3, "commentCount": 12, "followerCount": 4, "followingCount": 2, "followedByMe": false }
```

`status` is `ACTIVE`, `DISABLED` or `DELETED`. For `DISABLED` and `DELETED` only `id`, `username`, `fullname`, `avatar` and `status` are returned (the UI shows a banner), including on a user's own profile; ADMIN and MODERATOR still get the full profile of a `DISABLED` user. Counts cover public, listed threads and visible comments only.

## GET /api/users/{id}/comments

Paged `{id, body, createdAt, threadId, threadTitle}`: the user's visible comments on listed public threads. Empty for a restricted profile.
Threads of a user: `GET /api/threads/user/{id}` (empty for a restricted profile unless staff).

## Following

| Method | Path | Description |
|--------|------|-------------|
| PUT | `/api/users/{id}/follow` | Follow a user (idempotent). **400** `follow.user.self` for yourself, `follow.user.unavailable` for a disabled or deleted account. |
| DELETE | `/api/users/{id}/follow` | Unfollow (idempotent). |
| GET | `/api/me/follows/users` | Paged public `UserResponse` of followed users (deleted accounts omitted). |
| GET | `/api/threads/{id}/follow` | `{ "followed": true|false }` |
| PUT | `/api/threads/{id}/follow` | Follow a thread you can read (**403/404** otherwise). Idempotent. |
| DELETE | `/api/threads/{id}/follow` | Unfollow. |
| GET | `/api/me/follows/threads` | Paged `ThreadResponse` of followed threads you can still read, newest follow first. |

Follows double as bookmarks. Rows are removed with the thread or user (`on delete cascade`).

Notifications: `FOLLOWED_THREAD_COMMENT` (new comment on a followed thread) and `FOLLOWED_USER_POST` (a followed user posts a public thread). One notification per person per comment (priority reply > thread owner > follow); the actor is never notified; disabled/deleted followers are skipped; a private thread only notifies staff followers. Sent in batches of 500.
