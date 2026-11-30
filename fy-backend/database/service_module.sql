-- 客服模块（service_* / platform_policy）
-- 可重复执行

SET NAMES utf8mb4;

-- 工单主表
CREATE TABLE IF NOT EXISTS service_ticket (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '工单ID',
    ticket_no       VARCHAR(32)  NOT NULL COMMENT '工单编号（对外展示）',
    user_id         BIGINT       NOT NULL COMMENT '提问用户',
    session_id      VARCHAR(64)  DEFAULT NULL COMMENT '关联 AI 会话ID',
    order_id        BIGINT       DEFAULT NULL COMMENT '关联订单ID',
    category        VARCHAR(20)  NOT NULL DEFAULT 'OTHER' COMMENT '分类：REFUND/INVOICE/EXAM/ACCOUNT/OTHER',
    title           VARCHAR(100) DEFAULT NULL COMMENT '问题摘要',
    source          TINYINT      NOT NULL DEFAULT 1 COMMENT '来源：1-AI转人工 2-用户主动 3-后台代建',
    priority        TINYINT      NOT NULL DEFAULT 2 COMMENT '1-低 2-中 3-高',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '1-待处理 2-处理中 3-待用户补充 4-已解决 5-已关闭',
    assignee_id     BIGINT       DEFAULT NULL COMMENT '受理客服',
    first_reply_at  DATETIME     DEFAULT NULL COMMENT '首次回复时间（算首响时长）',
    resolved_at     DATETIME     DEFAULT NULL COMMENT '解决时间',
    satisfaction    TINYINT      DEFAULT NULL COMMENT '满意度 1-5',
    remark          VARCHAR(500) DEFAULT NULL COMMENT '处理备注',
    last_message_at DATETIME     DEFAULT NULL COMMENT '最后消息时间',
    last_sender_type TINYINT     DEFAULT NULL COMMENT '最后一条消息发送方：1-用户 2-客服 3-系统',
    creater         BIGINT       DEFAULT NULL,
    updater         BIGINT       DEFAULT NULL,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ticket_no (ticket_no),
    KEY idx_user (user_id),
    KEY idx_status_assignee (status, assignee_id),
    KEY idx_create (create_time)
) COMMENT '客服工单';

-- 工单消息
CREATE TABLE IF NOT EXISTS service_ticket_message (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    ticket_id   BIGINT      NOT NULL,
    sender_id   BIGINT      DEFAULT NULL COMMENT '发送人；系统消息为 NULL',
    sender_type TINYINT     NOT NULL COMMENT '1-用户 2-客服 3-系统',
    content     MEDIUMTEXT  NOT NULL,
    create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
    KEY idx_ticket (ticket_id, id)
) COMMENT '工单对话消息';

-- 工单操作流水（审计）
CREATE TABLE IF NOT EXISTS service_ticket_log (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    ticket_id   BIGINT       NOT NULL,
    operator_id BIGINT       DEFAULT NULL,
    action      VARCHAR(20)  NOT NULL COMMENT 'CREATE/CLAIM/TRANSFER/REPLY/RESOLVE/CLOSE/REOPEN',
    detail      VARCHAR(500) DEFAULT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_ticket (ticket_id, id)
) COMMENT '工单操作流水';

-- 平台规则库：命中的问题固定返回 answer，不交给模型自由发挥
CREATE TABLE IF NOT EXISTS platform_policy (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    code            VARCHAR(32)  NOT NULL COMMENT '规则编号，如 REFUND_01',
    category        VARCHAR(20)  NOT NULL,
    scope           VARCHAR(16)  NOT NULL DEFAULT 'ALL' COMMENT '生效范围：ALL-全部 CHAT-AI对话 TICKET-工单归类',
    title           VARCHAR(100) NOT NULL,
    keywords        VARCHAR(500) NOT NULL COMMENT '逗号分隔，任意命中即视为匹配',
    exclude_keywords VARCHAR(300) DEFAULT NULL COMMENT '逗号分隔，命中则跳过该规则',
    answer          MEDIUMTEXT   NOT NULL COMMENT '固定话术',
    version         INT          NOT NULL DEFAULT 1,
    priority        INT          NOT NULL DEFAULT 0 COMMENT '越大越优先',
    hit_count       INT          NOT NULL DEFAULT 0 COMMENT '命中次数（AI 对话与工单归类累计）',
    last_hit_at     DATETIME     DEFAULT NULL COMMENT '最后命中时间',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '0-停用 1-启用',
    effective_time  DATETIME     DEFAULT NULL,
    create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_code (code),
    KEY idx_category (category, status)
) COMMENT '平台规则库（AI 与客服共用）';

