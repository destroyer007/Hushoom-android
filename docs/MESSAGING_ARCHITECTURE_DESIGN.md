# Hushroom Messaging Architecture & Design Specification

This document provides the complete technical specification and architecture design for **Hushroom's Reliable Real-Time Messaging System**, covering the Android client (`Hushroom-Android`) and Node.js/PostgreSQL backend (`Hushroom-BE`).

---

## 1. Objectives & Guarantees

- **Zero Silent Message Loss**: Every message is persisted locally on the client (Room DB) and durably committed on the backend (PostgreSQL) before confirmation.
- **Strict Idempotency**: Network retries reuse the same client-generated `client_message_id` (UUID), preventing duplicate messages on backend and recipient devices.
- **Per-Message Delivery & Read Tracking**: Replaces cumulative read cursors with individual per-message, per-user delivery and read receipts (`message_receipts`).
- **Independent Ephemeral Expiry**: Expired message content is deleted while sequence tombstones and receipt histories are preserved so gap synchronization never stalls.
- **Offline-First Android Architecture**: Local Room Database is the single source of truth for the UI (`UI -> ViewModel -> Repository -> Room -> Flow -> UI`).

---

## 2. Overall Architecture

```text
                               ANDROID APPLICATION
                                        |
                             ┌──────────┴──────────┐
                             |                     |
                          UI Layer             Room Database
                       (Jetpack Compose)      (SQLite Local Cache)
                             |                     |
                         ViewModel                 |
                             |                     |
                       Chat Repository <───────────┘
                             |
                      ┌──────┴───────────┐
                      |                  |
               Socket Service      WorkManager
             (Socket.IO Client)  (Background Retry)
                      |
                 Socket.IO
                      |
                NODE.JS BACKEND
                      |
             ┌────────┴────────┐
             |                 |
         Express REST      Socket.IO
             |                 |
             └────────┬────────┘
                      |
               Group Message Service
                      |
               POSTGRESQL DATABASE
                      |
             ┌────────┴────────┬───────────────────┐
             |                 |                   |
       group_messages   message_receipts    message_outbox
                                                   |
                                             Outbox Worker
                                                   |
                                            Socket.IO Broadcast
                                                   |
                                              Recipients
```

---

## 3. The 3 Independent Core Mechanisms

| Mechanism | Location | Responsibility |
| :--- | :--- | :--- |
| **`message_outbox`** | Backend (PostgreSQL) | Ensures reliable event publication from backend DB commits to Socket.IO room broadcasts. |
| **`message_receipts`** | Backend & Android Room | Tracks per-message, per-recipient `delivered_at` and `read_at` timestamps independently of sequence sync. |
| **`last_synced_sequence`** | Android Room DB | Tracks contiguous sequence position per conversation for offline recovery and gap filling. |

---

## 4. Data Schemas

### 4.1 Backend Database Schema (PostgreSQL)

```sql
-- Messages Table
CREATE TABLE app.group_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id UUID NOT NULL REFERENCES app.groups(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES app.users(id),
    content TEXT,
    type VARCHAR(20) NOT NULL DEFAULT 'TEXT',
    seq_no BIGINT NOT NULL,
    is_anonymous BOOLEAN DEFAULT FALSE,
    is_deleted BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    expire_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX idx_group_messages_seq ON app.group_messages(group_id, seq_no);

-- Per-Message Receipts Table
CREATE TABLE app.message_receipts (
    message_id UUID NOT NULL REFERENCES app.group_messages(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES app.users(id) ON DELETE CASCADE,
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    PRIMARY KEY (message_id, user_id)
);
CREATE INDEX idx_message_receipts_user ON app.message_receipts(user_id, delivered_at, read_at);

-- Transactional Outbox Table
CREATE TABLE app.message_outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id UUID NOT NULL,
    group_id UUID NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ DEFAULT NOW(),
    processed_at TIMESTAMPTZ
);
```

### 4.2 Android Room Database Schema (SQLite)

```kotlin
// Message Entity
@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["group_id", "seq_no"]),
        Index(value = ["group_id", "status"]),
        Index(value = ["server_message_id"])
    ]
)
data class MessageEntity(
    @PrimaryKey @ColumnInfo(name = "client_message_id") val clientMessageId: String,
    @ColumnInfo(name = "server_message_id") val serverMessageId: String? = null,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "sender_id") val senderId: String? = null,
    @ColumnInfo(name = "sender_name") val senderName: String,
    @ColumnInfo(name = "sender_avatar") val senderAvatar: String? = null,
    @ColumnInfo(name = "content") val content: String? = null,
    @ColumnInfo(name = "type") val type: String = "TEXT",
    @ColumnInfo(name = "is_anonymous") val isAnonymous: Boolean = false,
    @ColumnInfo(name = "is_own") val isOwn: Boolean = false,
    @ColumnInfo(name = "status") val status: MessageStatus = MessageStatus.PENDING,
    @ColumnInfo(name = "seq_no") val seqNo: Long = 0,
    @ColumnInfo(name = "delivered_count") val deliveredCount: Int = 0,
    @ColumnInfo(name = "read_count") val readCount: Int = 0,
    @ColumnInfo(name = "recipient_count") val recipientCount: Int = 0,
    @ColumnInfo(name = "is_expired") val isExpired: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "expires_at") val expiresAt: Long? = null
)

// Per-User Message Receipt Entity
@Entity(
    tableName = "message_receipts",
    primaryKeys = ["message_id", "user_id"],
    indices = [Index(value = ["user_id"])]
)
data class MessageReceiptEntity(
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "delivered_at") val deliveredAt: Long? = null,
    @ColumnInfo(name = "read_at") val readAt: Long? = null
)

// Conversation Sync Cursor Entity
@Entity(tableName = "conversation_cursors")
data class ConversationCursorEntity(
    @PrimaryKey @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "last_synced_sequence") val lastSyncedSequence: Long = 0L
)
```

