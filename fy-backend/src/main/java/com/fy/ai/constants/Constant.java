package com.fy.ai.constants;

public interface Constant {

    String ID = "id";
    String REQUEST_ID = "requestId";
    String USER_ID = "userId";
    String ROLE = "role";
    String SESSION_ID = "sessionId";
    String STOP = "STOP";

    /** ToolContext 标记：本次调用已通过用户二次确认 */
    String CONFIRMED = "confirmed";

    /** 工具结果保持器字段：待用户确认的写操作 */
    String CONFIRM_REQUEST = "confirmRequest";

    interface Tools {
        String QUERY_COURSE_BY_ID = "根据课程id查询课程详细信息";
        String QUERY_MY_COURSES = "查询当前登录用户已报名的课程";
        String FAVORITE_COURSE = "收藏指定课程（写操作，需用户确认）";
        String ADD_COURSE_TO_CART = "把指定课程加入购物车（写操作，需用户确认）";
        String CREATE_COURSE_ORDER = "购买指定课程并生成待支付订单（写操作，需用户确认）";
        String CREATE_LEARNING_PLAN = "为已购课程生成按天拆分的学习计划（写操作，需用户确认）";
        String GET_MY_LEARNING_PLAN = "查询当前用户进行中的学习计划与每日任务";
    }

    interface ToolParams {
        String COURSE_ID = "课程id";
        String PLAN_DAYS = "计划天数，1-30，未指定按7天";
        String DAILY_MINUTES = "每天学习分钟数，15-480，未指定按60分钟";
        String START_DATE = "开始日期，格式 yyyy-MM-dd，未指定从今天开始";
    }
}