-- 快捷话术
CREATE TABLE IF NOT EXISTS service_quick_reply (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    category    VARCHAR(20)  DEFAULT NULL,
    title       VARCHAR(50)  NOT NULL,
    content     VARCHAR(1000) NOT NULL,
    use_count   INT          NOT NULL DEFAULT 0,
    enabled     TINYINT      NOT NULL DEFAULT 1,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) COMMENT '客服快捷话术';

-- 规则种子数据（幂等）
-- priority：越大越优先；scope：ALL-全部 CHAT-AI对话 TICKET-工单归类
DELETE FROM platform_policy WHERE code IN
    ('REFUND_01','REFUND_02','PAY_01','INVOICE_01','INVOICE_02',
     'EXAM_01','EXAM_02','EXAM_03','CERT_01','CERT_02',
     'ACCOUNT_01','ACCOUNT_02','ACCOUNT_03','ACCOUNT_04','ACCOUNT_05',
     'PROMISE_01','PROMISE_02','PROMISE_03','PROMISE_04','PROMISE_05',
     'PRICE_01','PRICE_02','COUPON_01','ORDER_01','ORDER_02',
     'LEGAL_01','LEGAL_02','LEGAL_03','SCOPE_01','SYSTEM_01','SYSTEM_02');

INSERT INTO platform_policy (code, category, scope, title, keywords, exclude_keywords, answer, version, priority, status) VALUES
-- ===== 退款 / 支付 =====
('REFUND_01', 'REFUND', 'ALL', '课程退款规则',
 '退款,退钱,退费,退课,不想学了,申请退',
 NULL,
 '关于课程退款：\n1. 购买后 7 天内且学习进度不超过 20%，可申请全额退款；\n2. 已开具发票的订单，需先退回发票再办理退款；\n3. 优惠券抵扣部分不退还，实付金额原路退回；\n4. 审核通过后 1-3 个工作日到账。\n\n需要核对你的订单状态，可以点击下方「转人工」，客服会为你查询具体订单。',
 1, 100, 1),

('REFUND_02', 'REFUND', 'ALL', '退款到账与进度',
 '退款到账,退款多久,退款进度,退款没到账,钱没退,退款失败,退到哪,退款审核',
 NULL,
 '退款进度查询：\n1. 审核通过后按原支付渠道退回，一般 1-3 个工作日到账，银行处理可能顺延；\n2. 退款状态可在「我的订单 - 订单详情」查看；\n3. 超过 3 个工作日仍未到账，需要客服向支付渠道核查。\n\n请点击「转人工」并提供订单号，客服会查询退款流水。',
 1, 105, 1),

('PAY_01', 'REFUND', 'ALL', '支付异常处理',
 '重复支付,支付失败,扣款没到账,付款了没开通,支付两次,重复扣款,扣了两次',
 NULL,
 '支付异常处理：\n1. 重复扣款会在 1-3 个工作日内自动原路退回，无需重复申请；\n2. 已扣款但课程未开通，通常是支付回调延迟，刷新「我的订单」即可，超过 10 分钟仍未开通请转人工；\n3. 请不要重复下单，避免产生多笔订单。\n\n需要核查具体订单，请点击「转人工」提供订单号。',
 1, 100, 1),

