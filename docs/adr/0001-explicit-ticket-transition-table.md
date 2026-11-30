# 状态机用显式转移表 + 角色守卫，不用 service 里的 if/else

## Status

accepted

## Context

`Ticket` 的五态流转（`PENDING`→`IN_PROGRESS`→`RESOLVED`→`CLOSED`，加`CANCELLED`与驳回、重开）
是这份代码最核心的业务规则，也是面试和后续需求变更最常被追问的地方。最省事的写法是在
`TicketService` 里对每个动作写一组 `if (status == X && role == Y)`，但那样每条规则会散落在
四五个方法里：`CLOSED` 能不能驳回、`AGENT` 能不能取消别人的工单，只能靠通读代码回答。

## Decision

把「谁能把哪个状态推到哪个状态」收敛成**一张声明式转移表**（`TicketTransition`），
每行 = 起始状态 + 目标状态 + 允许的**Role** + 额外前置条件（如 `RESOLVED` 必须带**Resolution**、
`IN_PROGRESS` 必须有**Agent**）。`TicketService` 只做三件事：查表、校验前置条件、落库并写
**Activity**。数据库层用 `version` 列做乐观锁，避免两个人同时把同一张单从`RESOLVED`推到相反的
状态。

## Consequences

- 新增一条流转只改表，不改 service；测试可以对表做参数化覆盖（非法边全部断言 409）。
- 角色守卫与业务前置条件都集中在**Ticket**上下文内，`auth` 只负责认人、不负责判权。
- 代价是多了一层抽象：读代码时要先看表再看 service。为压缩这个代价，表本身用枚举而非配置
  文件，保证"跳转定义"能直接落到规则上。
