-- 演示数据：四个演示账号（密码见 README）、四个客户、八张覆盖全部状态的工单
-- 账号密码：admin/Admin@123、agent1/Agent@123、agent2/Agent@123、employee1/Emp@123、employee2/Emp@123

INSERT INTO sys_user (id, username, password_hash, display_name, role, enabled, created_at, updated_at)
VALUES (1, 'admin', '$2a$10$lWT41lPkobSqbnMv7TaVB.cJ2.La48SzEJrJQrungo7jHAUpgKpwa', '系统管理员', 'ADMIN', 1, NOW(), NOW()),
       (2, 'agent1', '$2a$10$Ywx2bziwfEbCq68K8Ah2bOcviCnvukMWh4vs2WmdVtd22u1/Z1Z3C', '李工', 'AGENT', 1, NOW(), NOW()),
       (3, 'agent2', '$2a$10$Ywx2bziwfEbCq68K8Ah2bOcviCnvukMWh4vs2WmdVtd22u1/Z1Z3C', '王工', 'AGENT', 1, NOW(), NOW()),
       (4, 'employee1', '$2a$10$Tdy4ilR./amk7CPK.HbRHuV.BWJjvNTn4SOqTsaDC3aPbKgjJqUpS', '陈晓', 'EMPLOYEE', 1, NOW(), NOW()),
       (5, 'employee2', '$2a$10$Tdy4ilR./amk7CPK.HbRHuV.BWJjvNTn4SOqTsaDC3aPbKgjJqUpS', '赵敏', 'EMPLOYEE', 1, NOW(), NOW());

INSERT INTO customer (id, name, contact_name, contact_phone, remark, enabled, deleted, created_at, updated_at)
VALUES (1, '市场部', '刘洋', '020-8888 1001', '总部 12 楼，工位集中', 1, 0, NOW(), NOW()),
       (2, '财务部', '周倩', '020-8888 1002', '月末结算期报单较多', 1, 0, NOW(), NOW()),
       (3, '华东仓储中心', '孙磊', '021-6666 2001', '外仓，VPN 偶发断连', 1, 0, NOW(), NOW()),
       (4, '研发中心', '吴迪', '020-8888 1003', '内网权限申请走这里', 1, 0, NOW(), NOW());

INSERT INTO ticket (id, ticket_no, title, description, status, priority, category, customer_id, requester_id,
                    assignee_id, resolution, version, created_at, updated_at, resolved_at, closed_at)
VALUES (1, 'WO-20261118-0001', '打印机无法连接共享队列', '12 楼东侧打印机在系统里显示离线，重启打印机后仍然无法打印，急用。',
        'CLOSED', 'HIGH', 'HARDWARE', 1, 4, 2, '打印服务 IP 变更后未同步，已在打印服务器上更新端口并重新下发驱动。', 3,
        DATE_SUB(NOW(), INTERVAL 11 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY),
        DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_SUB(NOW(), INTERVAL 9 DAY)),
       (2, 'WO-20261119-0002', 'VPN 连接后无法访问内网系统', '在家办公时 VPN 显示已连接，但打不开 OA 与仓储系统，昨天还正常。',
        'CLOSED', 'URGENT', 'NETWORK', 3, 5, 3, '客户端路由表残留旧网段，清理后重新连接正常；已推送新的配置文件。', 3,
        DATE_SUB(NOW(), INTERVAL 9 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY),
        DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 7 DAY)),
       (3, 'WO-20261122-0003', '需要开通财务系统只读账号', '新同事入职，需要财务系统的只读权限，用于月度对账。',
        'RESOLVED', 'MEDIUM', 'ACCOUNT', 2, 4, 2, '已创建只读账号并加入 finance-readonly 组，请用新账号登录验证。', 2,
        DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY),
        DATE_SUB(NOW(), INTERVAL 2 DAY), NULL),
       (4, 'WO-20261125-0004', 'Excel 导出插件报错', '财务月度报表导出时提示“组件注册失败”，换浏览器也一样。',
        'IN_PROGRESS', 'HIGH', 'SOFTWARE', 2, 5, 3, NULL, 1,
        DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, NULL),
       (5, 'WO-20261126-0005', '会议室投屏无信号', '3 号会议室 HDMI 切换器没反应，客户来访前需要修好。',
        'IN_PROGRESS', 'URGENT', 'HARDWARE', 1, 4, 2, NULL, 1,
        DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, NULL),
       (6, 'WO-20261127-0006', '申请安装设计软件', '需要在新工位安装 Figma 桌面端与字体包。',
        'PENDING', 'LOW', 'SOFTWARE', 4, 5, NULL, NULL, 0,
        DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, NULL),
       (7, 'WO-20261128-0007', '仓储扫码枪频繁断连', '手持扫码枪每隔十几分钟掉线一次，重连后可以继续用，影响盘点。',
        'PENDING', 'HIGH', 'HARDWARE', 3, 4, NULL, NULL, 0,
        DATE_SUB(NOW(), INTERVAL 6 HOUR), DATE_SUB(NOW(), INTERVAL 6 HOUR), NULL, NULL),
       (8, 'WO-20261128-0008', '重复提交：打印机问题', '误操作重复提交，原单已解决，这张可以关闭。',
        'CANCELLED', 'LOW', 'OTHER', 1, 4, NULL, NULL, 1,
        DATE_SUB(NOW(), INTERVAL 4 HOUR), DATE_SUB(NOW(), INTERVAL 3 HOUR), NULL, DATE_SUB(NOW(), INTERVAL 3 HOUR));