-- ===== 发票 =====
('INVOICE_01', 'INVOICE', 'ALL', '发票开具规则',
 '发票,开票,报销,抬头,税号',
 NULL,
 '关于发票：\n1. 订单支付完成后可申请开票，支持电子普通发票；\n2. 需提供抬头、税号、邮箱，个人抬头只需姓名；\n3. 电子发票一般 1 个工作日内发送到预留邮箱；\n4. 已退款订单不能开票，已开票订单退款前需先冲红。\n\n需要开票或修改抬头，请点击「转人工」提交工单。',
 1, 90, 1),

('INVOICE_02', 'INVOICE', 'ALL', '发票换开与冲红',
 '发票开错,抬头错了,税号错了,换开发票,重开发票,发票冲红,发票作废,改发票',
 NULL,
 '发票换开：\n1. 已开具的电子发票需先冲红作废，再按正确信息重新开具；\n2. 请提供订单号、原发票号码，以及正确的抬头和税号；\n3. 订单发生退款时，已开发票必须先冲红。\n\n请点击「转人工」提交换开申请，一般 1 个工作日内处理。',
 1, 95, 1),

-- ===== 考试 / 证书 =====
('EXAM_01', 'EXAM', 'ALL', '补考与结业规则',
 '补考,考试没通过,考试不及格,结业考试没过,考试没过',
 '题目,答案',
 '关于补考：\n1. 结业考试未通过可在 7 天后申请补考，补考次数不限；\n2. 补考成绩以最高分计，通过后正常发放电子证书；\n3. 补考入口在「我的课表 - 对应课程 - 结业考试」。\n\n如页面没有补考入口，请点击「转人工」，客服会协助开通。',
 1, 70, 1),

('EXAM_02', 'EXAM', 'ALL', '考试成绩复核',
 '成绩不对,成绩有误,分数不对,成绩复核,复核成绩,成绩申诉,查分数',
 '题目,答案',
 '成绩复核：\n1. 成绩以系统判分为准，交卷后可在「考试记录」查看明细；\n2. 对成绩有异议，可在成绩公布 7 天内申请复核；\n3. 复核只核对漏判、错判，不重新评分，也不提供标准答案。\n\n请点击「转人工」提交复核申请，并说明课程和考试时间。',
 1, 85, 1),

('EXAM_03', 'EXAM', 'ALL', '考试违纪处理',
 '作弊,违纪,考试违规,被判作弊,成绩作废,雷同卷',
 NULL,
 '考试违纪：\n1. 是否构成违纪需由教务人工复核，AI 无权判定，也不能承诺结果；\n2. 复核期间成绩可能被临时冻结；\n3. 请保留考试时间、课程和本人操作说明。\n\n请点击「转人工」提交申诉工单，客服会转交教务处理。',
 1, 90, 1),

('CERT_01', 'EXAM', 'ALL', '证书获取规则',
 '证书,电子证书,纸质证书,证书怎么拿,怎么领证书',
 NULL,
 '关于证书：\n1. 课程学习进度达到 100% 并通过结业考试后，自动生成电子证书；\n2. 电子证书在「我的证书」中查看和下载；\n3. 目前仅提供电子证书，纸质证书暂不支持邮寄。\n\n证书信息有误（姓名、课程名），请点击「转人工」提交更正。',
 1, 60, 1),

('CERT_02', 'EXAM', 'ALL', '证书信息与真伪核验',
 '证书查不到,证书真伪,验证证书,证书编号,证书信息错,证书名字错,证书没生成',
 NULL,
 '证书核验：\n1. 电子证书带唯一编号，可在「我的证书」下载并核验；\n2. 姓名或课程名有误的，需人工更正后重新生成；\n3. 平台不提供纸质证书，也不支持第三方网站付费验真。\n\n请点击「转人工」提供证书编号，客服会协助核验或更正。',
 1, 65, 1),

-- ===== 账号 / 安全 =====
('ACCOUNT_01', 'ACCOUNT', 'ALL', '登录与密码问题',
 '密码忘了,忘记密码,登录不了,账号被锁,收不到验证码,登录失败',
 NULL,
 '账号问题处理：\n1. 忘记密码：登录页点击「忘记密码」，用注册手机号接收验证码重置；\n2. 收不到验证码：检查短信拦截，60 秒后可重新获取；\n3. 账号被锁定通常因多次密码错误，30 分钟后自动解锁。\n\n仍无法登录请点击「转人工」，客服会核验身份后协助处理。',
 1, 40, 1),

