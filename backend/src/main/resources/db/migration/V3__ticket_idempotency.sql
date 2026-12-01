-- 建单幂等：客户端幂等键 + 窗口去重所需的索引。
--
-- 幂等键由前端在建单弹窗打开时生成（UUID），随请求头 Idempotency-Key 一起提交；
-- 同一报单人在同一幂等键下只允许一张单，撞键时服务端把已有单据原样返回。
-- 唯一索引允许多个 NULL：没带幂等键的老客户端不受影响。
--
-- 为什么拆成三条而不是一条 ALTER：TiDB 不允许在同一条 ALTER 里给「刚加的列」建索引，
-- 会报 Error 1072 column does not exist: client_request_id（MySQL 8 允许，本地不会暴露）。
-- 三条各自原子，失败时不会留下半张表。

ALTER TABLE ticket
    ADD COLUMN client_request_id VARCHAR(64) NULL COMMENT '客户端幂等键（Idempotency-Key），同一报单人内唯一' AFTER requester_id;

ALTER TABLE ticket
    ADD UNIQUE KEY uk_ticket_requester_request (requester_id, client_request_id);

ALTER TABLE ticket
    ADD KEY idx_ticket_requester_created (requester_id, created_at);