INSERT INTO ticket_activity (ticket_id, type, from_status, to_status, operator_id, note, created_at)
VALUES (1, 'CREATED', NULL, 'PENDING', 4, '提交工单', DATE_SUB(NOW(), INTERVAL 11 DAY)),
       (1, 'ASSIGNED', 'PENDING', 'IN_PROGRESS', 2, '指派给 李工', DATE_SUB(NOW(), INTERVAL 11 DAY)),
       (1, 'STATUS_CHANGED', 'IN_PROGRESS', 'RESOLVED', 2, '打印服务 IP 变更后未同步，已在打印服务器上更新端口并重新下发驱动。', DATE_SUB(NOW(), INTERVAL 10 DAY)),
       (1, 'STATUS_CHANGED', 'RESOLVED', 'CLOSED', 4, '验收通过', DATE_SUB(NOW(), INTERVAL 9 DAY)),

       (2, 'CREATED', NULL, 'PENDING', 5, '提交工单', DATE_SUB(NOW(), INTERVAL 9 DAY)),
       (2, 'ASSIGNED', 'PENDING', 'IN_PROGRESS', 3, '指派给 王工', DATE_SUB(NOW(), INTERVAL 9 DAY)),
       (2, 'STATUS_CHANGED', 'IN_PROGRESS', 'RESOLVED', 3, '客户端路由表残留旧网段，清理后重新连接正常。', DATE_SUB(NOW(), INTERVAL 8 DAY)),
       (2, 'STATUS_CHANGED', 'RESOLVED', 'CLOSED', 5, '验收通过', DATE_SUB(NOW(), INTERVAL 7 DAY)),

       (3, 'CREATED', NULL, 'PENDING', 4, '提交工单', DATE_SUB(NOW(), INTERVAL 6 DAY)),
       (3, 'ASSIGNED', 'PENDING', 'IN_PROGRESS', 2, '认领', DATE_SUB(NOW(), INTERVAL 6 DAY)),
       (3, 'STATUS_CHANGED', 'IN_PROGRESS', 'RESOLVED', 2, '已创建只读账号并加入 finance-readonly 组，请用新账号登录验证。', DATE_SUB(NOW(), INTERVAL 2 DAY)),

       (4, 'CREATED', NULL, 'PENDING', 5, '提交工单', DATE_SUB(NOW(), INTERVAL 3 DAY)),
       (4, 'ASSIGNED', 'PENDING', 'IN_PROGRESS', 3, '认领', DATE_SUB(NOW(), INTERVAL 3 DAY)),
       (4, 'COMMENTED', 'IN_PROGRESS', 'IN_PROGRESS', 3, '已复现，怀疑是浏览器扩展拦截了 ActiveX 组件，正在联系厂商。', DATE_SUB(NOW(), INTERVAL 1 DAY)),

       (5, 'CREATED', NULL, 'PENDING', 4, '提交工单', DATE_SUB(NOW(), INTERVAL 2 DAY)),
       (5, 'ASSIGNED', 'PENDING', 'IN_PROGRESS', 2, '指派给 李工', DATE_SUB(NOW(), INTERVAL 2 DAY)),

       (6, 'CREATED', NULL, 'PENDING', 5, '提交工单', DATE_SUB(NOW(), INTERVAL 1 DAY)),
       (7, 'CREATED', NULL, 'PENDING', 4, '提交工单', DATE_SUB(NOW(), INTERVAL 6 HOUR)),
       (8, 'CREATED', NULL, 'PENDING', 4, '提交工单', DATE_SUB(NOW(), INTERVAL 4 HOUR)),
       (8, 'STATUS_CHANGED', 'PENDING', 'CANCELLED', 4, '重复提交，原单已解决', DATE_SUB(NOW(), INTERVAL 3 HOUR));