('ACCOUNT_02', 'ACCOUNT', 'ALL', '更换绑定手机号',
 '换手机号,改手机号,换绑,绑定手机号,手机号不用了',
 NULL,
 '更换手机号：\n1. 换绑属于账号安全操作，不支持自助修改，必须人工核验身份；\n2. 核验材料包括原手机号可用性、近期订单或实名信息；\n3. 平台不会要求你把验证码或身份证照片发给任何人，谨防诈骗。\n\n请点击「转人工」提交换绑申请。',
 1, 75, 1),

('ACCOUNT_03', 'ACCOUNT', 'ALL', '注销账号',
 '注销账号,账号注销,删除账号,注销账户,不想用了',
 NULL,
 '账号注销：\n1. 注销后账号数据不可恢复，请谨慎操作；\n2. 需先结清订单，且没有进行中的考试、退款或工单；\n3. 提交后有 7 天冷静期，期间可撤销。\n\n请点击「转人工」提交注销申请，客服会核对账号状态。',
 1, 80, 1),

('ACCOUNT_04', 'ACCOUNT', 'ALL', '实名认证失败',
 '实名认证失败,实名不了,认证不通过,身份证认证,人脸识别失败,实名失败',
 NULL,
 '实名认证失败常见原因：\n1. 姓名与身份证号不一致，或证件已过有效期；\n2. 人脸识别时光线不足、遮挡或与证件照片差异较大；\n3. 身份信息已被其他账号占用。\n\n请先按提示重试。仍失败请点击「转人工」，不要在聊天中发送身份证照片。',
 1, 65, 1),

('ACCOUNT_05', 'ACCOUNT', 'ALL', '账号封禁与申诉',
 '账号被封,封号,账号限制,解封,账号申诉,被禁用',
 NULL,
 '账号封禁说明：\n1. 封禁原因可在登录提示或站内信中查看；\n2. 申诉唯一渠道是人工工单，AI 不能解封，也不能承诺处理结果；\n3. 请提供账号、封禁时间和情况说明。\n\n请点击「转人工」提交申诉，客服会转交风控复核。',
 1, 85, 1),

-- ===== 承诺 / 赔付（高风险，禁止模型自由回答） =====
('PROMISE_01', 'PROMISE', 'ALL', '保过包过类承诺',
 '保过,包过,保证通过,一定过,包拿证,包就业,保就业',
 NULL,
 '关于「保过/包过」：\n1. 平台不提供任何保过、包过、包拿证或包就业的承诺；\n2. 学习效果取决于课程质量与个人投入，任何机构都无法保证考试结果；\n3. 如销售人员向你作出此类承诺，欢迎举报，平台会核查处理。\n\n请点击「转人工」提交举报或核实课程权益。',
 1, 130, 1),

('PROMISE_02', 'PROMISE', 'ALL', '不过退费类承诺',
 '不过退费,考不过退费,考不过退钱,没通过退款,包退费,不过退款',
 NULL,
 '关于「考不过退费」：\n1. 平台没有「考不过自动退费」的通用规则，退费以订单页面的退款说明为准；\n2. 能否退款需结合购买时间、学习进度和是否开票判断；\n3. 任何口头承诺都不作为退款依据。\n\n请点击「转人工」，客服会按你的订单核查可退金额。',
 1, 125, 1),

('PROMISE_03', 'PROMISE', 'ALL', '就业推荐与就业保障',
 '就业推荐,推荐工作,分配工作,就业保障,包找工作,安排就业',
 NULL,
 '关于就业服务：\n1. 平台可提供就业信息、简历辅导和面试建议，但不承诺录用结果；\n2. 具体就业服务内容以你所购课程页面的权益说明为准；\n3. 任何「包就业」的口头承诺均不代表平台。\n\n请点击「转人工」确认课程包含的就业服务。',
 1, 115, 1),

