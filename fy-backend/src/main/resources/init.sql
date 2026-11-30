-- 副业培训平台 - 初始化 SQL（阶段 2：教学主线）
-- 在 MySQL 中执行：mysql -uroot -proot < init.sql
-- 或者连接 fy_db 后执行本文件
--
-- 覆盖范围（对应《数据库设计.md》阶段 2）：
--   用户模块   user_info（加 role）
--   课程模块   course_category（三级树）、course_teacher、course_info（扩展）、course_catalogue、course_content
--   学习模块   learning_lesson、learning_record
--   考试模块   exam_question、exam_record
--   交易模块   trade_order、trade_order_detail、trade_pay_order
-- 说明：阶段 3（营销 promotion_*、AI ai_*、Provider provider_*）后续单独追加，不在此文件。

CREATE DATABASE IF NOT EXISTS fy_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE fy_db;

-- ============ 用户模块 ============
DROP TABLE IF EXISTS user_info;
CREATE TABLE user_info (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(50)  NOT NULL COMMENT '用户名',
    password    VARCHAR(100) NOT NULL COMMENT '密码（BCrypt）',
    phone       VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    nickname    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    avatar      VARCHAR(255) DEFAULT NULL COMMENT '头像',
    role        TINYINT      NOT NULL DEFAULT 2 COMMENT '角色：0-超级管理员 1-运营 2-学员 3-讲师/服务者 4-客户',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用 1-正常',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_phone (phone),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB COMMENT ='用户表';

-- 超级管理员种子账号（固定 id=100，避免与课程测试数据引用的 user_id=1/2 冲突）
-- 默认密码 123456（BCrypt 加密），生产环境请务必修改
INSERT INTO user_info (id, username, password, phone, nickname, role, status) VALUES
(100, 'admin', '$2a$10$iAb21xX05Kh.KjvnV.HqWux5OXcIYyrDWZkMbFbLCoynnj7LvTweO', '13900000000', '超级管理员', 0, 1);

-- ============ 课程模块 ============
-- 课程分类（三级树）
DROP TABLE IF EXISTS course_category;
CREATE TABLE course_category (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    name        VARCHAR(50) NOT NULL COMMENT '分类名',
    parent_id   BIGINT      NOT NULL DEFAULT 0 COMMENT '父级ID，一级为0',
    level       TINYINT     NOT NULL COMMENT '层级：1/2/3',
    priority    INT         NOT NULL DEFAULT 0 COMMENT '同级排序，越小越前',
    status      TINYINT     NOT NULL DEFAULT 1 COMMENT '0-禁用 1-正常',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_parent (parent_id)
) ENGINE = InnoDB COMMENT ='课程分类（三级树）';

-- 讲师表
DROP TABLE IF EXISTS course_teacher;
CREATE TABLE course_teacher (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '讲师ID',
    user_id       BIGINT        NOT NULL COMMENT '关联 user_info.id（role=3）',
    name          VARCHAR(50)   NOT NULL COMMENT '讲师名（对外展示）',
    title         VARCHAR(50)   DEFAULT NULL COMMENT '讲师头衔',
    photo         VARCHAR(500)  DEFAULT NULL COMMENT '形象照',
    specialties   JSON          DEFAULT NULL COMMENT '擅长领域，如 ["私厨家宴","商业冷餐"]',
    years_exp     INT           DEFAULT NULL COMMENT '从业年限',
    certificate   VARCHAR(500)  DEFAULT NULL COMMENT '资质证明',
    intro         VARCHAR(1000) DEFAULT NULL COMMENT '讲师简介',
    audit_status  TINYINT       NOT NULL DEFAULT 0 COMMENT '入驻审核：0-待审核 1-通过 2-拒绝',
    reject_reason VARCHAR(500)  DEFAULT NULL COMMENT '拒绝原因',
    avg_score     DECIMAL(3,2)  NOT NULL DEFAULT 5.00 COMMENT '综合评分',
    course_count  INT           NOT NULL DEFAULT 0 COMMENT '开课数',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user (user_id),
    KEY idx_audit (audit_status)
) ENGINE = InnoDB COMMENT ='讲师表';

-- 课程主表（阶段 2 扩展：三级分类、免费标记、多状态等）
DROP TABLE IF EXISTS course_info;
CREATE TABLE course_info (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '课程ID',
    name           VARCHAR(100) NOT NULL COMMENT '课程名称',
    cover          VARCHAR(255) DEFAULT NULL COMMENT '封面图',
    price          INT          NOT NULL DEFAULT 0 COMMENT '价格（分）',
    intro          TEXT         COMMENT '课程简介',
    teacher_id     BIGINT       DEFAULT NULL COMMENT '讲师ID',
    course_type    TINYINT      NOT NULL DEFAULT 2 COMMENT '1-直播课 2-录播课',
    course_mode    TINYINT      NOT NULL DEFAULT 1 COMMENT '授课方式：1-线上 2-线下',
    first_cate_id  BIGINT       DEFAULT NULL COMMENT '一级分类ID',
    second_cate_id BIGINT       DEFAULT NULL COMMENT '二级分类ID',
    third_cate_id  BIGINT       DEFAULT NULL COMMENT '三级分类ID',
    is_free        TINYINT      NOT NULL DEFAULT 0 COMMENT '0-付费 1-免费',
    student_count  INT          NOT NULL DEFAULT 0 COMMENT '学习人数',
    status         TINYINT      NOT NULL DEFAULT 2 COMMENT '1-待上架 2-已上架 3-下架 4-已完结',
    purchase_start DATETIME     DEFAULT NULL COMMENT '购买开始时间',
    purchase_end   DATETIME     DEFAULT NULL COMMENT '购买截止时间',
    section_num    INT          NOT NULL DEFAULT 0 COMMENT '总节数',
    media_duration INT          NOT NULL DEFAULT 0 COMMENT '总时长（秒）',
    valid_duration INT          DEFAULT NULL COMMENT '学习有效期（月），NULL=永久',
    score          INT          NOT NULL DEFAULT 0 COMMENT '评价得分（45=4.5星）',
    cert_name      VARCHAR(100) DEFAULT NULL COMMENT '结业证书名称',
    cert_desc      VARCHAR(500) DEFAULT NULL COMMENT '结业证书说明',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_teacher (teacher_id),
    KEY idx_first_cate (first_cate_id),
    KEY idx_third_cate (third_cate_id),
    KEY idx_status (status)
) ENGINE = InnoDB COMMENT ='课程表';

-- 课程目录（章节/小节，共用一张表 + cata_type 区分）
DROP TABLE IF EXISTS course_catalogue;
CREATE TABLE course_catalogue (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '目录ID',
    course_id   BIGINT       NOT NULL COMMENT '所属课程',
    draft_id    BIGINT       DEFAULT NULL COMMENT '草稿ID',
    name        VARCHAR(100) NOT NULL COMMENT '章节名',
    cata_type   TINYINT      NOT NULL COMMENT '1-章 2-小节',
    parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '父级，顶级为0',
    media_id    BIGINT       DEFAULT NULL COMMENT '媒体资源ID',
    media_url   VARCHAR(500) DEFAULT NULL COMMENT '媒体URL',
    duration    INT          DEFAULT NULL COMMENT '时长（秒）',
    free        TINYINT      NOT NULL DEFAULT 0 COMMENT '是否免费试看',
    sort        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_course (course_id)
) ENGINE = InnoDB COMMENT ='课程目录（章节/小节）';

-- 小节内容（富文本/练习题）
DROP TABLE IF EXISTS course_content;
CREATE TABLE course_content (
    id          BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    cata_id     BIGINT     NOT NULL COMMENT '关联目录ID',
    draft_id    BIGINT     DEFAULT NULL COMMENT '草稿ID',
    content     MEDIUMTEXT COMMENT '富文本正文/练习题JSON',
    create_time DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT    NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_cata (cata_id)
) ENGINE = InnoDB COMMENT ='小节内容';

-- ============ 学习模块 ============
-- 学员课表（支付成功后预生成）
DROP TABLE IF EXISTS learning_lesson;
CREATE TABLE learning_lesson (
    id          BIGINT  NOT NULL AUTO_INCREMENT COMMENT '主键',
    course_id   BIGINT  NOT NULL COMMENT '课程',
    section_id  BIGINT  NOT NULL COMMENT '小节',
    user_id     BIGINT  NOT NULL COMMENT '学员',
    learned     TINYINT NOT NULL DEFAULT 0 COMMENT '是否已学',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_section_user (course_id, section_id, user_id),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT ='学员课表';

-- 学习进度
DROP TABLE IF EXISTS learning_record;
CREATE TABLE learning_record (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT   NOT NULL COMMENT '学员',
    course_id   BIGINT   NOT NULL COMMENT '课程',
    section_id  BIGINT   NOT NULL COMMENT '小节',
    moment      INT      NOT NULL DEFAULT 0 COMMENT '已观看秒数（断点续播）',
    finished    TINYINT  NOT NULL DEFAULT 0 COMMENT '是否看完',
    finish_time DATETIME DEFAULT NULL COMMENT '完成时间',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user (user_id),
    KEY idx_section (section_id)
) ENGINE = InnoDB COMMENT ='学习进度';

-- ============ 考试模块 ============
-- 结业题库
DROP TABLE IF EXISTS exam_question;
CREATE TABLE exam_question (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    course_id   BIGINT        NOT NULL COMMENT '所属课程',
    type        TINYINT       NOT NULL COMMENT '1-单选 2-多选 3-判断 4-填空 5-问答',
    title       VARCHAR(500)  NOT NULL COMMENT '题干',
    content     TEXT          COMMENT '选项/参考答案',
    answer      VARCHAR(500)  DEFAULT NULL COMMENT '正确答案',
    score       INT           NOT NULL DEFAULT 5 COMMENT '分值',
    analysis    VARCHAR(1000) DEFAULT NULL COMMENT '答案解析',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_course (course_id)
) ENGINE = InnoDB COMMENT ='结业题库';

-- 考试记录
DROP TABLE IF EXISTS exam_record;
CREATE TABLE exam_record (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    course_id   BIGINT       NOT NULL COMMENT '课程',
    user_id     BIGINT       NOT NULL COMMENT '考生',
    score       DECIMAL(5,2) DEFAULT NULL COMMENT '得分',
    passed      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否通过',
    answers     JSON         DEFAULT NULL COMMENT '作答明细',
    finish_time DATETIME     DEFAULT NULL COMMENT '交卷时间',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user_course (user_id, course_id)
) ENGINE = InnoDB COMMENT ='考试记录';

-- ============ 交易模块 ============
-- 订单主表（课程/服务共用，order_type 区分）
DROP TABLE IF EXISTS trade_order;
CREATE TABLE trade_order (
    id              BIGINT       NOT NULL COMMENT '订单ID（雪花）',
    user_id         BIGINT       NOT NULL COMMENT '下单人',
    order_type      TINYINT      NOT NULL COMMENT '1-课程订单 2-服务订单',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '1-待支付 2-已支付 3-已关闭 4-已完成 5-已退款 6-退款中',
    total_amount    INT          NOT NULL COMMENT '订单总额（分）',
    real_amount     INT          NOT NULL COMMENT '实付金额（分）',
    discount_amount INT          NOT NULL DEFAULT 0 COMMENT '优惠金额（分）',
    coupon_ids      JSON         DEFAULT NULL COMMENT '使用的优惠券ID',
    pay_channel     VARCHAR(30)  DEFAULT NULL COMMENT 'alipay/wechat',
    pay_time        DATETIME     DEFAULT NULL COMMENT '支付时间',
    close_time      DATETIME     DEFAULT NULL COMMENT '关闭时间',
    finish_time     DATETIME     DEFAULT NULL COMMENT '完成时间',
    message         VARCHAR(500) DEFAULT NULL COMMENT '状态备注',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user_type (user_id, order_type),
    KEY idx_status (status)
) ENGINE = InnoDB COMMENT ='订单主表';

-- 订单明细（商品快照）
DROP TABLE IF EXISTS trade_order_detail;
CREATE TABLE trade_order_detail (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_id        BIGINT       NOT NULL COMMENT '订单ID',
    user_id         BIGINT       NOT NULL COMMENT '下单人',
    item_type       TINYINT      NOT NULL COMMENT '1-课程 2-服务',
    item_id         BIGINT       NOT NULL COMMENT '课程ID/服务ID',
    item_name       VARCHAR(100) NOT NULL COMMENT '商品名称快照',
    item_cover_url  VARCHAR(500) DEFAULT NULL COMMENT '封面快照',
    price           INT          NOT NULL COMMENT '单价（分）',
    discount_amount INT          NOT NULL DEFAULT 0 COMMENT '本条目优惠',
    real_pay_amount INT          NOT NULL COMMENT '本条目实付',
    refund_status   TINYINT      DEFAULT NULL COMMENT '退款状态',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_order (order_id),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT ='订单明细';

-- 支付流水
DROP TABLE IF EXISTS trade_pay_order;
CREATE TABLE trade_pay_order (
    id               BIGINT       NOT NULL COMMENT '支付流水号',
    biz_order_no     BIGINT       NOT NULL COMMENT '业务订单ID',
    biz_pay_channel  VARCHAR(30)  NOT NULL COMMENT '支付渠道',
    biz_refund_no    BIGINT       DEFAULT NULL COMMENT '退款单号',
    amount           INT          NOT NULL COMMENT '支付金额（分）',
    status           TINYINT      NOT NULL DEFAULT 1 COMMENT '1-待提交 2-待支付 3-成功 4-失败 5-已关闭',
    pay_success_time DATETIME     DEFAULT NULL COMMENT '支付成功时间',
    result_code      VARCHAR(50)  DEFAULT NULL COMMENT '渠道返回码',
    result_msg       VARCHAR(200) DEFAULT NULL COMMENT '渠道返回信息',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted          TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_biz_order (biz_order_no)
) ENGINE = InnoDB COMMENT ='支付流水';

-- ============ 测试数据 ============
-- 课程分类（三级树示例：设计/编程/烹饪）
INSERT INTO course_category (id, name, parent_id, level, priority, status) VALUES
(1,   '设计', 0,  1, 1, 1),
(2,   '编程', 0,  1, 2, 1),
(3,   '烹饪', 0,  1, 3, 1),
(11,  'UI设计',   1, 2, 1, 1),
(12,  '视觉设计', 1, 2, 2, 1),
(21,  '后端开发', 2, 2, 1, 1),
(22,  '前端开发', 2, 2, 2, 1),
(31,  '中式料理', 3, 2, 1, 1),
(111, '移动端UI', 11, 3, 1, 1),
(121, '海报设计', 12, 3, 1, 1),
(211, 'Java',     21, 3, 1, 1),
(212, '数据库',   21, 3, 2, 1),
(221, '小程序',   22, 3, 1, 1),
(311, '私厨家宴', 31, 3, 1, 1);

-- 讲师
INSERT INTO course_teacher (id, user_id, name, title, specialties, years_exp, audit_status, avg_score, course_count) VALUES
(1, 1, '张三', '资深后端工程师', '["Redis","微服务"]', 8,  1, 4.80, 3),
(2, 2, '李四', 'Java 技术专家',  '["Spring Boot","MyBatis"]', 10, 1, 4.90, 2);

-- 课程
INSERT INTO course_info (name, price, intro, teacher_id, course_type, first_cate_id, second_cate_id, third_cate_id, is_free, student_count, status, section_num) VALUES
('Redis 实战入门',        9900,  '从 0 到 1 掌握 Redis 缓存、分布式锁、排行榜', 1, 2, 2, 21, 212, 0, 1200, 2, 10),
('Spring Boot 快速上手',  12900, 'Spring Boot 自动装配原理 + 项目实战',        2, 2, 2, 21, 211, 0, 2300, 2, 12),
('MyBatis-Plus 高效开发', 7900,  'CRUD 不写 SQL，效率翻倍',                   2, 2, 2, 21, 211, 0, 800,  2, 8),
('RabbitMQ 消息队列实战', 14900, '异步解耦、削峰填谷、可靠消息',               1, 2, 2, 21, 212, 0, 560,  2, 9),
('微服务架构演进',        19900, '从单体到微服务的演进之路',                   1, 2, 2, 21, 211, 0, 340,  2, 15);

-- 课程目录（课程1「Redis 实战入门」：章 + 小节；media_url 存视频文件名，第 1 节免费试看）
-- 小节 id 显式指定，供 learning_lesson.section_id 对齐
INSERT INTO course_catalogue (id, course_id, name, cata_type, parent_id, media_url, duration, free, sort) VALUES
(1,  1, '第一章 Redis 基础', 1, 0, NULL, NULL, 0, 1),
(2,  1, '第二章 缓存实战',   1, 0, NULL, NULL, 0, 2),
(11, 1, '1-1 什么是 Redis',       2, 1, 'lesson1.mp4', 600,  1, 1),
(12, 1, '1-2 五种数据类型',       2, 1, 'lesson2.mp4', 900,  0, 2),
(21, 1, '2-1 缓存穿透与雪崩',     2, 2, 'lesson3.mp4', 1200, 0, 1);

-- ============ 考试题目测试数据 ============
-- 判断（type=3）答案用 T/F；单选/多选答案用选项字母
INSERT INTO exam_question (id, course_id, type, title, content, answer, score, analysis) VALUES
(1, 1, 1, 'Redis 默认有多少个逻辑数据库（database）？', 'A.8 B.16 C.32 D.64', 'B', 5, 'Redis 默认有 16 个库，编号 0~15'),
(2, 1, 1, '以下哪种数据结构最适合做排行榜？', 'A.String B.Hash C.List D.ZSet', 'D', 5, 'ZSet 每个元素带分数，天然支持按分数排序'),
(3, 1, 3, 'Redis 是纯内存数据库，断电后数据一定会丢失。', NULL, 'F', 5, 'Redis 支持 RDB/AOF 持久化，可把数据落盘'),
(4, 1, 1, 'ZINCRBY 命令的作用是？', 'A.删除元素 B.给 ZSet 元素增加分数 C.查询排名 D.求并集', 'B', 5, 'ZINCRBY key increment member 给成员加分'),
(5, 1, 3, '缓存穿透可以通过缓存空值来缓解。', NULL, 'T', 5, '对不存在的 key 缓存一个空值，避免每次打数据库'),
(6, 2, 1, 'Spring Boot「约定优于配置」体现在哪个文件？', 'A.application.yml B.web.xml C.spring.xml D.pom.xml', 'A', 5, 'application.yml 里配置的属性会自动映射到对应组件'),
(7, 2, 3, 'spring-boot-starter-web 会自动内嵌 Tomcat。', NULL, 'T', 5, '引入 web starter 会连带 spring-boot-starter-tomcat'),
(8, 2, 1, '@SpringBootApplication 不包含以下哪个能力？', 'A.组件扫描 B.自动配置 C.配置类 D.远程调用', 'D', 5, '它开启组件扫描、自动配置、配置类，不含远程调用');

-- ============ 互动模块（阶段 2 追加：评论 / 作业 / 消息） ============
-- 课程评价（支持两级回复）
DROP TABLE IF EXISTS course_review;
CREATE TABLE course_review (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '评论ID',
    user_id       BIGINT       NOT NULL COMMENT '评论人',
    course_id     BIGINT       NOT NULL COMMENT '课程',
    score         TINYINT      DEFAULT NULL COMMENT '评分 1~5（顶级评论填，回复为 NULL）',
    content       VARCHAR(500) NOT NULL COMMENT '评论内容',
    parent_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '父评论ID，0=顶级评论',
    reply_user_id BIGINT       DEFAULT NULL COMMENT '被回复人ID（回复时填）',
    like_count    INT          NOT NULL DEFAULT 0 COMMENT '点赞数',
    dislike_count INT          NOT NULL DEFAULT 0 COMMENT '点踩数',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '0-隐藏 1-显示',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_course (course_id),
    KEY idx_user (user_id),
    KEY idx_parent (parent_id)
) ENGINE = InnoDB COMMENT ='课程评价（支持二级回复）';

-- 课程作业
DROP TABLE IF EXISTS homework;
CREATE TABLE homework (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '作业ID',
    course_id   BIGINT       NOT NULL COMMENT '所属课程',
    title       VARCHAR(100) NOT NULL COMMENT '作业标题',
    content     TEXT         COMMENT '作业要求',
    deadline    DATETIME     DEFAULT NULL COMMENT '截止时间',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_course (course_id)
) ENGINE = InnoDB COMMENT ='课程作业';

-- 作业提交
DROP TABLE IF EXISTS homework_submission;
CREATE TABLE homework_submission (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '提交ID',
    homework_id BIGINT        NOT NULL COMMENT '作业ID',
    user_id     BIGINT        NOT NULL COMMENT '提交学员',
    content     TEXT          COMMENT '作业内容',
    status      TINYINT       NOT NULL DEFAULT 0 COMMENT '0-待批改 1-已批改',
    score       DECIMAL(5,2)  DEFAULT NULL COMMENT '得分',
    comment     VARCHAR(500)  DEFAULT NULL COMMENT '教师评语',
    submit_time DATETIME      DEFAULT NULL COMMENT '提交时间',
    review_time DATETIME      DEFAULT NULL COMMENT '批改时间',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_homework (homework_id),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT ='作业提交';

-- 站内消息
DROP TABLE IF EXISTS message;
CREATE TABLE message (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    from_user_id BIGINT        NOT NULL DEFAULT 0 COMMENT '发送人，0=系统',
    to_user_id   BIGINT        NOT NULL COMMENT '接收人',
    type         TINYINT       NOT NULL COMMENT '1-系统 2-评论回复 3-作业批改 4-私信',
    title        VARCHAR(100)  DEFAULT NULL COMMENT '标题',
    content      VARCHAR(1000) DEFAULT NULL COMMENT '内容',
    is_read      TINYINT       NOT NULL DEFAULT 0 COMMENT '0-未读 1-已读',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_to_user (to_user_id, is_read)
) ENGINE = InnoDB COMMENT ='站内消息';

-- 评论投票明细（点赞/点踩）
DROP TABLE IF EXISTS course_review_vote;
CREATE TABLE course_review_vote (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '投票ID',
    review_id   BIGINT   NOT NULL COMMENT '评论ID',
    user_id     BIGINT   NOT NULL COMMENT '投票人',
    type        TINYINT  NOT NULL COMMENT '1-赞 0-踩',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_user (review_id, user_id)
) ENGINE = InnoDB COMMENT ='评论投票明细';

-- 课程评分（每人每课一次，可改分）
DROP TABLE IF EXISTS course_rating;
CREATE TABLE course_rating (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '评分ID',
    course_id   BIGINT   NOT NULL COMMENT '课程',
    user_id     BIGINT   NOT NULL COMMENT '评分学员',
    score       TINYINT  NOT NULL COMMENT '评分 1~5 星',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_user (course_id, user_id)
) ENGINE = InnoDB COMMENT ='课程评分';

-- 线下课程场次（一门线下课可开多场）
DROP TABLE IF EXISTS course_session;
CREATE TABLE course_session (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '场次ID',
    course_id   BIGINT       NOT NULL COMMENT '课程',
    title       VARCHAR(100) NOT NULL COMMENT '场次名（如 第1期 / 周六班）',
    address     VARCHAR(255) DEFAULT NULL COMMENT '上课地址',
    start_time  DATETIME     NOT NULL COMMENT '开始时间',
    end_time    DATETIME     DEFAULT NULL COMMENT '结束时间',
    capacity    INT          NOT NULL DEFAULT 0 COMMENT '人数上限（0=不限）',
    enrolled    INT          NOT NULL DEFAULT 0 COMMENT '已报名人数',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1-报名中 2-已满 3-已结束',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_course (course_id)
) ENGINE = InnoDB COMMENT ='线下课程场次';

-- 线下场次报名（学员报名某一场次）
DROP TABLE IF EXISTS course_session_enroll;
CREATE TABLE course_session_enroll (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '报名ID',
    session_id  BIGINT   NOT NULL COMMENT '场次',
    course_id   BIGINT   NOT NULL COMMENT '课程',
    user_id     BIGINT   NOT NULL COMMENT '报名学员',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_session_user (session_id, user_id)
) ENGINE = InnoDB COMMENT ='线下场次报名';

-- 线下课程示例（course_mode=2，teacher_id=1 对应讲师 user_id=1 张三）
INSERT INTO course_info (id, name, price, intro, teacher_id, course_type, course_mode, first_cate_id, second_cate_id, third_cate_id, is_free, student_count, status, section_num) VALUES
(6, '私厨家宴实操课（线下）', 29900, '线下小班实操，手把手教学', 1, 2, 2, 2, 21, 212, 0, 0, 2, 0);

-- 线下场次测试数据
INSERT INTO course_session (id, course_id, title, address, start_time, end_time, capacity, enrolled, status) VALUES
(1, 6, '第1期·周六班', '杭州市西湖区文一西路 100 号', '2026-12-05 09:00:00', '2026-12-05 17:00:00', 20, 0, 1);

-- ============ 结业证书 ============
DROP TABLE IF EXISTS course_certificate;
CREATE TABLE course_certificate (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '证书ID',
    user_id     BIGINT       NOT NULL COMMENT '学员',
    course_id   BIGINT       NOT NULL COMMENT '课程',
    cert_no     VARCHAR(64)  NOT NULL COMMENT '证书编号',
    score       DECIMAL(5,1) DEFAULT NULL COMMENT '结业考试成绩',
    issue_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发证时间',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_course (user_id, course_id)
) ENGINE = InnoDB COMMENT ='结业证书';

-- ============ 课程笔记 ============
DROP TABLE IF EXISTS course_note;
CREATE TABLE course_note (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '笔记ID',
    user_id     BIGINT        NOT NULL COMMENT '学员',
    course_id   BIGINT        NOT NULL COMMENT '课程',
    section_id  BIGINT        DEFAULT NULL COMMENT '小节（可选）',
    content     VARCHAR(2000) NOT NULL COMMENT '笔记内容',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user_course (user_id, course_id)
) ENGINE = InnoDB COMMENT ='课程笔记';

-- ============ 课程收藏 ============
DROP TABLE IF EXISTS course_favorite;
CREATE TABLE course_favorite (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
    user_id     BIGINT   NOT NULL COMMENT '学员',
    course_id   BIGINT   NOT NULL COMMENT '课程',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_course (user_id, course_id)
) ENGINE = InnoDB COMMENT ='课程收藏';

-- ============ 课程购物车 ============
DROP TABLE IF EXISTS course_cart;
CREATE TABLE course_cart (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '购物车ID',
    user_id     BIGINT   NOT NULL COMMENT '学员',
    course_id   BIGINT   NOT NULL COMMENT '课程',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_course (user_id, course_id)
) ENGINE = InnoDB COMMENT ='课程购物车';

-- ============ 营销：优惠券 ============
DROP TABLE IF EXISTS coupon;
CREATE TABLE coupon (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '优惠券ID',
    name          VARCHAR(100) NOT NULL COMMENT '券名',
    type          TINYINT      NOT NULL DEFAULT 1 COMMENT '1-满减 2-折扣',
    threshold     INT          NOT NULL DEFAULT 0 COMMENT '使用门槛（分）',
    amount        INT          NOT NULL COMMENT '满减金额(分) / 折扣(85=8.5折)',
    total_count   INT          NOT NULL DEFAULT 0 COMMENT '发行总量',
    receive_count INT          NOT NULL DEFAULT 0 COMMENT '已领取数',
    valid_start   DATETIME     NOT NULL COMMENT '生效时间',
    valid_end     DATETIME     NOT NULL COMMENT '失效时间',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '0-停用 1-启用',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id)
) ENGINE = InnoDB COMMENT ='优惠券模板';

DROP TABLE IF EXISTS user_coupon;
CREATE TABLE user_coupon (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '用户券ID',
    coupon_id   BIGINT   NOT NULL COMMENT '优惠券',
    user_id     BIGINT   NOT NULL COMMENT '用户',
    status      TINYINT  NOT NULL DEFAULT 0 COMMENT '0-未使用 1-已使用 2-已过期',
    use_time    DATETIME DEFAULT NULL COMMENT '使用时间',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-否 1-是',
    PRIMARY KEY (id),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT ='用户优惠券';
