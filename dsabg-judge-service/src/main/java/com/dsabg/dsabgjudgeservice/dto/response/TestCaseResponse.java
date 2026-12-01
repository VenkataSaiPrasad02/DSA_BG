package com.dsabg.dsabgjudgeservice.dto.response;

import lombok.Data;

@Data
public class TestCaseResponse {

    private Long testCaseId;
    private String inputData;
    private String expectedOutput;
    private Boolean isHidden;
    private Boolean isPublic;
    private Boolean isActive;
    private Integer displayOrder;
}