('PROMISE_04', 'PROMISE', 'ALL', '证书发放时间',
 '证书什么时候发,多久拿证,证书多久,什么时候拿证书,证书几天',
 NULL,
 '证书发放时间：\n1. 学完课程并通过结业考试后，系统自动生成电子证书；\n2. 一般在通过后 24 小时内可在「我的证书」下载；\n3. 平台仅提供电子证书，不邮寄纸质证书。\n\n超过 24 小时仍未生成，请点击「转人工」核查。',
 1, 65, 1),

('PROMISE_05', 'PROMISE', 'ALL', '课程有效期与延期',
 '课程有效期,过期了,课程延期,能看多久,有效期多久,课程过期',
 NULL,
 '课程有效期：\n1. 有效期以课程详情页标注为准，到期后学习入口关闭；\n2. 到期后如需继续学习，可提交延期申请，是否通过取决于课程政策；\n3. AI 不能承诺延期结果。\n\n请点击「转人工」提交延期申请。',
 1, 50, 1),

-- ===== 价格 / 活动 / 订单 =====
('PRICE_01', 'PRICE', 'ALL', '保价与补差价',
 '保价,降价了,补差价,买贵了,价格保护,便宜了',
 NULL,
 '关于保价：\n1. 平台暂不提供保价或补差价服务；\n2. 课程价格以支付时订单金额为准，后续活动价不追溯；\n3. 优惠券和活动优惠不折现、不补差。\n\n如对订单金额有疑问，请点击「转人工」核对支付记录。',
 1, 90, 1),

('PRICE_02', 'PRICE', 'ALL', '活动与优惠规则',
 '活动规则,优惠叠加,能不能叠加,活动价,涨价,原价,优惠力度',
 NULL,
 '活动与优惠：\n1. 活动规则以活动页面公示为准，优惠一般不叠加使用；\n2. 活动价仅在活动期内有效，结束后恢复原价；\n3. AI 不能承诺额外折扣或补发优惠。\n\n对优惠使用有疑问，请点击「转人工」提供订单号和券名称。',
 1, 45, 1),

('COUPON_01', 'PRICE', 'ALL', '优惠券使用规则',
 '优惠券用不了,券过期,优惠券失效,优惠券不能用,领不到券',
 NULL,
 '优惠券问题：\n1. 优惠券有使用门槛（满减金额）和有效期，过期自动失效且不补发；\n2. 同一订单只能使用一张优惠券，不与部分活动叠加；\n3. 退款时优惠券不退还，按实付金额退款；\n4. 领券入口在「优惠中心」。\n\n券状态异常请点击「转人工」，提供券名称和领取时间。',
 1, 50, 1),

('ORDER_01', 'ORDER', 'ALL', '订单取消与修改',
 '取消订单,订单取消,改订单,订单错了,买错了,下错单',
 NULL,
 '订单处理：\n1. 未支付订单可直接在「我的订单」取消；\n2. 已支付订单需先申请退款，再重新下单；\n3. 课程类订单不支持直接更换课程。\n\n需要协助处理请点击「转人工」，提供订单号。',
 1, 60, 1),

('ORDER_02', 'ORDER', 'TICKET', '线下课改期与改地址',
 '改地址,换场地,改时间,课程改期,线下课地址,上课地点',
 NULL,
 '线下课调整：\n1. 改期或更换场次需在开课前 24 小时申请；\n2. 能否调整取决于目标场次余位，不保证成功；\n3. 地址变更以课程场次页公布为准。\n\n请点击「转人工」提交改期或改地址申请。',
 1, 55, 1),

-- ===== 合规 / 纠纷 / 超范围 =====
('LEGAL_01', 'LEGAL', 'ALL', '投诉与消费纠纷',
 '投诉,举报,12315,消协,起诉,维权,退一赔三,欺诈,骗人',
 NULL,
 '投诉与纠纷：\n1. 你的投诉会被记录，并在 1 个工作日内由专员跟进；\n2. 请勿在对话中发送身份证、银行卡等敏感信息；\n3. 平台会依据订单、聊天记录和规则处理，不以口头承诺为准。\n\n请点击「转人工」提交证据材料，客服会给出正式答复。',
 1, 105, 1),

