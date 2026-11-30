# Work Order Platform

一个内部 IT/运维服务台：**报单人**提**工单**，**处理人**接单并推进**流转**，**管理员**管人管数
据。所有工单都挂在**客户**（内部部门或外部客户）名下。

## Language

### 主体

**Ticket**（工单）:
一条待解决的请求，从被提交到被关闭的整个生命周期都在这个聚合内。
_Avoid_: 任务、issue、order、record

**Customer**（客户）:
工单归属的组织单位，是一个部门或一家外部客户；只能被停用，不能被删除。
_Avoid_: 用户、账号、tenant

**User**（用户）:
登录系统的人。每个 **User** 只有一个 **Role**，且可以同时是某些 **Ticket** 的 **Requester**
或 **Agent**。
_Avoid_: 账号、员工、member

**Role**（角色）:
`EMPLOYEE`（只报单、只看自己的）、`AGENT`（看全部、接单、推进）、`ADMIN`（另加用户与客户管理）。
_Avoid_: 权限组、用户类型

**Requester**（报单人）:
提交某张 **Ticket** 的 **User**，是这张工单的唯一验收人。
_Avoid_: 发起人、提交者、客户

**Agent**（处理人）:
被指派处理某张 **Ticket** 的 **User**；一张工单同一时刻至多一个。
_Avoid_: 负责人、owner、assignee

**Access Policy**（访问策略）:
判定「谁能看、谁能动」的唯一模块：报单人的数据边界（只看自己提交的）、工单可见性、流转前的归属、
指派与改派的角色限制，以及这张单当前可执行的动作列表。它不管「状态能不能这么变」——那是 **Transition**；
它只管「这个人有没有资格做这一次」。
_Avoid_: 权限工具类、权限拦截器、ACL

### 工单内部

**Status**（状态）:
**Ticket** 在生命周期中的位置，共五个值：`PENDING`（待受理）、`IN_PROGRESS`（处理中）、
`RESOLVED`（待确认）、`CLOSED`（已关闭）、`CANCELLED`（已取消）。
_Avoid_: 阶段、state、进度

**Transition**（流转）:
一次**Status**变化，由某个**Role**在满足前置条件时触发；不是任意状态都能到任意状态。
_Avoid_: 修改状态、更新、change

**Assignment**（指派）:
把**Ticket**的**Agent**设为一个具体**User**，同时把**Status**从`PENDING`推到`IN_PROGRESS`。
_Avoid_: 分配、认领（认领是 Agent 自己指派给自己）

**Resolution**（处理结论）:
**Ticket**进入`RESOLVED`时必填的一段说明，是**Requester**验收的对象。
_Avoid_: 备注、回复、答案

**Activity**（处理记录）:
挂在**Ticket**上的一条不可变时间线事件，记录状态变化、指派、评论。
_Avoid_: 日志、历史、comment（评论只是 Activity 的一种）

**Priority**（优先级）:
`LOW` / `MEDIUM` / `HIGH` / `URGENT`，只影响列表排序与导出，不参与**Transition**判定。
_Avoid_: 紧急度、级别

**Category**（分类）:
`HARDWARE` / `SOFTWARE` / `NETWORK` / `ACCOUNT` / `OTHER`，用于筛选与统计。
_Avoid_: 类型、标签

### 查询与导出

**Ticket Filter**（工单筛选）:
列表与导出共用的那组查询条件：状态、优先级、分类、客户、处理人、关键词、创建时间区间，外加排序字段与分页。
由一次 HTTP 请求的参数归一化而来；枚举、排序字段、页码、页大小任一处不合法都是参数错误，不静默兜底。
它只描述「用户想要什么」，不描述「谁能看什么」——报单人数据边界由调用方显式传入。
_Avoid_: 查询参数、search params、criteria、条件 DTO

## 明确不做

- 工单的**子任务**、**审批流**、**SLA 计时**：本期不引入，避免和**Transition**抢语义。
- **Customer**的层级树：客户是平的，不做父子关系。
