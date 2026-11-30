package com.fy.ai.tools.result;

import cn.hutool.core.util.NumberUtil;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fy.course.entity.Course;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseInfo {

    @JsonPropertyDescription("课程id")
    private Long id;
    @JsonPropertyDescription("课程名称")
    private String name;
    @JsonPropertyDescription("课程价格，单位元")
    private Double price;
    @JsonPropertyDescription("学习有效期，单位月，null 表示永久")
    private Integer validDuration;
    @JsonPropertyDescription("学习人数")
    private Integer studentCount;
    @JsonPropertyDescription("课程简介")
    private String intro;

    public static CourseInfo of(Course course) {
        if (course == null) {
            return null;
        }
        return CourseInfo.builder()
                .id(course.getId())
                .name(course.getName())
                .price(course.getPrice() == null ? 0.0
                        : NumberUtil.round(course.getPrice() / 100.0, 2).doubleValue())
                .validDuration(course.getValidDuration())
                .studentCount(course.getStudentCount())
                .intro(course.getIntro())
                .build();
    }
}