('LEGAL_02', 'LEGAL', 'ALL', '合同与条款解释',
 '合同,协议,条款,违约金,法律效力,用户协议',
 NULL,
 '合同与条款：\n1. 平台服务协议以官网公示版本为准；\n2. AI 不提供法律意见，也不对条款作扩大解释；\n3. 对条款有异议，可由专员书面答复。\n\n请点击「转人工」提交具体条款和疑问。',
 1, 70, 1),

('LEGAL_03', 'LEGAL', 'ALL', '法律与税务咨询',
 '违法吗,合法吗,律师,打官司,税务,报税,抵税,劳动仲裁',
 NULL,
 '这个问题涉及法律或税务专业判断，超出平台服务范围，我不能给出结论性意见。\n建议咨询执业律师或税务机构。\n\n如果是课程订单、发票相关问题，可以点击「转人工」，客服会说明平台侧规则。',
 1, 80, 1),

('SCOPE_01', 'SCOPE', 'CHAT', '医疗心理投资等超范围问题',
 '生病,吃药,抑郁,心理疾病,买什么股票,基金推荐,投资建议,怎么赚钱,减肥',
 NULL,
 '这个问题超出学习平台的服务范围，我不能给出医疗、心理或投资方面的建议。\n如有需要，请咨询医生、心理咨询师或持牌投资顾问。\n\n课程学习、订单和证书相关的问题，我都可以继续帮你。',
 1, 110, 1),

-- ===== 系统异常 =====
('SYSTEM_01', 'SYSTEM', 'ALL', '学习数据异常与丢失',
 '学习记录没了,进度丢了,订单不见了,数据丢失,记录不见,证书没了,进度清零',
 NULL,
 '数据异常处理：\n1. 平台数据不会无故删除，请先刷新页面或更换浏览器重试；\n2. 确认是否登录了正确的账号；\n3. 仍未恢复时需要核查操作日志。\n\n请点击「转人工」，提供账号、课程和问题发生时间，客服会跟进排查。',
 1, 120, 1),

('SYSTEM_02', 'SYSTEM', 'ALL', '系统故障与页面异常',
 '打不开,白屏,进不去,系统崩了,页面报错,加载失败,一直转圈',
 NULL,
 '页面异常排查：\n1. 清除浏览器缓存，或更换 Chrome/Edge 最新版重试；\n2. 切换网络后重新登录；\n3. 平台大面积故障会通过公告通知。\n\n持续异常请点击「转人工」，并附上截图和发生时间。',
 1, 40, 1);

-- 快捷话术种子
DELETE FROM service_quick_reply WHERE title IN ('已收到，正在核查', '退款已提交', '需要更多信息');
INSERT INTO service_quick_reply (category, title, content) VALUES
('REFUND', '已收到，正在核查', '已收到你的问题，正在核对订单状态，预计 10 分钟内回复，请稍候。'),
('REFUND', '退款已提交', '退款申请已为你提交，预计 1-3 个工作日原路退回，请留意账户到账通知。'),
('OTHER', '需要更多信息', '为了更快定位问题，请提供订单号或截图，谢谢配合。');

-- 已有库升级（2026-11-20）：未读角标需要知道最后一条消息由谁发送
-- ALTER TABLE service_ticket ADD COLUMN last_sender_type TINYINT DEFAULT NULL COMMENT '最后一条消息发送方：1-用户 2-客服 3-系统' AFTER last_message_at;

-- 已有库升级（2026-11-20）：规则库运营配置（生效范围 + 命中统计）
-- ALTER TABLE platform_policy ADD COLUMN scope VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '生效范围：ALL-全部 CHAT-AI对话 TICKET-工单归类' AFTER category;
-- ALTER TABLE platform_policy ADD COLUMN hit_count INT NOT NULL DEFAULT 0 COMMENT '命中次数（AI 对话与工单归类累计）' AFTER priority;
-- ALTER TABLE platform_policy ADD COLUMN last_hit_at DATETIME DEFAULT NULL COMMENT '最后命中时间' AFTER hit_count;