---

## 5. End-to-End Data Flows

### 5.1 Outgoing Message Flow
1. **Client**: Generate unique `client_message_id = UUID()`.
2. **Client**: Save to Room DB with status `PENDING`. UI updates immediately (Optimistic Rendering).
3. **Client**: Transmit `SEND_MESSAGE` payload via Socket.IO with native `Ack` callback.
4. **Backend**: Authenticate user, check idempotency by `client_message_id`, allocate sequence number `seq_no`, and insert into `group_messages`, `message_outbox`, and `message_receipts` in one atomic PostgreSQL transaction.
5. **Backend**: Return native Socket ACK with `{ serverMessageId, seqNo, status: "SENT" }`.
6. **Client**: Upon receiving ACK callback, update Room DB status to `SENT`.

```text
[Compose UI] ──> Room DB (PENDING) ──> Socket.IO (SEND_MESSAGE) ──> PostgreSQL Tx
                                                                          │
[Compose UI] <── Room DB (SENT) <── Socket Native Ack (serverMessageId) <─┘
```

### 5.2 Recipient Delivery Receipt Flow
1. **Backend Outbox Worker**: Polls `message_outbox` (`SKIP LOCKED`) and broadcasts `NEW_MESSAGE` to active group Socket room.
2. **Recipient Client**: Receives `NEW_MESSAGE` -> Inserts into Room DB with status `DELIVERED`.
3. **Recipient Client**: Upon successful Room transaction commit -> Emits `MESSAGE_DELIVERED` event `{ messageId }` to backend.
4. **Backend**: Updates `message_receipts.delivered_at = NOW()` where `message_id = $1 AND user_id = $2`.
5. **Backend**: Broadcasts `MESSAGE_RECEIPT_UPDATE` to sender `{ messageId, deliveredCount, readCount, recipientCount }`.
6. **Sender Client**: Updates Room DB aggregate counts -> Compose UI updates to **Double Grey Checkmarks**.

### 5.3 Recipient Read Receipt Flow
1. **Recipient Client**: User opens `ChatRoomScreen` and views messages on screen.
2. **Recipient Client**: Emits `MESSAGE_READ` `{ messageIds: [...] }`.
3. **Backend**: Updates `message_receipts.read_at = NOW()` where `delivered_at IS NOT NULL`.
4. **Backend**: Broadcasts `MESSAGE_RECEIPT_UPDATE` to sender.
5. **Sender Client**: Updates Room DB status to `READ` -> Compose UI updates to **Double Bioluminescent Glowing Checkmarks**.

### 5.4 Sequence Gap Synchronization Flow
1. **Client**: On app start or socket reconnect, query Room DB for `lastSyncedSequence` of the group.
2. **Client**: Emit `SYNC_CONVERSATION` `{ groupId, afterSeqNo: lastSyncedSequence }`.
3. **Backend**: Fetch missing messages where `seq_no > afterSeqNo`.
4. **Client**: Insert returned messages and sequence tombstones into Room DB -> Advance `lastSyncedSequence`.

### 5.5 UI Rendering & Sender Name Display Rules
- **1-1 Conversations (`isGroup = false`)**: Sender names are omitted above message bubbles for both sent and received messages.
- **Group Conversations (`isGroup = true`)**:
  - **First Message in Block**: Sender names are rendered above the message bubble for the first message in a consecutive block from a recipient.
  - **Consecutive Message Grouping**: Subsequent consecutive messages from the same sender omit the sender name header.
  - **Sender Switch / Own Messages**: When the sender changes or following an own message ("Me"), the next received message begins a new sequence block and displays the sender name.
  - **Deleted / Ephemeral Message Awareness**: Non-visible / deleted messages (`isDeleted = true`) are skipped during calculation so that the top visible message in a sequence correctly displays the sender name header.

---

## 6. Socket.IO Event Contracts

| Event Name | Direction | Payload |
| :--- | :--- | :--- |
| **`SEND_MESSAGE`** | Client -> Server | `{ clientMessageId, groupId, content, type, isAnonymous, expireAt }` |
| **`MESSAGE_DELIVERED`** | Client -> Server | `{ messageId }` |
| **`MESSAGE_READ`** | Client -> Server | `{ messageIds: [...] }` |
| **`SYNC_CONVERSATION`** | Client -> Server | `{ groupId, afterSeqNo }` |
| **`NEW_MESSAGE`** | Server -> Client | `{ id, clientMessageId, groupId, content, type, sender, seqNo, createdAt, expireAt }` |
| **`MESSAGE_RECEIPT_UPDATE`** | Server -> Client | `{ messageId, userId, deliveredAt, readAt, deliveredCount, readCount, recipientCount }` |

---

## 7. Edge Cases & Resilience Strategy

- **App Killed / Offline During Sending**: Messages remain in Room DB as `PENDING`. `MessageReceiptRetryWorker` (WorkManager) re-sends them when `NetworkType.CONNECTED` is satisfied.
- **Lost Server ACK**: Network drops before ACK reaches sender -> Client retries sending with original `client_message_id` -> Backend idempotency logic returns existing `serverMessageId` without duplicating records.
- **Message Content Expiration**: `EphemeralExpiryManager` wipes `content = NULL` on expired messages, but preserves `seq_no` tombstones and receipt records so synchronization and read history remain intact.
